using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Net.NetworkInformation;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.Json.Nodes;
using System.Windows.Forms;
using NexaRemote.Core;

namespace NexaRemote.Server;

/// <summary>Implementación Win32 real de las acciones del protocolo.</summary>
public sealed class AccionesWindows : IPlatformActions
{
    // ---------- Ratón y teclado ----------
    public void MouseMove(int dx, int dy) => EntradaWin32.MoverRelativo(dx, dy);
    public void MouseMoveTo(double x, double y) => EntradaWin32.MoverAbsoluto(x, y);
    public void MouseClick(string button, int count) => EntradaWin32.Clic(button, count);
    public void MouseDown(string button) => EntradaWin32.PulsarBoton(button);
    public void MouseUp(string button) => EntradaWin32.SoltarBoton(button);
    public void MouseScroll(double dy, double dx, bool zoom) => EntradaWin32.Rueda(dy, dx, zoom);
    public void KeyboardText(string text) => EntradaWin32.EscribirTexto(text);
    public void KeyboardKey(string key) => EntradaWin32.PulsarYSoltar(key);
    public void KeyboardCombo(IReadOnlyList<string> keys) => EntradaWin32.Combo(keys);
    public void KeyboardReleaseAll() => EntradaWin32.SoltarModificadores();
    public void KeyboardDown(string key) => EntradaWin32.PulsarTecla(key, soltar: false);
    public void KeyboardUp(string key) => EntradaWin32.PulsarTecla(key, soltar: true);

    // ---------- Energía ----------
    [DllImport("user32.dll")] private static extern bool LockWorkStation();
    [DllImport("powrprof.dll", SetLastError = true)]
    private static extern bool SetSuspendState(bool hibernate, bool forceCritical, bool disableWakeEvent);
    [DllImport("user32.dll")]
    private static extern IntPtr SendMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    public void Power(string action)
    {
        switch (action)
        {
            case "lock": LockWorkStation(); break;
            case "sleep": SetSuspendState(false, false, false); break;
            case "hibernate": SetSuspendState(true, false, false); break;
            case "shutdown": EjecutarOculto("shutdown.exe", "/s /t 0"); break;
            case "restart": EjecutarOculto("shutdown.exe", "/r /t 0"); break;
            case "logoff": EjecutarOculto("shutdown.exe", "/l"); break;
            case "monitorOff":
                // HWND_BROADCAST, WM_SYSCOMMAND, SC_MONITORPOWER, apagado (2)
                SendMessage(new IntPtr(0xFFFF), 0x0112, new IntPtr(0xF170), new IntPtr(2));
                break;
            default: throw new ErrorAccion($"Acción de energía no conocida: {action}");
        }
    }

    private static void EjecutarOculto(string programa, string argumentos)
    {
        Process.Start(new ProcessStartInfo(programa, argumentos)
        {
            UseShellExecute = false,
            CreateNoWindow = true
        });
    }

    // ---------- Pantalla ----------
    public IReadOnlyList<MonitorInfo> ScreenList()
    {
        var pantallas = Screen.AllScreens;
        var lista = new List<MonitorInfo>();
        for (var i = 0; i < pantallas.Length; i++)
        {
            var s = pantallas[i];
            lista.Add(new MonitorInfo(i, s.DeviceName, s.Bounds.X, s.Bounds.Y,
                s.Bounds.Width, s.Bounds.Height, s.Primary));
        }
        return lista;
    }

    public Fotograma CaptureFrame(int monitor, int quality, double scale)
    {
        var pantallas = Screen.AllScreens;
        if (pantallas.Length == 0) throw new ErrorAccion("No se encontró ninguna pantalla.");
        var indice = Math.Clamp(monitor, 0, pantallas.Length - 1);
        var limites = pantallas[indice].Bounds;
        using var completo = new Bitmap(limites.Width, limites.Height, PixelFormat.Format32bppArgb);
        using (var g = Graphics.FromImage(completo))
            g.CopyFromScreen(limites.X, limites.Y, 0, 0, limites.Size, CopyPixelOperation.SourceCopy);

        var ancho = Math.Max(1, (int)Math.Round(limites.Width * scale));
        var alto = Math.Max(1, (int)Math.Round(limites.Height * scale));
        Bitmap aCodificar = completo;
        Bitmap? reducido = null;
        if (ancho != limites.Width || alto != limites.Height)
        {
            reducido = new Bitmap(ancho, alto, PixelFormat.Format32bppArgb);
            using var g = Graphics.FromImage(reducido);
            g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.Bilinear;
            g.DrawImage(completo, 0, 0, ancho, alto);
            aCodificar = reducido;
        }
        try
        {
            var codec = ImageCodecInfo.GetImageEncoders().First(c => c.FormatID == ImageFormat.Jpeg.Guid);
            using var parametros = new EncoderParameters(1);
            parametros.Param[0] = new EncoderParameter(System.Drawing.Imaging.Encoder.Quality, (long)Math.Clamp(quality, 10, 95));
            using var ms = new MemoryStream();
            aCodificar.Save(ms, codec, parametros);
            return new Fotograma(indice, ancho, alto, ms.ToArray());
        }
        finally { reducido?.Dispose(); }
    }

    // ---------- Archivos / lanzar ----------
    public void OpenPath(string path) => AbrirConShell(path);
    public void Launch(string target) => AbrirConShell(target);

    private static void AbrirConShell(string destino)
    {
        try
        {
            Process.Start(new ProcessStartInfo(destino) { UseShellExecute = true });
        }
        catch (Exception ex)
        {
            throw new ErrorAccion($"No pude abrir «{destino}»: {ex.Message}");
        }
    }

    // ---------- Procesos y ventanas ----------
    public JsonArray ProcessList()
    {
        var arr = new JsonArray();
        foreach (var p in Process.GetProcesses().OrderBy(p => p.ProcessName))
        {
            try
            {
                arr.Add(new JsonObject
                {
                    ["pid"] = p.Id,
                    ["name"] = p.ProcessName,
                    ["windowTitle"] = p.MainWindowTitle ?? "",
                    ["memoryMB"] = Math.Round(p.WorkingSet64 / 1048576.0, 1)
                });
            }
            catch { /* proceso que se cerró mientras listábamos */ }
            finally { p.Dispose(); }
        }
        return arr;
    }

    public void ProcessKill(int pid)
    {
        try
        {
            using var p = Process.GetProcessById(pid);
            p.Kill(entireProcessTree: false);
        }
        catch (ArgumentException) { throw new ErrorAccion("Ese proceso ya no existe."); }
        catch (Exception ex) { throw new ErrorAccion($"No pude cerrar el proceso {pid}: {ex.Message}"); }
    }

    private delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);
    [DllImport("user32.dll")] private static extern bool EnumWindows(EnumWindowsProc callback, IntPtr lParam);
    [DllImport("user32.dll")] private static extern bool IsWindowVisible(IntPtr hWnd);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetWindowTextW(IntPtr hWnd, StringBuilder texto, int maximo);
    [DllImport("user32.dll")] private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint pid);
    [DllImport("user32.dll")] private static extern bool SetForegroundWindow(IntPtr hWnd);
    [DllImport("user32.dll")] private static extern bool ShowWindow(IntPtr hWnd, int comando);
    [DllImport("user32.dll")] private static extern bool PostMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    public JsonArray WindowList()
    {
        var arr = new JsonArray();
        EnumWindows((hWnd, _) =>
        {
            if (!IsWindowVisible(hWnd)) return true;
            var sb = new StringBuilder(512);
            if (GetWindowTextW(hWnd, sb, sb.Capacity) == 0) return true;
            GetWindowThreadProcessId(hWnd, out var pid);
            arr.Add(new JsonObject
            {
                ["handle"] = hWnd.ToInt64().ToString(),
                ["title"] = sb.ToString(),
                ["pid"] = (int)pid
            });
            return true;
        }, IntPtr.Zero);
        return arr;
    }

    public void WindowAction(string action, string handle)
    {
        if (!long.TryParse(handle, out var valor) || valor == 0)
            throw new ErrorAccion("Ventana no válida.");
        var hWnd = new IntPtr(valor);
        switch (action)
        {
            case "focus": ShowWindow(hWnd, 9 /* SW_RESTORE */); SetForegroundWindow(hWnd); break;
            case "minimize": ShowWindow(hWnd, 6 /* SW_MINIMIZE */); break;
            case "maximize": ShowWindow(hWnd, 3 /* SW_MAXIMIZE */); SetForegroundWindow(hWnd); break;
            case "close": PostMessage(hWnd, 0x0010 /* WM_CLOSE */, IntPtr.Zero, IntPtr.Zero); break;
            default: throw new ErrorAccion($"Acción de ventana no conocida: {action}");
        }
    }

    // ---------- Rendimiento ----------
    [StructLayout(LayoutKind.Sequential)]
    private struct FILETIME { public uint Low, High; }
    [DllImport("kernel32.dll")]
    private static extern bool GetSystemTimes(out FILETIME idle, out FILETIME kernel, out FILETIME user);

    [StructLayout(LayoutKind.Sequential)]
    private struct MEMORYSTATUSEX
    {
        public uint dwLength, dwMemoryLoad;
        public ulong ullTotalPhys, ullAvailPhys, ullTotalPageFile, ullAvailPageFile,
            ullTotalVirtual, ullAvailVirtual, ullAvailExtendedVirtual;
    }
    [DllImport("kernel32.dll")]
    private static extern bool GlobalMemoryStatusEx(ref MEMORYSTATUSEX buffer);

    private (ulong idle, ulong total, DateTime cuando)? _cpuAnterior;
    private (long bajada, long subida, DateTime cuando)? _redAnterior;

    private static ulong AEntero(FILETIME t) => ((ulong)t.High << 32) | t.Low;

    public JsonObject Performance()
    {
        double cpu = 0;
        if (GetSystemTimes(out var idle, out var kernel, out var user))
        {
            var idleTotal = AEntero(idle);
            var total = AEntero(kernel) + AEntero(user);
            if (_cpuAnterior is { } anterior && total > anterior.total)
            {
                var dTotal = total - anterior.total;
                var dIdle = idleTotal - anterior.idle;
                cpu = Math.Clamp(100.0 * (1.0 - (double)dIdle / dTotal), 0, 100);
            }
            _cpuAnterior = (idleTotal, total, DateTime.UtcNow);
        }

        var memoria = new MEMORYSTATUSEX { dwLength = (uint)Marshal.SizeOf<MEMORYSTATUSEX>() };
        double ramTotal = 0, ramUsada = 0;
        if (GlobalMemoryStatusEx(ref memoria))
        {
            ramTotal = memoria.ullTotalPhys / 1048576.0;
            ramUsada = (memoria.ullTotalPhys - memoria.ullAvailPhys) / 1048576.0;
        }

        var discos = new JsonArray();
        foreach (var d in DriveInfo.GetDrives().Where(d => d.IsReady && d.DriveType == DriveType.Fixed))
            discos.Add(new JsonObject
            {
                ["name"] = d.Name,
                ["freeGB"] = Math.Round(d.AvailableFreeSpace / 1073741824.0, 1),
                ["totalGB"] = Math.Round(d.TotalSize / 1073741824.0, 1)
            });

        long bajada = 0, subida = 0;
        foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (nic.OperationalStatus != OperationalStatus.Up) continue;
            if (nic.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
            var stats = nic.GetIPStatistics();
            bajada += stats.BytesReceived;
            subida += stats.BytesSent;
        }
        double abajoKBs = 0, arribaKBs = 0;
        var ahora = DateTime.UtcNow;
        if (_redAnterior is { } red)
        {
            var segundos = Math.Max(0.1, (ahora - red.cuando).TotalSeconds);
            abajoKBs = Math.Max(0, (bajada - red.bajada) / 1024.0 / segundos);
            arribaKBs = Math.Max(0, (subida - red.subida) / 1024.0 / segundos);
        }
        _redAnterior = (bajada, subida, ahora);

        return new JsonObject
        {
            ["cpuPercent"] = Math.Round(cpu, 1),
            ["ramUsedMB"] = Math.Round(ramUsada),
            ["ramTotalMB"] = Math.Round(ramTotal),
            ["disks"] = discos,
            ["netDownKBs"] = Math.Round(abajoKBs, 1),
            ["netUpKBs"] = Math.Round(arribaKBs, 1),
            ["uptimeSec"] = Environment.TickCount64 / 1000
        };
    }

    // ---------- Portapapeles (hilo STA) ----------
    private static T EnHiloSta<T>(Func<T> funcion)
    {
        T resultado = default!;
        Exception? error = null;
        var hilo = new Thread(() =>
        {
            try { resultado = funcion(); }
            catch (Exception ex) { error = ex; }
        });
        hilo.SetApartmentState(ApartmentState.STA);
        hilo.Start();
        hilo.Join(TimeSpan.FromSeconds(5));
        if (error != null) throw new ErrorAccion($"Portapapeles: {error.Message}");
        return resultado;
    }

    public string ClipboardGet() => EnHiloSta(() =>
        Clipboard.ContainsText() ? Clipboard.GetText() : "");

    public void ClipboardSet(string text) => EnHiloSta(() =>
    {
        if (string.IsNullOrEmpty(text)) Clipboard.Clear();
        else Clipboard.SetText(text);
        return true;
    });

    // ---------- Comando (solo si el ajuste lo permite; lo comprueba el despachador) ----------
    public string CommandRun(string command)
    {
        using var proceso = new Process();
        proceso.StartInfo = new ProcessStartInfo("cmd.exe", "/c " + command)
        {
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8
        };
        proceso.Start();
        var salida = proceso.StandardOutput.ReadToEndAsync();
        var errores = proceso.StandardError.ReadToEndAsync();
        if (!proceso.WaitForExit(30_000))
        {
            try { proceso.Kill(entireProcessTree: true); } catch { }
            throw new ErrorAccion("El comando tardó más de 30 segundos y lo detuve.");
        }
        var texto = (salida.GetAwaiter().GetResult() + errores.GetAwaiter().GetResult()).Trim();
        if (texto.Length > 20_000) texto = texto[..20_000] + "\n… (salida recortada)";
        return texto.Length == 0 ? $"(sin salida, código {proceso.ExitCode})" : texto;
    }

    // ---------- Bandeja CD y lupa ----------
    [DllImport("winmm.dll", CharSet = CharSet.Unicode)]
    private static extern int mciSendStringW(string comando, StringBuilder? retorno, int retornoLen, IntPtr callback);

    public void TrayCd(bool open)
    {
        var comando = open ? "set cdaudio door open" : "set cdaudio door closed";
        var resultado = mciSendStringW(comando, null, 0, IntPtr.Zero);
        if (resultado != 0)
            throw new ErrorAccion("No encontré una bandeja de CD/DVD en tu PC.");
    }

    public void MagnifierToggle()
    {
        var lupa = Process.GetProcessesByName("Magnify");
        if (lupa.Length > 0)
        {
            foreach (var p in lupa) { try { p.Kill(); } catch { } p.Dispose(); }
        }
        else
        {
            Process.Start(new ProcessStartInfo("magnify.exe") { UseShellExecute = true });
        }
    }
}
