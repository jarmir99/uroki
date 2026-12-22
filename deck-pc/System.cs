using System.Collections.Concurrent;
using System.Diagnostics;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;
using NAudio.CoreAudioApi;
using Windows.UI.Notifications;
using Windows.UI.Notifications.Management;

namespace DeckPC;

static class Volume
{
    static T? With<T>(Func<AudioEndpointVolume, T> f)
    {
        try
        {
            using var en = new MMDeviceEnumerator();
            using var dev = en.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            return f(dev.AudioEndpointVolume);
        }
        catch { return default; } // нет звукового устройства
    }

    public static (float level, bool muted)? Get() =>
        With<(float, bool)?>(v => (v.MasterVolumeLevelScalar, v.Mute));

    public static void Set(float x)
    {
        if (!float.IsFinite(x)) return;
        With(v =>
        {
            v.MasterVolumeLevelScalar = Math.Clamp(x, 0f, 1f);
            if (x > 0 && v.Mute) v.Mute = false;
            return true;
        });
    }

    public static void ToggleMute() => With(v => { v.Mute = !v.Mute; return true; });
}

record AppInfoItem(string Id, string Name);

/// <summary>Все программы из меню «Пуск» (папка shell:AppsFolder).</summary>
static class Apps
{
    static readonly BlockingCollection<Action> Queue = new();
    static readonly ConcurrentDictionary<string, byte[]?> Icons = new();
    static volatile HashSet<string> _known = new();

    static Apps()
    {
        var t = new Thread(() => { foreach (var a in Queue.GetConsumingEnumerable()) a(); }) { IsBackground = true };
        t.SetApartmentState(ApartmentState.STA); // объекты оболочки Windows требуют STA
        t.Start();
    }

    static Task<T> Run<T>(Func<T> f)
    {
        var tcs = new TaskCompletionSource<T>(TaskCreationOptions.RunContinuationsAsynchronously);
        Queue.Add(() => { try { tcs.SetResult(f()); } catch (Exception e) { tcs.SetException(e); } });
        return tcs.Task;
    }

    public static Task<List<AppInfoItem>> List() => Run(() =>
    {
        var res = new List<AppInfoItem>();
        try
        {
            dynamic shell = Activator.CreateInstance(Type.GetTypeFromProgID("Shell.Application")!)!;
            foreach (dynamic it in shell.NameSpace("shell:AppsFolder").Items())
            {
                string name = it.Name, id = it.Path;
                if (string.IsNullOrWhiteSpace(name) || string.IsNullOrWhiteSpace(id)) continue;
                if (Regex.IsMatch(name, "uninstall|удалить|деинсталл", RegexOptions.IgnoreCase)) continue;
                res.Add(new(id, name));
            }
        }
        catch (Exception e) { Log.Write("apps: " + e.Message); }
        res = res.DistinctBy(a => a.Id).OrderBy(a => a.Name, StringComparer.CurrentCultureIgnoreCase).ToList();
        _known = res.Select(a => a.Id).ToHashSet();
        return res;
    });

    public static async Task Launch(string id)
    {
        if (!_known.Contains(id)) await List();
        if (!_known.Contains(id)) return; // запускаем только то, что реально есть в меню «Пуск»
        var psi = new ProcessStartInfo("explorer.exe") { UseShellExecute = false };
        psi.ArgumentList.Add("shell:AppsFolder\\" + id);
        Process.Start(psi)?.Dispose();
        Log.Write("launch");
    }

    public static async Task<byte[]?> Icon(string id)
    {
        if (!_known.Contains(id)) return null;
        if (Icons.TryGetValue(id, out var hit)) return hit;
        try { return Icons[id] = await Run(() => Native.ShellIcon("shell:AppsFolder\\" + id, 128)); }
        catch (Exception e) { Log.Write("icon: " + e.Message); return Icons[id] = null; }
    }
}

/// <summary>Следит за уведомлениями Windows и ловит те, что пришли от Claude.</summary>
static class ClaudeWatcher
{
    public static string Status { get; private set; } = "";
    public static event Action? Changed;
    static readonly Regex Browser = new("chrome|chromium|edge|firefox|opera|brave|vivaldi|yandex|яндекс|браузер|browser|kedrux|aurora",
        RegexOptions.IgnoreCase);

    public static void Start(Action<string> onClaude) => _ = Task.Run(async () =>
    {
        try
        {
            var l = UserNotificationListener.Current;
            while (true)
            {
                var access = await l.RequestAccessAsync();
                if (access.ToString() != Status) Log.Write("notifications access: " + access);
                Status = access.ToString();
                Changed?.Invoke();
                if (access == UserNotificationListenerAccessStatus.Allowed) break;
                await Task.Delay(5000); // ждём, пока доступ включат в параметрах Windows
            }

            HashSet<uint>? seen = null;
            while (true)
            {
                try
                {
                    var list = await l.GetNotificationsAsync(NotificationKinds.Toast);
                    if (seen != null)
                        foreach (var n in list.Where(n => !seen.Contains(n.Id)))
                            if (Match(n) is { } text) onClaude(text);
                    seen = list.Select(n => n.Id).ToHashSet();
                }
                catch (Exception e) { Log.Write("poll: " + e.Message); await Task.Delay(5000); }
                await Task.Delay(700);
            }
        }
        catch (Exception e) { Status = "Error"; Changed?.Invoke(); Log.Write("listener: " + e.Message); }
    });

    static string? Match(UserNotification n)
    {
        var app = "";
        try { app = n.AppInfo?.DisplayInfo?.DisplayName ?? ""; } catch { }
        var texts = new List<string>();
        try
        {
            var b = n.Notification.Visual.GetBinding(KnownNotificationBindings.ToastGeneric);
            if (b != null) texts = b.GetTextElements().Select(t => t.Text).Where(t => !string.IsNullOrWhiteSpace(t)).ToList();
        }
        catch { }
        bool Has(string s) => s.Contains("claude", StringComparison.OrdinalIgnoreCase);
        var ok = Has(app) || ((app == "" || Browser.IsMatch(app)) && texts.Any(Has));
        return ok ? string.Join(" · ", texts) : null;
    }
}

static class Native
{
    [DllImport("user32.dll")] static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
    [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr h, int cmd);
    [DllImport("user32.dll")] static extern bool IsIconic(IntPtr h);
    [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr h);
    [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr h);
    [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr h, IntPtr dc);
    [DllImport("gdi32.dll")] static extern int GetDIBits(IntPtr dc, IntPtr bmp, uint start, uint lines, IntPtr bits, ref BITMAPINFO bi, uint usage);
    [DllImport("shell32.dll", CharSet = CharSet.Unicode, PreserveSig = false)]
    static extern void SHCreateItemFromParsingName(string path, IntPtr bc, [MarshalAs(UnmanagedType.LPStruct)] Guid iid, out IShellItemImageFactory item);

    [ComImport, Guid("bcc18b79-ba16-442f-80c4-8a59c30c463b"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IShellItemImageFactory { [PreserveSig] int GetImage(SIZE size, int flags, out IntPtr hbm); }

    [StructLayout(LayoutKind.Sequential)] struct SIZE { public int cx, cy; }
    [StructLayout(LayoutKind.Sequential)]
    struct BITMAPINFO
    {
        public int biSize, biWidth, biHeight; public short biPlanes, biBitCount;
        public int biCompression, biSizeImage, biXPels, biYPels, biClrUsed, biClrImportant;
        public int c0, c1, c2, c3;
    }

    static void Key(byte vk)
    {
        keybd_event(vk, 0, 1, UIntPtr.Zero);
        keybd_event(vk, 0, 3, UIntPtr.Zero);
    }

    public static void MediaKey(string k)
    {
        byte vk = k switch { "play" => 0xB3, "next" => 0xB0, "prev" => 0xB1, _ => 0 };
        if (vk != 0) Key(vk);
    }

    public static void FocusClaude()
    {
        var h = IntPtr.Zero;
        foreach (var p in Process.GetProcesses())
            using (p)
                try
                {
                    if (h != IntPtr.Zero || p.MainWindowHandle == IntPtr.Zero) continue;
                    if (p.ProcessName.Equals("claude", StringComparison.OrdinalIgnoreCase) ||
                        p.MainWindowTitle.Contains("Claude", StringComparison.OrdinalIgnoreCase)) h = p.MainWindowHandle;
                }
                catch { }
        if (h == IntPtr.Zero)
        {
            Process.Start(new ProcessStartInfo("https://claude.ai") { UseShellExecute = true })?.Dispose();
            return;
        }
        if (IsIconic(h)) ShowWindow(h, 9);
        Key(0x87); // F24: пустое нажатие, без него Windows не даёт вывести чужое окно вперёд
        SetForegroundWindow(h);
    }

    public static byte[]? ShellIcon(string path, int size)
    {
        SHCreateItemFromParsingName(path, IntPtr.Zero, typeof(IShellItemImageFactory).GUID, out var f);
        if (f.GetImage(new SIZE { cx = size, cy = size }, 0x4 /* ICONONLY */, out var hbm) != 0) return null;
        var dc = GetDC(IntPtr.Zero);
        try
        {
            using var bmp = new Bitmap(size, size, PixelFormat.Format32bppPArgb);
            var bi = new BITMAPINFO { biSize = 40, biWidth = size, biHeight = -size, biPlanes = 1, biBitCount = 32 };
            var d = bmp.LockBits(new Rectangle(0, 0, size, size), ImageLockMode.WriteOnly, PixelFormat.Format32bppPArgb);
            var got = GetDIBits(dc, hbm, 0, (uint)size, d.Scan0, ref bi, 0);
            bmp.UnlockBits(d);
            if (got == 0) return null;
            using var ms = new MemoryStream();
            bmp.Save(ms, ImageFormat.Png);
            return ms.ToArray();
        }
        finally { ReleaseDC(IntPtr.Zero, dc); DeleteObject(hbm); Marshal.ReleaseComObject(f); }
    }
}
