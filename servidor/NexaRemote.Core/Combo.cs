namespace NexaRemote.Core;

/// <summary>Parseo y validación de combinaciones de teclas: "ctrl+shift+t" o ["ctrl","shift","t"].</summary>
public static class Combo
{
    public static readonly HashSet<string> Modificadores = new(StringComparer.OrdinalIgnoreCase)
        { "ctrl", "control", "alt", "altgr", "shift", "win", "meta", "super" };

    public static readonly HashSet<string> TeclasNombradas = new(StringComparer.OrdinalIgnoreCase)
    {
        "enter","esc","escape","tab","space","backspace","delete","del","insert","home","end",
        "pageup","pagedown","up","down","left","right","win","menu","capslock","numlock","scrolllock",
        "printscreen","pause","volup","voldown","mute","playpause","play","pause_media","next","prev",
        "stop","browserback","browserforward","browserrefresh","search","mail",
        "f1","f2","f3","f4","f5","f6","f7","f8","f9","f10","f11","f12",
        "f13","f14","f15","f16","f17","f18","f19","f20","f21","f22","f23","f24",
        "minus","plus","comma","period","slash","backslash","semicolon","quote","bracketleft","bracketright","grave",
        "numpad0","numpad1","numpad2","numpad3","numpad4","numpad5","numpad6","numpad7","numpad8","numpad9",
        "multiply","add","subtract","decimal","divide"
    };

    public static string NormalizarTecla(string tecla)
    {
        var t = tecla.Trim().ToLowerInvariant();
        return t switch
        {
            "control" => "ctrl",
            "escape" => "esc",
            "del" => "delete",
            "meta" or "super" => "win",
            "pgup" => "pageup",
            "pgdn" or "pgdown" => "pagedown",
            _ => t
        };
    }

    public static bool EsTeclaValida(string tecla)
    {
        var t = NormalizarTecla(tecla);
        if (t.Length == 1) return !char.IsControl(t[0]); // «+» vale como tecla suelta (zoom)
        return Modificadores.Contains(t) || TeclasNombradas.Contains(t);
    }

    /// <summary>Devuelve la lista normalizada o null si la combinación no es válida.</summary>
    public static List<string>? Parsear(string? texto)
    {
        if (string.IsNullOrWhiteSpace(texto)) return null;
        return Parsear(texto.Split('+', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries));
    }

    public static List<string>? Parsear(IEnumerable<string>? teclas)
    {
        if (teclas == null) return null;
        var lista = teclas.Select(NormalizarTecla).Where(t => t.Length > 0).ToList();
        if (lista.Count == 0 || lista.Count > 6) return null;
        if (lista.Distinct().Count() != lista.Count) return null;
        if (!lista.All(EsTeclaValida)) return null;
        // Al menos una tecla que no sea modificador, salvo combo de solo win/alt.
        if (lista.All(t => Modificadores.Contains(t)) && lista.Count > 1) return null;
        // Modificadores primero, tecla principal al final (orden de pulsación).
        return lista.OrderBy(t => Modificadores.Contains(t) ? 0 : 1).ToList();
    }
}
