using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace NexaRemote.Core;

/// <summary>Control del flujo de pantalla de una sesión (frame push con id:0).</summary>
public interface IControlPantalla
{
    void IniciarPantalla(int monitor, int quality, double scale, int fps);
    void DetenerPantalla();
}

public sealed class ErrorAccion(string mensaje) : Exception(mensaje);

/// <summary>
/// Dispatcher de acciones del protocolo v1 contra IPlatformActions.
/// Devuelve el objeto data de la respuesta result; lanza ErrorAccion con
/// mensaje en español si algo no se puede hacer.
/// </summary>
public sealed class Despachador
{
    public const string Version = "1.0.7";
    private const long MaxDescargaBytes = 25L * 1024 * 1024;

    private readonly IPlatformActions _plataforma;
    private readonly AlmacenAjustes _almacen;
    private readonly GuardRutas _guard;
    private readonly Catalogo _catalogo;
    private readonly Registro _registro;
    private readonly string _nombreServidor;

    public Despachador(IPlatformActions plataforma, AlmacenAjustes almacen, Catalogo catalogo,
        Registro registro, string nombreServidor)
    {
        _plataforma = plataforma;
        _almacen = almacen;
        _guard = new GuardRutas(() => almacen.Ajustes);
        _catalogo = catalogo;
        _registro = registro;
        _nombreServidor = nombreServidor;
    }

    private Ajustes Ajustes => _almacen.Ajustes;

    public async Task<JsonObject> EjecutarAsync(string accion, JsonElement p, IControlPantalla pantalla)
    {
        switch (accion)
        {
            case "ping":
                return new JsonObject
                {
                    ["pong"] = true, ["server"] = _nombreServidor, ["version"] = Version,
                    ["time"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()
                };

            // ---------- Ratón ----------
            case "mouse.move":
                _plataforma.MouseMove(Entero(p, "dx"), Entero(p, "dy"));
                return Vacio();
            case "mouse.moveTo":
                _plataforma.MouseMoveTo(
                    Math.Clamp(Decimal(p, "x"), 0, 1), Math.Clamp(Decimal(p, "y"), 0, 1));
                return Vacio();
            case "mouse.click":
                _plataforma.MouseClick(Boton(p), Entero(p, "count", 1) == 2 ? 2 : 1);
                return Vacio();
            case "mouse.down":
                _plataforma.MouseDown(Boton(p));
                return Vacio();
            case "mouse.up":
                _plataforma.MouseUp(Boton(p));
                return Vacio();
            case "mouse.scroll":
                _plataforma.MouseScroll(Decimal(p, "dy"), Decimal(p, "dx"), Booleano(p, "zoom"));
                return Vacio();

            // ---------- Teclado ----------
            case "keyboard.text":
                _plataforma.KeyboardText(Texto(p, "text") ?? "");
                return Vacio();
            case "keyboard.key":
            {
                var tecla = Combo.NormalizarTecla(Texto(p, "key") ?? "");
                if (!Combo.EsTeclaValida(tecla)) throw new ErrorAccion($"Tecla no reconocida: '{tecla}'.");
                _plataforma.KeyboardKey(tecla);
                return Vacio();
            }
            case "keyboard.down":
            {
                var tecla = Combo.NormalizarTecla(Texto(p, "key") ?? "");
                if (!Combo.EsTeclaValida(tecla)) throw new ErrorAccion($"Tecla no reconocida: '{tecla}'.");
                _plataforma.KeyboardDown(tecla);
                return Vacio();
            }
            case "keyboard.up":
            {
                var tecla = Combo.NormalizarTecla(Texto(p, "key") ?? "");
                if (!Combo.EsTeclaValida(tecla)) throw new ErrorAccion($"Tecla no reconocida: '{tecla}'.");
                _plataforma.KeyboardUp(tecla);
                return Vacio();
            }
            case "keyboard.releaseAll":
                _plataforma.KeyboardReleaseAll();
                return Vacio();
            case "keyboard.combo":
            {
                List<string>? combo = null;
                if (p.ValueKind == JsonValueKind.Object && p.TryGetProperty("keys", out var keys))
                {
                    combo = keys.ValueKind == JsonValueKind.Array
                        ? Combo.Parsear(keys.EnumerateArray().Select(k => k.GetString() ?? ""))
                        : Combo.Parsear(keys.GetString());
                }
                if (combo == null) throw new ErrorAccion("Combinación de teclas no válida.");
                _plataforma.KeyboardCombo(combo);
                return Vacio();
            }

            // ---------- Energía ----------
            case "power.lock": case "power.sleep": case "power.hibernate":
            case "power.shutdown": case "power.restart": case "power.logoff":
            case "power.monitorOff":
            {
                var op = accion["power.".Length..];
                if (op is "shutdown" or "restart" or "logoff" && !Booleano(p, "confirm"))
                    throw new ErrorAccion("Confirma la acción para continuar (confirm=true).");
                _registro.Escribir($"Energía: {op}");
                _plataforma.Power(op);
                return Vacio();
            }

            // ---------- Pantalla ----------
            case "screen.list":
            {
                var arr = new JsonArray();
                foreach (var m in _plataforma.ScreenList())
                    arr.Add(new JsonObject
                    {
                        ["index"] = m.Index, ["name"] = m.Name, ["x"] = m.X, ["y"] = m.Y,
                        ["w"] = m.W, ["h"] = m.H, ["primary"] = m.Primary
                    });
                return new JsonObject { ["monitors"] = arr };
            }
            case "screen.start":
                pantalla.IniciarPantalla(
                    Math.Max(0, Entero(p, "monitor")),
                    Math.Clamp(Entero(p, "quality", 70), 10, 95),
                    Math.Clamp(Decimal(p, "scale", 0.75), 0.1, 1.0),
                    Math.Clamp(Entero(p, "fps", 8), 1, 15));
                return Vacio();
            case "screen.stop":
                pantalla.DetenerPantalla();
                return Vacio();

            // ---------- Archivos ----------
            case "files.roots":
            {
                var arr = new JsonArray();
                foreach (var r in _guard.Raices())
                    arr.Add(new JsonObject { ["path"] = r, ["name"] = NombreRuta(r) });
                return new JsonObject { ["enabled"] = _guard.Activado, ["roots"] = arr };
            }
            case "files.list":
            {
                var ruta = RutaPermitida(p);
                if (!Directory.Exists(ruta)) throw new ErrorAccion("Esa carpeta no existe.");
                var arr = new JsonArray();
                foreach (var dir in Directory.GetDirectories(ruta).OrderBy(d => d))
                    arr.Add(Entrada(dir, true));
                foreach (var f in Directory.GetFiles(ruta).OrderBy(f => f))
                    arr.Add(Entrada(f, false));
                return new JsonObject { ["path"] = ruta, ["entries"] = arr };
            }
            case "files.open":
            {
                var ruta = RutaPermitida(p);
                if (!File.Exists(ruta) && !Directory.Exists(ruta)) throw new ErrorAccion("Eso no existe.");
                _plataforma.OpenPath(ruta);
                return Vacio();
            }
            case "files.download":
            {
                var ruta = RutaPermitida(p);
                var info = new FileInfo(ruta);
                if (!info.Exists) throw new ErrorAccion("Ese archivo no existe.");
                if (info.Length > MaxDescargaBytes)
                    throw new ErrorAccion("El archivo pasa de 25 MB y no se puede descargar así.");
                var bytes = await File.ReadAllBytesAsync(ruta);
                return new JsonObject
                {
                    ["name"] = info.Name, ["size"] = info.Length,
                    ["base64"] = Convert.ToBase64String(bytes)
                };
            }
            case "files.upload":
            {
                var destino = RutaPermitida(p);
                if (!Directory.Exists(destino)) throw new ErrorAccion("La carpeta destino no existe.");
                var nombre = GuardRutas.NombreSimpleValido(Texto(p, "name"))
                    ?? throw new ErrorAccion("Nombre de archivo no válido.");
                var b64 = Texto(p, "base64") ?? throw new ErrorAccion("Falta el contenido (base64).");
                byte[] bytes;
                try { bytes = Convert.FromBase64String(b64); }
                catch { throw new ErrorAccion("El contenido no es base64 válido."); }
                if (bytes.LongLength > MaxDescargaBytes)
                    throw new ErrorAccion("El archivo pasa de 25 MB y no se puede subir así.");
                var rutaFinal = Path.Combine(destino, nombre);
                await File.WriteAllBytesAsync(rutaFinal, bytes);
                _registro.Escribir($"Archivo subido: {rutaFinal} ({bytes.Length} bytes)");
                return new JsonObject { ["path"] = rutaFinal, ["size"] = bytes.Length };
            }
            case "files.rename":
            {
                var ruta = RutaPermitida(p);
                if (_guard.EsRaiz(ruta)) throw new ErrorAccion("No puedes renombrar una carpeta raíz permitida.");
                var nuevo = GuardRutas.NombreSimpleValido(Texto(p, "newName"))
                    ?? throw new ErrorAccion("Nombre nuevo no válido.");
                var destino = Path.Combine(Path.GetDirectoryName(ruta)!, nuevo);
                if (Directory.Exists(ruta)) Directory.Move(ruta, destino);
                else if (File.Exists(ruta)) File.Move(ruta, destino);
                else throw new ErrorAccion("Eso no existe.");
                return new JsonObject { ["path"] = destino };
            }
            case "files.delete":
            {
                var ruta = RutaPermitida(p);
                if (_guard.EsRaiz(ruta)) throw new ErrorAccion("No puedes borrar una carpeta raíz permitida.");
                if (Directory.Exists(ruta)) Directory.Delete(ruta, recursive: true);
                else if (File.Exists(ruta)) File.Delete(ruta);
                else throw new ErrorAccion("Eso no existe.");
                _registro.Escribir($"Borrado: {ruta}");
                return Vacio();
            }
            case "files.mkdir":
            {
                var ruta = RutaPermitida(p);
                Directory.CreateDirectory(ruta);
                return new JsonObject { ["path"] = ruta };
            }

            // ---------- Procesos y ventanas ----------
            case "process.list":
                return new JsonObject { ["processes"] = _plataforma.ProcessList() };
            case "process.kill":
            {
                var pid = Entero(p, "pid", -1);
                if (pid <= 0) throw new ErrorAccion("Falta el pid del proceso.");
                _registro.Escribir($"Cerrar proceso pid={pid}");
                _plataforma.ProcessKill(pid);
                return Vacio();
            }
            case "window.list":
                return new JsonObject { ["windows"] = _plataforma.WindowList() };
            case "window.focus": case "window.minimize": case "window.maximize": case "window.close":
            {
                var handle = Texto(p, "handle") ?? (p.ValueKind == JsonValueKind.Object &&
                    p.TryGetProperty("handle", out var h) && h.ValueKind == JsonValueKind.Number
                        ? h.GetRawText() : null);
                if (string.IsNullOrWhiteSpace(handle)) throw new ErrorAccion("Falta el handle de la ventana.");
                _plataforma.WindowAction(accion["window.".Length..], handle);
                return Vacio();
            }
            case "launch":
            {
                var target = Texto(p, "target");
                if (string.IsNullOrWhiteSpace(target)) throw new ErrorAccion("Falta qué lanzar (target).");
                _registro.Escribir($"Lanzar: {target}");
                _plataforma.Launch(target);
                return Vacio();
            }

            // ---------- Sistema ----------
            case "system.performance":
                return _plataforma.Performance();
            case "clipboard.get":
                return new JsonObject { ["text"] = _plataforma.ClipboardGet() };
            case "clipboard.set":
                _plataforma.ClipboardSet(Texto(p, "text") ?? "");
                return Vacio();
            case "command.run":
            {
                if (!Ajustes.ComandoActivado)
                    throw new ErrorAccion("Ejecutar comandos está apagado. Actívalo en el manager de tu PC si quieres usarlo.");
                var comando = Texto(p, "command");
                if (string.IsNullOrWhiteSpace(comando)) throw new ErrorAccion("Falta el comando.");
                _registro.Escribir($"Comando ejecutado: {comando}");
                var salida = await Task.Run(() => _plataforma.CommandRun(comando));
                return new JsonObject { ["output"] = salida };
            }
            case "tray.cd":
                _plataforma.TrayCd(Booleano(p, "open", true));
                return Vacio();
            case "magnifier.toggle":
                _plataforma.MagnifierToggle();
                return Vacio();

            // ---------- Catálogo ----------
            case "catalog.list":
                return new JsonObject { ["remotes"] = _catalogo.ListarTodos() };
            case "custom.list":
            {
                var arr = new JsonArray();
                foreach (var m in _catalogo.ListarPersonalizados()) arr.Add(m.DeepClone());
                return new JsonObject { ["remotes"] = arr };
            }

            default:
                throw new ErrorAccion($"Acción no conocida: {accion}");
        }
    }

    private static JsonObject Vacio() => new();

    private string RutaPermitida(JsonElement p)
    {
        if (!_guard.Activado)
            throw new ErrorAccion("Los archivos están apagados. Actívalos en el manager de tu PC y elige qué carpetas compartir.");
        var ruta = _guard.ResolverPermitida(Texto(p, "path"));
        return ruta ?? throw new ErrorAccion("Esa ruta está fuera de las carpetas permitidas.");
    }

    private static string NombreRuta(string ruta)
    {
        var n = Path.GetFileName(ruta.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar));
        return string.IsNullOrEmpty(n) ? ruta : n;
    }

    private static JsonObject Entrada(string ruta, bool esCarpeta)
    {
        var obj = new JsonObject
        {
            ["name"] = Path.GetFileName(ruta),
            ["path"] = ruta,
            ["isDir"] = esCarpeta,
            ["modified"] = (esCarpeta ? Directory.GetLastWriteTimeUtc(ruta) : File.GetLastWriteTimeUtc(ruta))
                .ToString("o")
        };
        if (!esCarpeta)
        {
            try { obj["size"] = new FileInfo(ruta).Length; } catch { obj["size"] = 0; }
        }
        return obj;
    }

    // ---- Lectura tolerante de params ----
    private static bool Tiene(JsonElement p, string nombre, out JsonElement v)
    {
        v = default;
        return p.ValueKind == JsonValueKind.Object && p.TryGetProperty(nombre, out v);
    }

    public static int Entero(JsonElement p, string nombre, int defecto = 0)
    {
        if (!Tiene(p, nombre, out var v)) return defecto;
        return v.ValueKind switch
        {
            JsonValueKind.Number when v.TryGetInt32(out var i) => i,
            JsonValueKind.Number => (int)Math.Round(v.GetDouble()),
            JsonValueKind.String when int.TryParse(v.GetString(), out var s) => s,
            _ => defecto
        };
    }

    public static double Decimal(JsonElement p, string nombre, double defecto = 0)
    {
        if (!Tiene(p, nombre, out var v)) return defecto;
        return v.ValueKind switch
        {
            JsonValueKind.Number => v.GetDouble(),
            JsonValueKind.String when double.TryParse(v.GetString(),
                System.Globalization.NumberStyles.Any,
                System.Globalization.CultureInfo.InvariantCulture, out var s) => s,
            _ => defecto
        };
    }

    public static bool Booleano(JsonElement p, string nombre, bool defecto = false)
    {
        if (!Tiene(p, nombre, out var v)) return defecto;
        return v.ValueKind switch
        {
            JsonValueKind.True => true,
            JsonValueKind.False => false,
            JsonValueKind.String => bool.TryParse(v.GetString(), out var b) ? b : defecto,
            _ => defecto
        };
    }

    public static string? Texto(JsonElement p, string nombre)
    {
        if (!Tiene(p, nombre, out var v)) return null;
        return v.ValueKind == JsonValueKind.String ? v.GetString() : v.GetRawText().Trim('"');
    }

    private static string Boton(JsonElement p)
    {
        var b = (Texto(p, "button") ?? "left").ToLowerInvariant();
        return b is "left" or "right" or "middle" ? b : "left";
    }
}
