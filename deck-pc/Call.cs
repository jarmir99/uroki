using System.Diagnostics;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using NAudio.CoreAudioApi;
using NAudio.Wave;

namespace DeckPC;

/// <summary>Виртуальная камера «Deck Camera» (библиотека softcam, лицензия MIT).</summary>
static class VirtualCamera
{
    public const int W = 1280, H = 720;
    static string Dll => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "DeckPC", "softcam.dll");
    public static bool Installed => File.Exists(Dll);
    public static event Action? Changed;

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)] delegate IntPtr Create(int w, int h, float fps);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)] delegate void SendFrame(IntPtr cam, IntPtr bits);

    static readonly object L = new();
    static IntPtr _cam;
    static SendFrame? _send;
    static long _last;
    static Bitmap? _idle;

    /// <summary>Камера существует, пока работает DeckPC: без звонка она показывает заставку.</summary>
    public static void Start() => _ = Task.Run(async () =>
    {
        while (true)
        {
            try
            {
                if (_cam == IntPtr.Zero && Installed)
                {
                    var lib = NativeLibrary.Load(Dll);
                    _send = Marshal.GetDelegateForFunctionPointer<SendFrame>(NativeLibrary.GetExport(lib, "scSendFrame"));
                    _cam = Marshal.GetDelegateForFunctionPointer<Create>(NativeLibrary.GetExport(lib, "scCreateCamera"))(W, H, 0);
                    Log.Write("camera: " + (_cam != IntPtr.Zero));
                    Changed?.Invoke();
                }
                if (_cam != IntPtr.Zero && Environment.TickCount64 - Interlocked.Read(ref _last) > 700) Push(_idle ??= Idle(), true);
            }
            catch (Exception e) { Log.Write("camera: " + e.Message); await Task.Delay(5000); }
            await Task.Delay(200);
        }
    });

    static Bitmap Idle()
    {
        var b = new Bitmap(W, H, PixelFormat.Format24bppRgb);
        using var g = Graphics.FromImage(b);
        g.Clear(Color.FromArgb(12, 12, 13));
        using var f = new Font("Segoe UI Light", 40);
        using var sf = new StringFormat { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center };
        g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAlias;
        g.DrawString("Камера выключена", f, Brushes.Gray, new RectangleF(0, 0, W, H), sf);
        return b;
    }

    static void Push(Bitmap b, bool idle = false)
    {
        lock (L)
        {
            if (_cam == IntPtr.Zero) return;
            var d = b.LockBits(new Rectangle(0, 0, W, H), ImageLockMode.ReadOnly, PixelFormat.Format24bppRgb);
            try { _send!(_cam, d.Scan0); } finally { b.UnlockBits(d); }
            if (!idle) Interlocked.Exchange(ref _last, Environment.TickCount64);
        }
    }

    public static void Jpeg(byte[] data)
    {
        using var ms = new MemoryStream(data);
        using var src = new Bitmap(ms);
        if (src.Width == W && src.Height == H) { Push(src); return; }
        using var b = new Bitmap(W, H, PixelFormat.Format24bppRgb);
        using (var g = Graphics.FromImage(b))
        {
            var k = Math.Min((float)W / src.Width, (float)H / src.Height);
            g.InterpolationMode = InterpolationMode.Bilinear;
            g.DrawImage(src, (W - src.Width * k) / 2, (H - src.Height * k) / 2, src.Width * k, src.Height * k);
        }
        Push(b);
    }

    /// <summary>Запускается с правами администратора: ставит камеру в Program Files и регистрирует её.</summary>
    public static int Install()
    {
        try
        {
            if (!Installed)
            {
                Directory.CreateDirectory(Path.GetDirectoryName(Dll)!);
                using var s = typeof(VirtualCamera).Assembly.GetManifestResourceStream("softcam.dll")!;
                using var f = File.Create(Dll);
                s.CopyTo(f);
            }
            return RegSvr();
        }
        catch (Exception e) { Log.Write("install: " + e.Message); return 1; }
    }

    static int RegSvr()
    {
        var psi = new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "regsvr32.exe")) { UseShellExecute = false };
        psi.ArgumentList.Add("/s");
        psi.ArgumentList.Add(Dll);
        using var p = Process.Start(psi)!;
        p.WaitForExit();
        return p.ExitCode;
    }

    public static void AskInstall()
    {
        try { Process.Start(new ProcessStartInfo(Environment.ProcessPath!, "--install-camera") { UseShellExecute = true, Verb = "runas" })?.Dispose(); }
        catch { } // пользователь нажал «Нет»
    }
}

/// <summary>Звук звонка: микрофон телефона → VB-Cable, звук компьютера → телефон.</summary>
static class CallAudio
{
    // новые версии VB-Cable создают два входа, нужен обычный «CABLE Input»; имя может отличаться
    static MMDevice? FindCable(MMDeviceEnumerator en)
    {
        var all = en.EnumerateAudioEndPoints(DataFlow.Render, DeviceState.Active).Where(IsCable).ToList();
        return all.FirstOrDefault(d => d.FriendlyName.StartsWith("CABLE Input", StringComparison.OrdinalIgnoreCase)) ?? all.FirstOrDefault(d => !d.FriendlyName.Contains("16 Ch")) ?? all.FirstOrDefault();
    }
    static bool IsCable(MMDevice d) => d.FriendlyName.Contains("VB-Audio Virtual Cable", StringComparison.OrdinalIgnoreCase);

    public static bool HasCable
    {
        get
        {
            try { using var en = new MMDeviceEnumerator(); return FindCable(en) != null; }
            catch { return false; }
        }
    }

    public static string? Problem()
    {
        try
        {
            using var en = new MMDeviceEnumerator();
            if (FindCable(en) == null) return "На компьютере нет VB-Cable, микрофон не передаётся";
            using var def = en.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            if (IsCable(def) && !AllowCable) return "Выбери в Windows обычные динамики вместо VB-Cable";
        }
        catch { return "На компьютере нет динамиков"; }
        return null;
    }

    // для автотеста: на тестовой машине других звуковых устройств нет
    static bool AllowCable => Environment.GetEnvironmentVariable("DECKPC_TEST") == "1";

    public static async Task Run(NetworkStream net, CancellationToken ct)
    {
        using var stop = CancellationTokenSource.CreateLinkedTokenSource(ct);
        using var en = new MMDeviceEnumerator();
        Log.Write("audio out: " + string.Join("; ", en.EnumerateAudioEndPoints(DataFlow.Render, DeviceState.Active).Select(d => d.FriendlyName)));
        WasapiOut? mic = null;
        BufferedWaveProvider? buf = null;
        WasapiLoopbackCapture? cap = null;
        MMDevice? def = null;
        bool silenced = false, wasMuted = false;
        var queue = System.Threading.Channels.Channel.CreateBounded<byte[]>(
            new System.Threading.Channels.BoundedChannelOptions(12) { FullMode = System.Threading.Channels.BoundedChannelFullMode.DropOldest });
        try
        {
            if (FindCable(en) is { } cable)
            {
                buf = new BufferedWaveProvider(new WaveFormat(48000, 16, 1)) { BufferDuration = TimeSpan.FromSeconds(1), DiscardOnBufferOverflow = true };
                mic = new WasapiOut(cable, AudioClientShareMode.Shared, true, 40);
                mic.Init(buf);
                mic.Play();
            }

            def = en.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            long lastSound = Environment.TickCount64;
            if (!IsCable(def) || AllowCable)
            {
                cap = new WasapiLoopbackCapture(def);
                Log.Write("loopback: " + def.FriendlyName + " " + cap.WaveFormat);
                var conv = new ToMono48(cap.WaveFormat);
                cap.DataAvailable += (_, e) =>
                {
                    if (e.BytesRecorded == 0) return;
                    var pcm = conv.Convert(e.Buffer, e.BytesRecorded, out var peak);
                    if (peak > 0.0005f) Interlocked.Exchange(ref lastSound, Environment.TickCount64);
                    if (pcm.Length > 0) queue.Writer.TryWrite(pcm);
                };
                cap.StartRecording();
                // чтобы микрофон телефона не слышал динамики ноутбука, глушим их на время звонка
                wasMuted = def.AudioEndpointVolume.Mute;
                def.AudioEndpointVolume.Mute = true;
                silenced = true;
            }

            var send = Task.Run(async () =>
            {
                try
                {
                    await foreach (var pcm in queue.Reader.ReadAllAsync(stop.Token)) await WriteFrame(net, pcm, stop.Token);
                }
                catch { stop.Cancel(); }
            });
            var guard = Task.Run(async () =>
            {
                // на части звуковых карт выключенный звук глушит и копию: тогда возвращаем его
                var silent = 0;
                while (silenced && !stop.IsCancellationRequested)
                {
                    await Task.Delay(300);
                    try
                    {
                        def!.AudioSessionManager.RefreshSessions();
                        var s = def.AudioSessionManager.Sessions;
                        var playing = false;
                        for (var i = 0; i < s.Count; i++) if (s[i].AudioMeterInformation.MasterPeakValue > 0.02f) playing = true;
                        silent = playing && Environment.TickCount64 - Interlocked.Read(ref lastSound) > 1200 ? silent + 1 : 0;
                        if (silent < 4) continue;
                        def.AudioEndpointVolume.Mute = false;
                        silenced = false;
                        Log.Write("loopback silent when muted, unmuted");
                    }
                    catch { return; }
                }
            });

            while (await ReadFrame(net, stop.Token) is { } data)
            {
                if (buf == null) continue;
                if (buf.BufferedDuration.TotalMilliseconds > 250) buf.ClearBuffer(); // не копим задержку
                buf.AddSamples(data, 0, data.Length);
            }
            stop.Cancel();
            await Task.WhenAll(send, guard);
        }
        finally
        {
            stop.Cancel();
            try { cap?.StopRecording(); cap?.Dispose(); } catch { }
            try { mic?.Dispose(); } catch { }
            try { if (cap != null) def!.AudioEndpointVolume.Mute = wasMuted; } catch { }
            def?.Dispose();
        }
    }

    // кадр: длина (4 байта, little-endian) + данные
    public static async Task<byte[]?> ReadFrame(Stream s, CancellationToken ct)
    {
        using var t = CancellationTokenSource.CreateLinkedTokenSource(ct);
        t.CancelAfter(10_000);
        var h = new byte[4];
        try
        {
            await s.ReadExactlyAsync(h, t.Token);
            var n = BitConverter.ToInt32(h);
            if (n is < 0 or > 4_000_000) return null;
            var d = new byte[n];
            await s.ReadExactlyAsync(d, t.Token);
            return d;
        }
        catch (Exception e) when (e is IOException or OperationCanceledException or ObjectDisposedException) { return null; }
    }

    static async Task WriteFrame(Stream s, byte[] d, CancellationToken ct)
    {
        var o = new byte[d.Length + 4];
        BitConverter.TryWriteBytes(o, d.Length);
        d.CopyTo(o, 4);
        await s.WriteAsync(o, ct);
    }

    class ToMono48
    {
        readonly int _ch, _bytes;
        readonly bool _float;
        readonly double _step;
        double _pos;
        float _prev;

        public ToMono48(WaveFormat f)
        {
            _ch = f.Channels;
            _bytes = f.BitsPerSample / 8;
            _float = f.BitsPerSample == 32; // общий режим WASAPI отдаёт float32
            _step = f.SampleRate / 48000.0;
        }

        public byte[] Convert(byte[] b, int len, out float peak)
        {
            var n = len / (_ch * _bytes);
            peak = 0;
            var div = Math.Min(_ch, 2);
            var o = new List<byte>((int)(n / _step + 2) * 2);
            for (var i = 0; i < n; i++)
            {
                float v = 0;
                for (var c = 0; c < _ch; c++)
                {
                    var p = (i * _ch + c) * _bytes;
                    v += _float ? BitConverter.ToSingle(b, p) : BitConverter.ToInt16(b, p) / 32768f;
                }
                v /= div; // складываем все каналы: голос может идти только в центральный
                peak = Math.Max(peak, Math.Abs(v));
                while (_pos < 1)
                {
                    var x = (short)(Math.Clamp(_prev + (v - _prev) * _pos, -1, 1) * 32767);
                    o.Add((byte)x); o.Add((byte)(x >> 8));
                    _pos += _step;
                }
                _pos -= 1;
                _prev = v;
            }
            return o.ToArray();
        }
    }
}
