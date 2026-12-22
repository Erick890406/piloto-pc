using System.Text.Json;
using System.Text.Json.Nodes;

namespace NexaRemote.Core;

/// <summary>
/// Catálogo de mandos + mandos personalizados (remote.json).
/// Orden de búsqueda del catálogo (catalogo.json lo mantiene otro agente):
///   1. %AppData%\NexaRemote\remotos\catalogo.json
///   2. carpeta del exe\catalogo\catalogo.json
///   3. ..\..\catalogo\catalogo.json relativo al exe
///   4. ..\..\catalogo\catalogo.json relativo al cwd (y .\catalogo\catalogo.json)
/// Si no existe, se sirve el catálogo esencial mínimo embebido como datos.
/// Los personalizados viven en %AppData%\NexaRemote\remotos\&lt;carpeta&gt;\remote.json.
/// </summary>
public sealed class Catalogo
{
    private readonly string _carpetaDatos;
    private readonly Registro _registro;

    public Catalogo(string carpetaDatos, Registro registro)
    {
        _carpetaDatos = carpetaDatos;
        _registro = registro;
    }

    public string CarpetaRemotos => Path.Combine(_carpetaDatos, "remotos");

    public IEnumerable<string> RutasCandidatasCatalogo()
    {
        var exe = AppContext.BaseDirectory;
        var cwd = Directory.GetCurrentDirectory();
        yield return Path.Combine(CarpetaRemotos, "catalogo.json");
        yield return Path.Combine(exe, "catalogo", "catalogo.json");
        yield return Path.GetFullPath(Path.Combine(exe, "..", "..", "catalogo", "catalogo.json"));
        yield return Path.GetFullPath(Path.Combine(cwd, "..", "..", "catalogo", "catalogo.json"));
        yield return Path.Combine(cwd, "catalogo", "catalogo.json");
        yield return Path.GetFullPath(Path.Combine(exe, "..", "catalogo", "catalogo.json"));
        // Layout del repo en desarrollo: servidor/<proyecto>/bin/<cfg>/net8.0 y cwd servidor/
        yield return Path.GetFullPath(Path.Combine(cwd, "..", "catalogo", "catalogo.json"));
        yield return Path.GetFullPath(Path.Combine(exe, "..", "..", "..", "..", "..", "catalogo", "catalogo.json"));
    }

    /// <summary>Todos los mandos: catálogo (o esencial embebido) + personalizados válidos.</summary>
    public JsonArray ListarTodos()
    {
        var todos = new JsonArray();
        foreach (var m in CargarCatalogo()) todos.Add(m.DeepClone());
        foreach (var m in ListarPersonalizados()) todos.Add(m.DeepClone());
        return todos;
    }

    public List<JsonObject> CargarCatalogo()
    {
        foreach (var ruta in RutasCandidatasCatalogo())
        {
            try
            {
                if (!File.Exists(ruta)) continue;
                var mandos = ExtraerMandos(JsonNode.Parse(File.ReadAllText(ruta)));
                var validos = mandos.Where(m => ValidarMando(m).Count == 0).ToList();
                if (validos.Count > 0)
                {
                    _registro.Escribir($"Catálogo cargado de {ruta} ({validos.Count} mandos).");
                    return validos;
                }
                _registro.Escribir($"Catálogo en {ruta} sin mandos válidos; se usa el esencial embebido.");
            }
            catch (Exception ex)
            {
                _registro.Escribir($"No se pudo leer el catálogo {ruta}: {ex.Message}");
            }
        }
        return EsencialEmbebido();
    }

    public List<JsonObject> ListarPersonalizados()
    {
        var lista = new List<JsonObject>();
        try
        {
            if (!Directory.Exists(CarpetaRemotos)) return lista;
            foreach (var carpeta in Directory.GetDirectories(CarpetaRemotos).OrderBy(c => c))
            {
                var ruta = Path.Combine(carpeta, "remote.json");
                if (!File.Exists(ruta)) continue;
                try
                {
                    var nodo = JsonNode.Parse(File.ReadAllText(ruta)) as JsonObject;
                    if (nodo == null) { _registro.Escribir($"Mando personalizado inválido (no es objeto): {ruta}"); continue; }
                    var errores = ValidarMando(nodo);
                    if (errores.Count > 0)
                    {
                        _registro.Escribir($"Mando personalizado inválido {ruta}: {string.Join("; ", errores)}");
                        continue;
                    }
                    nodo["custom"] = true;
                    lista.Add(nodo);
                }
                catch (Exception ex)
                {
                    _registro.Escribir($"Mando personalizado ilegible {ruta}: {ex.Message}");
                }
            }
        }
        catch (Exception ex)
        {
            _registro.Escribir($"Error escaneando mandos personalizados: {ex.Message}");
        }
        return lista;
    }

    /// <summary>Acepta un array de mandos o un objeto {"remotes":[...]}.</summary>
    public static List<JsonObject> ExtraerMandos(JsonNode? nodo)
    {
        var lista = new List<JsonObject>();
        JsonArray? arr = nodo as JsonArray ?? (nodo as JsonObject)?["remotes"] as JsonArray;
        if (arr == null) return lista;
        foreach (var item in arr)
            if (item is JsonObject obj) lista.Add(obj);
        return lista;
    }

    private static readonly HashSet<string> TiposAccion = new()
        { "key", "combo", "text", "media", "launch", "server", "url" };

    /// <summary>Validación declarativa: sin scripts, nada ejecutable arbitrario en un mando.</summary>
    public static List<string> ValidarMando(JsonObject? mando)
    {
        var errores = new List<string>();
        if (mando == null) { errores.Add("el mando no es un objeto JSON"); return errores; }
        if (string.IsNullOrWhiteSpace(mando["id"]?.GetValue<string>())) errores.Add("falta id");
        if (string.IsNullOrWhiteSpace(mando["name"]?.GetValue<string>())) errores.Add("falta name");
        if (mando["layout"] is not JsonArray layout) { errores.Add("falta layout (array de filas)"); return errores; }
        foreach (var filaNodo in layout)
        {
            if (filaNodo is not JsonObject fila || fila["row"] is not JsonArray controles)
            {
                errores.Add("cada fila debe ser {\"row\":[...]}");
                continue;
            }
            foreach (var controlNodo in controles)
            {
                if (controlNodo is not JsonObject control) { errores.Add("control no es objeto"); continue; }
                ValidarAccion(control["action"] as JsonObject, errores, requerida: false);
                if (control["slider"] is JsonObject slider)
                    ValidarAccion(slider["action"] as JsonObject, errores, requerida: true);
            }
        }
        return errores;
    }

    private static void ValidarAccion(JsonObject? accion, List<string> errores, bool requerida)
    {
        if (accion == null)
        {
            if (requerida) errores.Add("slider sin action");
            return;
        }
        var tipo = accion["type"]?.GetValue<string>() ?? "";
        if (!TiposAccion.Contains(tipo))
        {
            errores.Add($"tipo de acción no permitido: '{tipo}'");
            return;
        }
        switch (tipo)
        {
            case "key":
            case "media":
                if (!Combo.EsTeclaValida(accion["key"]?.GetValue<string>() ?? ""))
                    errores.Add($"tecla no válida en acción {tipo}");
                break;
            case "combo":
                var keys = accion["keys"];
                var ok = keys is JsonArray arr
                    ? Combo.Parsear(arr.Select(k => k?.GetValue<string>() ?? "")) != null
                    : Combo.Parsear(keys?.GetValue<string>()) != null;
                if (!ok) errores.Add("combo no válido");
                break;
            case "text":
                if (accion["text"] == null) errores.Add("acción text sin text");
                break;
            case "launch":
            case "url":
                if (string.IsNullOrWhiteSpace(accion["target"]?.GetValue<string>()))
                    errores.Add($"acción {tipo} sin target");
                break;
            case "server":
                if (string.IsNullOrWhiteSpace(accion["action"]?.GetValue<string>()))
                    errores.Add("acción server sin action");
                break;
        }
    }

    /// <summary>Catálogo esencial mínimo embebido como datos (respaldo si no hay catalogo.json).</summary>
    public static List<JsonObject> EsencialEmbebido()
    {
        const string json = """
        [
          {"id":"entrada-basica","name":"Entrada básica","category":"Esenciales","icon":"cursor",
           "description":"Trackpad y teclado para moverte por tu PC.",
           "layout":[
             {"row":[{"label":"Clic izquierdo","icon":"cursor","span":2,"action":{"type":"server","action":"mouse.click","params":{"button":"left","count":1}}},
                     {"label":"Clic derecho","icon":"cursor","action":{"type":"server","action":"mouse.click","params":{"button":"right","count":1}}}]},
             {"row":[{"label":"Intro","icon":"enter","action":{"type":"key","key":"enter"}},
                     {"label":"Escape","icon":"close","action":{"type":"key","key":"esc"}},
                     {"label":"Borrar","icon":"backspace","action":{"type":"key","key":"backspace"}}]}
           ]},
          {"id":"multimedia","name":"Multimedia","category":"Esenciales","icon":"play",
           "description":"Reproduce, pausa y salta de pista en tu PC.",
           "layout":[
             {"row":[{"label":"Anterior","icon":"prev","action":{"type":"media","key":"prev"}},
                     {"label":"Reproducir/Pausa","icon":"play","span":2,"action":{"type":"media","key":"playpause"}},
                     {"label":"Siguiente","icon":"next","action":{"type":"media","key":"next"}}]},
             {"row":[{"label":"Silencio","icon":"mute","action":{"type":"media","key":"mute"}},
                     {"label":"Volumen -","icon":"volume-down","action":{"type":"media","key":"voldown"}},
                     {"label":"Volumen +","icon":"volume-up","action":{"type":"media","key":"volup"}}]}
           ]},
          {"id":"volumen","name":"Volumen","category":"Esenciales","icon":"volume-up",
           "description":"Sube, baja o silencia el volumen.",
           "layout":[
             {"row":[{"label":"Volumen","slider":{"min":0,"max":100,"action":{"type":"media","key":"volup"}}}]},
             {"row":[{"label":"Silencio","icon":"mute","span":2,"action":{"type":"media","key":"mute"}}]}
           ]},
          {"id":"energia","name":"Energía","category":"Esenciales","icon":"power",
           "description":"Bloquea, duerme o apaga tu PC desde el teléfono.",
           "layout":[
             {"row":[{"label":"Bloquear","icon":"lock","action":{"type":"server","action":"power.lock"}},
                     {"label":"Dormir","icon":"moon","action":{"type":"server","action":"power.sleep"}}]},
             {"row":[{"label":"Apagar monitor","icon":"monitor","action":{"type":"server","action":"power.monitorOff"}},
                     {"label":"Apagar","icon":"power","action":{"type":"server","action":"power.shutdown","params":{"confirm":true}}}]}
           ]},
          {"id":"pantalla","name":"Pantalla","category":"Esenciales","icon":"monitor",
           "description":"Mira la pantalla de tu PC en vivo y toca donde quieras.",
           "layout":[
             {"row":[{"label":"Ver pantalla","icon":"monitor","span":2,"action":{"type":"server","action":"screen.start","params":{"monitor":0,"quality":70,"scale":0.75,"fps":8}}},
                     {"label":"Detener","icon":"stop","action":{"type":"server","action":"screen.stop"}}]}
           ]},
          {"id":"archivos","name":"Archivos","category":"Esenciales","icon":"folder",
           "description":"Explora las carpetas que tú permitas en ajustes.",
           "layout":[
             {"row":[{"label":"Carpetas permitidas","icon":"folder","span":2,"action":{"type":"server","action":"files.roots"}}]}
           ]},
          {"id":"presentacion","name":"Presentación","category":"Productividad","icon":"present",
           "description":"Pasa diapositivas sin levantarte.",
           "layout":[
             {"row":[{"label":"Anterior","icon":"prev","action":{"type":"key","key":"pageup"}},
                     {"label":"Siguiente","icon":"next","span":2,"action":{"type":"key","key":"pagedown"}}]},
             {"row":[{"label":"Pantalla completa","icon":"expand","action":{"type":"key","key":"f5"}},
                     {"label":"Salir","icon":"close","action":{"type":"key","key":"esc"}}]}
           ]},
          {"id":"vlc","name":"Mando para VLC","category":"Vídeo","icon":"play",
           "description":"Atajos propios para controlar VLC.",
           "layout":[
             {"row":[{"label":"Reproducir/Pausa","icon":"play","span":2,"action":{"type":"key","key":"space"}},
                     {"label":"Pantalla completa","icon":"expand","action":{"type":"key","key":"f"}}]},
             {"row":[{"label":"Retroceder","icon":"prev","action":{"type":"combo","keys":["ctrl","left"]}},
                     {"label":"Avanzar","icon":"next","action":{"type":"combo","keys":["ctrl","right"]}},
                     {"label":"Silencio","icon":"mute","action":{"type":"key","key":"m"}}]}
           ]}
        ]
        """;
        return ExtraerMandos(JsonNode.Parse(json));
    }
}
