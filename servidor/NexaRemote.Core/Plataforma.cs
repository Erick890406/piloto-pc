using System.Diagnostics;
using System.Text.Json.Nodes;

namespace NexaRemote.Core;

public sealed record MonitorInfo(int Index, string Name, int X, int Y, int W, int H, bool Primary);
public sealed record Fotograma(int Monitor, int W, int H, byte[] Jpeg);

/// <summary>
/// Acciones que dependen del sistema operativo. La implementación real es
/// Win32 (NexaRemote.Server); en Linux se usa la simulada registrada.
/// </summary>
public interface IPlatformActions
{
    void MouseMove(int dx, int dy);
    void MouseMoveTo(double x, double y); // 0..1 de la pantalla virtual
    void MouseClick(string button, int count);
    void MouseDown(string button);
    void MouseUp(string button);
    void MouseScroll(double dy, double dx, bool zoom);
    void KeyboardText(string text);
    void KeyboardKey(string key);
    void KeyboardCombo(IReadOnlyList<string> keys);
    void KeyboardReleaseAll(); // red de seguridad: soltar modificadores
    void KeyboardDown(string key);
    void KeyboardUp(string key);
    void Power(string action); // lock|sleep|hibernate|shutdown|restart|logoff|monitorOff
    IReadOnlyList<MonitorInfo> ScreenList();
    Fotograma CaptureFrame(int monitor, int quality, double scale);
    void OpenPath(string path);
    JsonArray ProcessList();
    void ProcessKill(int pid);
    JsonArray WindowList();
    void WindowAction(string action, string handle); // focus|minimize|maximize|close
    void Launch(string target);
    JsonObject Performance();
    string ClipboardGet();
    void ClipboardSet(string text);
    string CommandRun(string command);
    void TrayCd(bool open);
    void MagnifierToggle();
}

/// <summary>
/// Plataforma simulada para la prueba en Linux: registra cada acción en vez de
/// ejecutarla. Nunca apaga, nunca lanza programas, nunca ejecuta comandos.
/// </summary>
public sealed class AccionesSimuladas : IPlatformActions
{
    private readonly object _cerrojo = new();
    private readonly List<string> _registro = new();
    private string _portapapeles = "";

    public IReadOnlyList<string> Registro { get { lock (_cerrojo) return _registro.ToList(); } }
    private void Anotar(string s) { lock (_cerrojo) _registro.Add(s); }

    // JPEG 1x1 ámbar generado para la prueba (dato propio, sin assets externos).
    private static readonly byte[] JpegMinimo = Convert.FromBase64String(
        "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////" +
        "2wBDAf//////////////////////////////////////////////////////////////////////////////////////wAARCAABAAEDASIAAhEBAxEB/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/xAAUAQEAAAAAAAAAAAAAAAAAAAAA/8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAwDAQACEQMRAD8AvwH/2Q==");

    public void MouseMove(int dx, int dy) => Anotar($"mouse.move dx={dx} dy={dy}");
    public void MouseMoveTo(double x, double y) => Anotar($"mouse.moveTo x={x} y={y}");
    public void MouseClick(string button, int count) => Anotar($"mouse.click {button} x{count}");
    public void MouseDown(string button) => Anotar($"mouse.down {button}");
    public void MouseUp(string button) => Anotar($"mouse.up {button}");
    public void MouseScroll(double dy, double dx, bool zoom) => Anotar($"mouse.scroll dy={dy} dx={dx} zoom={zoom}");
    public void KeyboardText(string text) => Anotar($"keyboard.text \"{text}\"");
    public void KeyboardKey(string key) => Anotar($"keyboard.key {key}");
    public void KeyboardCombo(IReadOnlyList<string> keys) => Anotar($"keyboard.combo {string.Join("+", keys)}");
    public void KeyboardReleaseAll() => Anotar("keyboard.releaseAll");
    public void KeyboardDown(string key) => Anotar($"keyboard.down {key}");
    public void KeyboardUp(string key) => Anotar($"keyboard.up {key}");
    public void Power(string action) => Anotar($"power.{action} (simulado, no ejecutado)");
    public IReadOnlyList<MonitorInfo> ScreenList() =>
        new[] { new MonitorInfo(0, "Pantalla simulada", 0, 0, 1280, 720, true) };
    public Fotograma CaptureFrame(int monitor, int quality, double scale)
    {
        Anotar($"screen.frame monitor={monitor} quality={quality} scale={scale}");
        return new Fotograma(monitor, 1, 1, JpegMinimo);
    }
    public void OpenPath(string path) => Anotar($"files.open {path} (simulado)");
    public JsonArray ProcessList()
    {
        var arr = new JsonArray();
        foreach (var p in Process.GetProcesses().Take(50))
        {
            try { arr.Add(new JsonObject { ["pid"] = p.Id, ["name"] = p.ProcessName, ["windowTitle"] = "", ["memoryMB"] = Math.Round(p.WorkingSet64 / 1048576.0, 1) }); }
            catch { }
        }
        return arr;
    }
    public void ProcessKill(int pid) => Anotar($"process.kill {pid} (simulado, no ejecutado)");
    public JsonArray WindowList() => new();
    public void WindowAction(string action, string handle) => Anotar($"window.{action} {handle} (simulado)");
    public void Launch(string target) => Anotar($"launch {target} (simulado, no ejecutado)");
    public JsonObject Performance()
    {
        var discos = new JsonArray();
        foreach (var d in DriveInfo.GetDrives().Where(d => d.IsReady).Take(8))
            discos.Add(new JsonObject
            {
                ["name"] = d.Name,
                ["freeGB"] = Math.Round(d.AvailableFreeSpace / 1073741824.0, 1),
                ["totalGB"] = Math.Round(d.TotalSize / 1073741824.0, 1)
            });
        return new JsonObject
        {
            ["cpuPercent"] = 0,
            ["ramUsedMB"] = Math.Round((GC.GetGCMemoryInfo().TotalAvailableMemoryBytes - GC.GetGCMemoryInfo().TotalCommittedBytes) / 1048576.0),
            ["ramTotalMB"] = Math.Round(GC.GetGCMemoryInfo().TotalAvailableMemoryBytes / 1048576.0),
            ["disks"] = discos,
            ["netDownKBs"] = 0,
            ["netUpKBs"] = 0,
            ["uptimeSec"] = Environment.TickCount64 / 1000
        };
    }
    public string ClipboardGet() => _portapapeles;
    public void ClipboardSet(string text) { _portapapeles = text; Anotar("clipboard.set"); }
    public string CommandRun(string command)
    {
        Anotar($"command.run \"{command}\" (simulado, no ejecutado)");
        return "(simulado) comando no ejecutado en modo prueba";
    }
    public void TrayCd(bool open) => Anotar($"tray.cd open={open} (simulado)");
    public void MagnifierToggle() => Anotar("magnifier.toggle (simulado)");
}
