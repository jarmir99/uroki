using System.IO.Pipes;

namespace DeckPC;

static class Program
{
    const string PipeName = "DeckPC";

    [STAThread]
    static void Main(string[] args)
    {
        // DeckPC.exe --claude [текст] — сигнал «Claude ответил» (например, из хука Claude Code)
        if (args.Length > 0 && args[0] == "--claude")
        {
            try
            {
                using var p = new NamedPipeClientStream(".", PipeName, PipeDirection.Out);
                p.Connect(1500);
                using var w = new StreamWriter(p);
                w.WriteLine(string.Join(" ", args.Skip(1)));
            }
            catch { }
            return;
        }

        if (args.Length > 0 && args[0] == "--install-camera") { Environment.ExitCode = VirtualCamera.Install(); return; }

        using var mutex = new Mutex(true, "DeckPC-single", out var first);
        if (!first)
        {
            MessageBox.Show("Deck уже запущен — значок возле часов.", "Deck");
            return;
        }

        Log.Write("start");
        var settings = Settings.Load();
        var server = new Server(settings);
        server.Start();
        _ = PipeLoop(server);
        VirtualCamera.Start();
        ClaudeWatcher.Start(server.NotifyClaude);

        ApplicationConfiguration.Initialize();
        Application.Run(new TrayApp(server, settings, args.Contains("--tray")));
    }

    static async Task PipeLoop(Server server)
    {
        while (true)
        {
            try
            {
                using var p = new NamedPipeServerStream(PipeName, PipeDirection.In);
                await p.WaitForConnectionAsync();
                using var r = new StreamReader(p);
                var text = await r.ReadLineAsync() ?? "";
                server.NotifyClaude(text);
            }
            catch { await Task.Delay(500); }
        }
    }
}

static class Log
{
    static readonly object L = new();
    public static void Write(string s)
    {
        try
        {
            lock (L)
            {
                var f = Path.Combine(Settings.Dir, "log.txt");
                Directory.CreateDirectory(Settings.Dir);
                if (File.Exists(f) && new FileInfo(f).Length > 500_000) File.Delete(f);
                File.AppendAllText(f, $"{DateTime.Now:HH:mm:ss} {s}\n");
            }
        }
        catch { }
    }
}
