using System.Runtime.InteropServices;

namespace NexaRemote.Server;

/// <summary>Entrada real Win32 con SendInput: ratón, teclado Unicode, combos y multimedia.</summary>
internal static class EntradaWin32
{
    private const uint INPUT_MOUSE = 0;
    private const uint INPUT_KEYBOARD = 1;
    private const uint MOUSEEVENTF_MOVE = 0x0001;
    private const uint MOUSEEVENTF_LEFTDOWN = 0x0002;
    private const uint MOUSEEVENTF_LEFTUP = 0x0004;
    private const uint MOUSEEVENTF_RIGHTDOWN = 0x0008;
    private const uint MOUSEEVENTF_RIGHTUP = 0x0010;
    private const uint MOUSEEVENTF_MIDDLEDOWN = 0x0020;
    private const uint MOUSEEVENTF_MIDDLEUP = 0x0040;
    private const uint MOUSEEVENTF_WHEEL = 0x0800;
    private const uint MOUSEEVENTF_HWHEEL = 0x1000;
    private const uint MOUSEEVENTF_ABSOLUTE = 0x8000;
    private const uint MOUSEEVENTF_VIRTUALDESK = 0x4000;
    private const uint KEYEVENTF_EXTENDEDKEY = 0x0001;
    private const uint KEYEVENTF_KEYUP = 0x0002;
    private const uint KEYEVENTF_UNICODE = 0x0004;

    [StructLayout(LayoutKind.Sequential)]
    private struct MOUSEINPUT
    {
        public int dx, dy;
        public uint mouseData, dwFlags, time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct KEYBDINPUT
    {
        public ushort wVk, wScan;
        public uint dwFlags, time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Explicit)]
    private struct INPUT
    {
        [FieldOffset(0)] public uint type;
        [FieldOffset(8)] public MOUSEINPUT mi;
        [FieldOffset(8)] public KEYBDINPUT ki;
    }

    [DllImport("user32.dll", SetLastError = true)]
    private static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    [DllImport("user32.dll")]
    private static extern short VkKeyScanW(char ch);

    private static void Enviar(params INPUT[] entradas)
    {
        if (entradas.Length == 0) return;
        SendInput((uint)entradas.Length, entradas, Marshal.SizeOf<INPUT>());
    }

    private static INPUT Raton(uint flags, int dx = 0, int dy = 0, uint datos = 0) => new()
    {
        type = INPUT_MOUSE,
        mi = new MOUSEINPUT { dx = dx, dy = dy, mouseData = datos, dwFlags = flags }
    };

    private static INPUT Tecla(ushort vk, bool soltar, bool extendida = false) => new()
    {
        type = INPUT_KEYBOARD,
        ki = new KEYBDINPUT
        {
            wVk = vk,
            dwFlags = (soltar ? KEYEVENTF_KEYUP : 0) | (extendida ? KEYEVENTF_EXTENDEDKEY : 0)
        }
    };

    private static INPUT Unicode(char c, bool soltar) => new()
    {
        type = INPUT_KEYBOARD,
        ki = new KEYBDINPUT
        {
            wVk = 0,
            wScan = c,
            dwFlags = KEYEVENTF_UNICODE | (soltar ? KEYEVENTF_KEYUP : 0)
        }
    };

    public static void MoverRelativo(int dx, int dy) => Enviar(Raton(MOUSEEVENTF_MOVE, dx, dy));

    public static void MoverAbsoluto(double x, double y)
    {
        // 0..1 de la pantalla virtual -> 0..65535 de SendInput con VIRTUALDESK.
        var ax = (int)Math.Round(Math.Clamp(x, 0, 1) * 65535);
        var ay = (int)Math.Round(Math.Clamp(y, 0, 1) * 65535);
        Enviar(Raton(MOUSEEVENTF_MOVE | MOUSEEVENTF_ABSOLUTE | MOUSEEVENTF_VIRTUALDESK, ax, ay));
    }

    private static (uint down, uint up) BanderasBoton(string boton) => boton switch
    {
        "right" => (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP),
        "middle" => (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP),
        _ => (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP)
    };

    public static void PulsarBoton(string boton)
    {
        var (down, _) = BanderasBoton(boton);
        Enviar(Raton(down));
    }

    public static void SoltarBoton(string boton)
    {
        var (_, up) = BanderasBoton(boton);
        Enviar(Raton(up));
    }

    public static void Clic(string boton, int veces)
    {
        var (down, up) = BanderasBoton(boton);
        for (var i = 0; i < Math.Clamp(veces, 1, 2); i++)
        {
            Enviar(Raton(down));
            Thread.Sleep(30);
            Enviar(Raton(up));
            if (i == 0 && veces > 1) Thread.Sleep(60);
        }
    }

    public static void Rueda(double dy, double dx, bool zoom)
    {
        // dy/dx en «muescas» de rueda (120 por muesca); zoom = Ctrl + rueda.
        if (zoom) PulsarTecla("ctrl", soltar: false);
        try
        {
            if (Math.Abs(dy) > 0.001)
                Enviar(Raton(MOUSEEVENTF_WHEEL, datos: unchecked((uint)(int)Math.Round(dy * 120))));
            if (Math.Abs(dx) > 0.001)
                Enviar(Raton(MOUSEEVENTF_HWHEEL, datos: unchecked((uint)(int)Math.Round(dx * 120))));
        }
        finally
        {
            if (zoom) PulsarTecla("ctrl", soltar: true);
        }
    }

    /// <summary>
    /// Texto Unicode tal cual (acentos, ñ, emojis por pares sustitutos).
    /// Carácter a carácter con pausa breve: en lote o sin pausa, el Bloc de
    /// notas de Windows 11 perdía caracteres y repetía el último (defecto
    /// real 2026-12-22: «Prueba Nexa 333…»).
    /// </summary>
    public static void EscribirTexto(string texto)
    {
        foreach (var c in texto)
        {
            switch (c)
            {
                case '\r': break;
                case '\n': PulsarYSoltar("enter"); break;
                case '\t': PulsarYSoltar("tab"); break;
                default:
                {
                    // Tecla real según la distribución del teclado cuando
                    // existe (ASCII y signos): KEYEVENTF_UNICODE perdía
                    // caracteres en el Bloc de notas de Windows 11.
                    var scan = VkKeyScanW(c);
                    if (scan != -1)
                    {
                        var vk = (ushort)(scan & 0xFF);
                        var estado = (scan >> 8) & 0xFF;
                        if ((estado & 1) != 0) Enviar(Tecla(0x10, soltar: false));
                        if ((estado & 2) != 0) Enviar(Tecla(0x11, soltar: false));
                        if ((estado & 4) != 0) Enviar(Tecla(0x12, soltar: false));
                        Enviar(Tecla(vk, soltar: false));
                        Thread.Sleep(12);
                        Enviar(Tecla(vk, soltar: true));
                        if ((estado & 4) != 0) Enviar(Tecla(0x12, soltar: true));
                        if ((estado & 2) != 0) Enviar(Tecla(0x11, soltar: true));
                        if ((estado & 1) != 0) Enviar(Tecla(0x10, soltar: true));
                    }
                    else
                    {
                        Enviar(Unicode(c, soltar: false));
                        Thread.Sleep(12);
                        Enviar(Unicode(c, soltar: true));
                    }
                    Thread.Sleep(12);
                    break;
                }
            }
        }
    }

    public static void PulsarYSoltar(string tecla)
    {
        var vk = CodigoVirtual(tecla);
        if (vk == 0)
        {
            // Carácter suelto sin VK directo: se escribe como Unicode.
            if (tecla.Length == 1) EscribirTexto(tecla);
            return;
        }
        Enviar(Tecla(vk, soltar: false, EsExtendida(vk)));
        Thread.Sleep(15);
        Enviar(Tecla(vk, soltar: true, EsExtendida(vk)));
    }

    /// <summary>
    /// Red de seguridad: suelta Shift/Ctrl/Alt/Win en la PC. Se llama al
    /// salir de Teclado, cerrar el teclado o desconectar, para que
    /// ningún modificador quede pegado sin que Erick lo pida.
    /// </summary>
    public static void SoltarModificadores()
    {
        foreach (var vk in new ushort[] { 0x10, 0xA0, 0xA1, 0x11, 0xA2, 0xA3,
                                          0x12, 0xA4, 0xA5, 0x5B, 0x5C })
        {
            Enviar(Tecla(vk, soltar: true, EsExtendida(vk)));
        }
    }

    public static void PulsarTecla(string tecla, bool soltar)
    {
        var vk = CodigoVirtual(tecla);
        if (vk != 0) Enviar(Tecla(vk, soltar, EsExtendida(vk)));
    }

    /// <summary>Combo: modificadores abajo en orden, tecla principal, todo arriba al revés.</summary>
    public static void Combo(IReadOnlyList<string> teclas)
    {
        var modificadores = teclas.Where(t => t is "ctrl" or "alt" or "altgr" or "shift" or "win").ToList();
        var principales = teclas.Where(t => t is not ("ctrl" or "alt" or "altgr" or "shift" or "win")).ToList();
        foreach (var m in modificadores) PulsarTecla(m, soltar: false);
        Thread.Sleep(20);
        try
        {
            foreach (var p in principales) PulsarYSoltar(p);
            if (principales.Count == 0 && modificadores.Count == 1)
            {
                // Solo win/alt: ya quedó pulsado; se suelta abajo y actúa como toque.
            }
        }
        finally
        {
            Thread.Sleep(20);
            for (var i = modificadores.Count - 1; i >= 0; i--)
                PulsarTecla(modificadores[i], soltar: true);
        }
    }

    private static bool EsExtendida(ushort vk) => vk switch
    {
        0x21 or 0x22 or 0x23 or 0x24 or 0x25 or 0x26 or 0x27 or 0x28 or // PgUp PgDn End Home flechas
        0x2D or 0x2E or 0x5B or 0x5C or 0x5D or 0x6F or 0x90 or 0xA3 or 0xA5 => true,
        _ => false
    };

    public static ushort CodigoVirtual(string tecla)
    {
        var t = tecla.Trim().ToLowerInvariant();
        if (t.Length == 1)
        {
            var c = char.ToUpperInvariant(t[0]);
            if (c is >= 'A' and <= 'Z' or >= '0' and <= '9') return c;
            var escaneo = VkKeyScanW(t[0]);
            return escaneo == -1 ? (ushort)0 : (ushort)(escaneo & 0xFF);
        }
        return t switch
        {
            "ctrl" or "control" => 0x11,
            "alt" => 0x12,
            "altgr" => 0xA5,
            "shift" => 0x10,
            "win" or "meta" or "super" => 0x5B,
            "menu" => 0x5D,
            "enter" => 0x0D,
            "esc" or "escape" => 0x1B,
            "tab" => 0x09,
            "space" => 0x20,
            "backspace" => 0x08,
            "delete" or "del" => 0x2E,
            "insert" => 0x2D,
            "home" => 0x24,
            "end" => 0x23,
            "pageup" => 0x21,
            "pagedown" => 0x22,
            "left" => 0x25,
            "up" => 0x26,
            "right" => 0x27,
            "down" => 0x28,
            "capslock" => 0x14,
            "numlock" => 0x90,
            "scrolllock" => 0x91,
            "printscreen" => 0x2C,
            "pause" => 0x13,
            "volup" => 0xAF,
            "voldown" => 0xAE,
            "mute" => 0xAD,
            "playpause" or "play" or "pause_media" => 0xB3,
            "next" => 0xB0,
            "prev" => 0xB1,
            "stop" => 0xB2,
            "browserback" => 0xA6,
            "browserforward" => 0xA7,
            "browserrefresh" => 0xA8,
            "search" => 0xAA,
            "mail" => 0xB4,
            "minus" => 0xBD,
            "plus" => 0xBB,
            "comma" => 0xBC,
            "period" => 0xBE,
            "slash" => 0xBF,
            "backslash" => 0xDC,
            "semicolon" => 0xBA,
            "quote" => 0xDE,
            "bracketleft" => 0xDB,
            "bracketright" => 0xDD,
            "grave" => 0xC0,
            "multiply" => 0x6A,
            "add" => 0x6B,
            "subtract" => 0x6D,
            "decimal" => 0x6E,
            "divide" => 0x6F,
            _ => t.StartsWith('f') && int.TryParse(t[1..], out var f) && f is >= 1 and <= 24
                ? (ushort)(0x70 + f - 1)
                : t.StartsWith("numpad") && int.TryParse(t[6..], out var n) && n is >= 0 and <= 9
                    ? (ushort)(0x60 + n)
                    : (ushort)0
        };
    }
}
