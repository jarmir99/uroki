using System.Drawing.Drawing2D;
using System.Net.NetworkInformation;
using System.Net.Sockets;

namespace DeckPC;

class TrayApp : ApplicationContext
{
    readonly NotifyIcon _tray;
    readonly PairForm _form;

    public TrayApp(Server server, Settings settings, bool hidden)
    {
        var icon = MakeIcon();
        _form = new PairForm(server) { Icon = icon };
        var menu = new ContextMenuStrip();
        menu.Items.Add("Открыть", null, (_, _) => ShowForm());
        menu.Items.Add("Отключить все телефоны", null, (_, _) => server.ForgetAll());
        menu.Items.Add("Выход", null, (_, _) => { _tray!.Visible = false; ExitThread(); });
        _tray = new NotifyIcon { Icon = icon, Text = "Deck", Visible = true, ContextMenuStrip = menu };
        _tray.MouseClick += (_, e) => { if (e.Button == MouseButtons.Left) ShowForm(); };
        _ = _form.Handle;
        if (!hidden) ShowForm();
    }

    void ShowForm() { _form.Show(); _form.WindowState = FormWindowState.Normal; _form.Activate(); }

    static Icon MakeIcon()
    {
        using var b = new Bitmap(32, 32);
        using (var g = Graphics.FromImage(b))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            for (var i = 0; i < 4; i++)
                g.FillEllipse(i == 3 ? new SolidBrush(PairForm.Coral) : Brushes.White, 3 + i % 2 * 14, 3 + i / 2 * 14, 12, 12);
        }
        return Icon.FromHandle(b.GetHicon());
    }
}

class PairForm : Form
{
    public static readonly Color Coral = Color.FromArgb(0xD9, 0x77, 0x57);
    static readonly Color Bg = Color.FromArgb(12, 12, 13), Dim = Color.FromArgb(140, 140, 146);
    readonly Server _server;
    readonly Label _status, _code, _ip;
    readonly LinkLabel _access, _cam, _cable;

    public PairForm(Server server)
    {
        _server = server;
        Text = "Deck";
        AutoScaleMode = AutoScaleMode.Dpi;
        AutoScaleDimensions = new SizeF(96, 96);
        ClientSize = new Size(340, 440);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Bg;
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 10);

        _status = Add("", 28, 24, 284, 24, 10, Dim);
        Add("Код для телефона", 28, 66, 284, 22, 9, Dim);
        _code = Add("", 22, 86, 300, 64, 34, Color.White);
        _ip = Add("", 28, 152, 284, 22, 9, Dim);

        var auto = new CheckBox { Text = "Запускать вместе с Windows", Bounds = new Rectangle(30, 194, 284, 26), Checked = Settings.Autostart, FlatStyle = FlatStyle.Flat };
        auto.CheckedChanged += (_, _) => Settings.Autostart = auto.Checked;
        Controls.Add(auto);

        var test = new Button { Text = "Проверить оповещение Claude", Bounds = new Rectangle(28, 240, 284, 42), FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(28, 28, 30) };
        test.FlatAppearance.BorderSize = 0;
        test.Click += (_, _) => server.NotifyClaude("Проверка: оповещение работает");
        Controls.Add(test);
        Add("Звонки в Zoom и Teams", 28, 300, 284, 22, 9, Dim);
        _cam = Link(322, VirtualCamera.AskInstall);
        _cable = Link(346, () => Open("https://vb-audio.com/Cable/"));
        Add("Окно можно закрыть: Deck останется возле часов", 28, 408, 300, 20, 8, Dim);

        _access = Link(376, () => Open("ms-settings:privacy-notifications"));
        _access.Text = "Windows не даёт читать уведомления. Разрешить";
        var poll = new System.Windows.Forms.Timer { Interval = 3000, Enabled = true };
        poll.Tick += (_, _) => { if (Visible) Refill(); };

        ClaudeWatcher.Changed += () => { if (IsHandleCreated) BeginInvoke(Refill); };
        server.Changed += () => { if (IsHandleCreated) BeginInvoke(Refill); };
        Refill();
    }

    static void Open(string url) => System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(url) { UseShellExecute = true });

    LinkLabel Link(int y, Action click)
    {
        var l = new LinkLabel { Bounds = new Rectangle(28, y, 300, 24), Font = new Font("Segoe UI", 10), LinkColor = Coral, ActiveLinkColor = Color.White, DisabledLinkColor = Color.White, LinkBehavior = LinkBehavior.HoverUnderline };
        l.LinkClicked += (_, _) => click();
        Controls.Add(l);
        return l;
    }

    static void Show(LinkLabel l, bool ok, string yes, string no)
    {
        var t = ok ? yes : no;
        if (l.Text != t) l.Text = t;
        l.Links[0].Enabled = !ok;
    }

    Label Add(string text, int x, int y, int w, int h, float size, Color c)
    {
        var l = new Label { Text = text, Bounds = new Rectangle(x, y, w, h), Font = new Font("Segoe UI", size), ForeColor = c };
        Controls.Add(l);
        return l;
    }

    void Refill()
    {
        _status.Text = _server.Error ?? (_server.Connected > 0 ? "Телефон подключён" : "Жду телефон");
        _status.ForeColor = _server.Error != null ? Coral : _server.Connected > 0 ? Color.White : Dim;
        _code.Text = _server.Code[..3] + " " + _server.Code[3..];
        _access.Visible = ClaudeWatcher.Status is not ("" or "Allowed");
        Show(_cam, VirtualCamera.Installed, "Камера «Deck Camera» готова", "Установить камеру");
        Show(_cable, CallAudio.HasCable, "Микрофон «CABLE Output» готов", "Скачать VB-Cable для микрофона");
        _ip.Text = "IP: " + LocalIp();
    }

    static string LocalIp()
    {
        try
        {
            return NetworkInterface.GetAllNetworkInterfaces()
                .Where(n => n.OperationalStatus == OperationalStatus.Up && n.GetIPProperties().GatewayAddresses.Any(g => g.Address.AddressFamily == AddressFamily.InterNetwork))
                .SelectMany(n => n.GetIPProperties().UnicastAddresses)
                .Where(a => a.Address.AddressFamily == AddressFamily.InterNetwork)
                .Select(a => a.Address.ToString()).FirstOrDefault() ?? "нет сети";
        }
        catch { return "?"; }
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (e.CloseReason == CloseReason.UserClosing) { e.Cancel = true; Hide(); }
        base.OnFormClosing(e);
    }
}
