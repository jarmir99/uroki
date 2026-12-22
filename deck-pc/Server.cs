using System.Collections.Concurrent;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace DeckPC;

/// <summary>
/// Телефон подключается по TCP 47801, сообщения — строки JSON.
/// Телефон ищет компьютер широковещательным UDP-запросом на порт 47800.
/// Без кода с экрана компьютера команды не принимаются.
/// </summary>
class Server
{
    public const int UdpPort = 47800, TcpPort = 47801;

    class Client
    {
        public required TcpClient Tcp;
        public required NetworkStream Stream;
        public string? Media; // "audio" или "video": отдельное соединение для звонка
        public readonly SemaphoreSlim Lock = new(1, 1);
    }

    readonly Settings _settings;
    readonly ConcurrentDictionary<Client, bool> _clients = new();
    readonly object _pairLock = new();
    int _fails;

    public string Code { get; private set; } = NewCode();
    public int Connected => _clients.Count;
    public string? Error { get; private set; }
    public event Action? Changed;

    public Server(Settings s) => _settings = s;

    static string NewCode() => RandomNumberGenerator.GetInt32(0, 1_000_000).ToString("D6");

    public void Start()
    {
        _ = Task.Run(Accept);
        _ = Task.Run(Discovery);
        _ = Task.Run(StateLoop);
    }

    async Task Accept()
    {
        try
        {
            var l = new TcpListener(IPAddress.Any, TcpPort);
            l.Start();
            while (true)
            {
                var tcp = await l.AcceptTcpClientAsync();
                _ = Task.Run(() => Handle(tcp));
            }
        }
        catch (Exception e)
        {
            Error = "Порт занят: " + e.Message;
            Log.Write(Error);
            Changed?.Invoke();
        }
    }

    async Task Discovery()
    {
        try
        {
            using var u = new UdpClient(UdpPort);
            while (true)
            {
                try
                {
                    var r = await u.ReceiveAsync();
                    if (Encoding.UTF8.GetString(r.Buffer) != "DECK?") continue;
                    var reply = new JsonObject { ["deck"] = Environment.MachineName, ["port"] = TcpPort }.ToJsonString();
                    await u.SendAsync(Encoding.UTF8.GetBytes(reply), r.RemoteEndPoint);
                }
                catch (SocketException) { }
            }
        }
        catch (Exception e) { Log.Write("udp: " + e.Message); }
    }

    static async Task<string?> ReadLine(StreamReader r, CancellationToken ct)
    {
        var sb = new StringBuilder();
        var one = new char[1];
        while (true)
        {
            if (await r.ReadAsync(one, ct) == 0) return null;
            if (one[0] == '\n') return sb.ToString();
            sb.Append(one[0]);
            if (sb.Length > 16_384) return null;
        }
    }

    async Task Handle(TcpClient tcp)
    {
        tcp.NoDelay = true;
        using var owned = tcp;
        var c = new Client { Tcp = tcp, Stream = tcp.GetStream() };
        using var reader = new StreamReader(c.Stream, Encoding.UTF8);
        try
        {
            if (!await Authorize(c, reader)) return;
            if (c.Media != null) { await Media(c); return; }
            _clients[c] = true;
            Changed?.Invoke();
            await Send(c, new JsonObject { ["t"] = "welcome", ["name"] = Environment.MachineName });
            await Send(c, StateMessage());
            _ = Task.Run(async () =>
            {
                var items = new JsonArray();
                foreach (var a in await Apps.List())
                    items.Add(new JsonObject { ["id"] = a.Id, ["name"] = a.Name });
                await Send(c, new JsonObject { ["t"] = "apps", ["items"] = items });
            });

            while (true)
            {
                using var cts = new CancellationTokenSource(20_000); // телефон шлёт ping каждые 5 с
                var line = await ReadLine(reader, cts.Token);
                if (line == null) return;
                try
                {
                    if (JsonNode.Parse(line) is JsonObject m) await Command(c, m);
                }
                catch (Exception e) { Log.Write("cmd: " + e.Message); }
            }
        }
        catch (Exception e) when (e is IOException or OperationCanceledException or JsonException or ObjectDisposedException) { }
        catch (Exception e) { Log.Write("client: " + e); }
        finally
        {
            _clients.TryRemove(c, out bool _removed);
            Changed?.Invoke();
        }
    }

    async Task<bool> Authorize(Client c, StreamReader reader)
    {
        using var cts = new CancellationTokenSource(10_000);
        var line = await ReadLine(reader, cts.Token);
        if (line == null || JsonNode.Parse(line) is not JsonObject m) return false;

        if ((string?)m["t"] == "hello")
        {
            var token = (string?)m["token"] ?? "";
            bool ok;
            lock (_pairLock) ok = token.Length > 0 && _settings.Tokens.Contains(token);
            if (!ok) await Send(c, new JsonObject { ["t"] = "denied" });
            c.Media = (string?)m["media"];
            return ok;
        }
        if ((string?)m["t"] == "pair")
        {
            string? token = null;
            lock (_pairLock)
            {
                if ((string?)m["code"] == Code)
                {
                    token = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
                    _settings.Tokens.Add(token);
                    _settings.Save();
                    Code = NewCode();
                    _fails = 0;
                }
                else if (++_fails >= 5) { Code = NewCode(); _fails = 0; }
            }
            Changed?.Invoke();
            if (token == null)
            {
                await Task.Delay(1000);
                await Send(c, new JsonObject { ["t"] = "denied" });
                return false;
            }
            await Send(c, new JsonObject { ["t"] = "paired", ["token"] = token });
            return true;
        }
        return false;
    }

    async Task Media(Client c)
    {
        var video = c.Media == "video";
        var problem = video ? (VirtualCamera.Installed ? null : "Установи камеру в окне Deck на компьютере") : CallAudio.Problem();
        await Send(c, new JsonObject { ["t"] = "ready", ["problem"] = problem ?? "" });
        Log.Write($"call {c.Media}: {problem ?? "ok"}");
        if (!video) { await CallAudio.Run(c.Stream, CancellationToken.None); return; }
        while (await CallAudio.ReadFrame(c.Stream, CancellationToken.None) is { } jpg)
        {
            if (jpg.Length == 0) continue; // камера на паузе
            try { VirtualCamera.Jpeg(jpg); } catch (Exception e) { Log.Write("jpeg: " + e.Message); }
        }
    }

    async Task Command(Client c, JsonObject m)
    {
        switch ((string?)m["t"])
        {
            case "ping": await Send(c, new JsonObject { ["t"] = "pong" }); break;
            case "vol": Volume.Set((float)(double)m["v"]!); break;
            case "mute": Volume.ToggleMute(); await Send(c, StateMessage()); break;
            case "media": Native.MediaKey((string?)m["k"] ?? ""); break;
            case "launch": await Apps.Launch((string?)m["id"] ?? ""); break;
            case "openclaude": Native.FocusClaude(); break;
            case "icon":
                var id = (string?)m["id"] ?? "";
                _ = Task.Run(async () =>
                {
                    var png = await Apps.Icon(id);
                    await Send(c, new JsonObject { ["t"] = "icon", ["id"] = id, ["png"] = png == null ? "" : Convert.ToBase64String(png) });
                });
                break;
        }
    }

    static JsonObject StateMessage()
    {
        var o = new JsonObject { ["t"] = "state" };
        if (Volume.Get() is { } v) { o["vol"] = Math.Round(v.level, 3); o["muted"] = v.muted; }
        return o;
    }

    async Task StateLoop()
    {
        var last = "";
        while (true)
        {
            await Task.Delay(400);
            if (_clients.IsEmpty) { last = ""; continue; }
            var s = StateMessage();
            var js = s.ToJsonString();
            if (js == last) continue;
            last = js;
            Broadcast(s);
        }
    }

    public void NotifyClaude(string text)
    {
        Log.Write("claude");
        Broadcast(new JsonObject { ["t"] = "claude", ["text"] = text.Length > 300 ? text[..300] : text });
    }

    void Broadcast(JsonObject o)
    {
        foreach (var c in _clients.Keys) _ = Send(c, o);
    }

    static async Task Send(Client c, JsonObject o)
    {
        var bytes = Encoding.UTF8.GetBytes(o.ToJsonString() + "\n");
        await c.Lock.WaitAsync();
        try
        {
            using var cts = new CancellationTokenSource(5000);
            await c.Stream.WriteAsync(bytes, cts.Token);
        }
        catch { try { c.Tcp.Close(); } catch { } }
        finally { c.Lock.Release(); }
    }

    public void ForgetAll()
    {
        lock (_pairLock) { _settings.Tokens.Clear(); _settings.Save(); }
        foreach (var c in _clients.Keys) c.Tcp.Close();
    }
}
