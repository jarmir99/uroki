using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace DeckPC;

/// <summary>Убирает из Windows камеру «Deck Camera», которую ставила версия 3.</summary>
static class OldCamera
{
    static string Dll => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "DeckPC", "softcam.dll");

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)] static extern bool MoveFileEx(string from, string? to, int flags);

    public static bool Installed
    {
        get
        {
            using var k = Registry.ClassesRoot.OpenSubKey(@"CLSID\{6D1F2A84-3C0B-4E6D-9A57-D2417E08B35C}");
            return k != null;
        }
    }

    public static void AskRemove()
    {
        try { Process.Start(new ProcessStartInfo(Environment.ProcessPath!, "--remove-camera") { UseShellExecute = true, Verb = "runas" })?.Dispose(); }
        catch { } // пользователь нажал «Нет»
    }

    /// <summary>Запускается с правами администратора.</summary>
    public static int Remove()
    {
        if (!File.Exists(Dll)) return 0;
        var psi = new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "regsvr32.exe")) { UseShellExecute = false };
        foreach (var a in new[] { "/s", "/u", Dll }) psi.ArgumentList.Add(a);
        using var p = Process.Start(psi)!;
        p.WaitForExit();
        try { File.Delete(Dll); Directory.Delete(Path.GetDirectoryName(Dll)!); }
        catch { MoveFileEx(Dll, null, 4); } // файл ещё занят другой программой: Windows удалит его при перезагрузке
        return p.ExitCode;
    }
}
