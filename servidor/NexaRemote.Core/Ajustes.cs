using System.Text.Json;
using System.Text.Json.Serialization;

namespace NexaRemote.Core;

/// <summary>Puertos del protocolo v1 (docs/protocolo.md). Configurables para pruebas.</summary>
public sealed record Puertos(int Manager = 19510, int Descubrimiento = 19511, int Control = 19512, int Web = 19513);

public sealed class Dispositivo
{
    public string Id { get; set; } = Guid.NewGuid().ToString("N");
    public string Nombre { get; set; } = "";
    /// <summary>Solo el hash SHA-256 (hex) del token. El token en claro nunca se guarda.</summary>
    public string TokenHash { get; set; } = "";
    public DateTimeOffset Creado { get; set; } = DateTimeOffset.UtcNow;
    public DateTimeOffset UltimoUso { get; set; } = DateTimeOffset.UtcNow;
}

public sealed class Ajustes
{
    /// <summary>Archivos apagado por defecto; aun activado, solo raíces permitidas.</summary>
    public bool ArchivosActivados { get; set; }
    public List<string> RaicesArchivos { get; set; } = new();
    /// <summary>Ejecutar comandos apagado por defecto; solo con permiso explícito aquí.</summary>
    public bool ComandoActivado { get; set; }
    public bool ArranqueConSesion { get; set; }
    /// <summary>Contraseña opcional de emparejamiento: solo sal + hash PBKDF2.</summary>
    public string? ContrasenaSal { get; set; }
    public string? ContrasenaHash { get; set; }
    public List<Dispositivo> Dispositivos { get; set; } = new();

    [JsonIgnore]
    public bool TieneContrasena => !string.IsNullOrEmpty(ContrasenaHash);
}

/// <summary>Persistencia JSON atómica en la carpeta de datos (%AppData%\NexaRemote en Windows).</summary>
public sealed class AlmacenAjustes
{
    private readonly object _cerrojo = new();
    private static readonly JsonSerializerOptions Opciones = new() { WriteIndented = true };

    public string CarpetaDatos { get; }
    public string RutaArchivo => Path.Combine(CarpetaDatos, "ajustes.json");
    public Ajustes Ajustes { get; private set; }

    public AlmacenAjustes(string? carpetaDatos = null)
    {
        CarpetaDatos = carpetaDatos ?? CarpetaDatosPorDefecto();
        Directory.CreateDirectory(CarpetaDatos);
        Ajustes = Cargar();
    }

    public static string CarpetaDatosPorDefecto()
    {
        var appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        if (string.IsNullOrEmpty(appData))
            appData = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), ".config");
        return Path.Combine(appData, "NexaRemote");
    }

    private Ajustes Cargar()
    {
        try
        {
            if (File.Exists(RutaArchivo))
            {
                var a = JsonSerializer.Deserialize<Ajustes>(File.ReadAllText(RutaArchivo), Opciones);
                if (a != null) return a;
            }
        }
        catch { /* archivo dañado: se arranca con ajustes seguros por defecto */ }
        return new Ajustes();
    }

    public void Guardar()
    {
        lock (_cerrojo)
        {
            var tmp = RutaArchivo + ".tmp";
            File.WriteAllText(tmp, JsonSerializer.Serialize(Ajustes, Opciones));
            File.Move(tmp, RutaArchivo, overwrite: true);
        }
    }

    public Dispositivo RegistrarDispositivo(string nombre, string tokenHash)
    {
        lock (_cerrojo)
        {
            var d = new Dispositivo { Nombre = nombre, TokenHash = tokenHash };
            Ajustes.Dispositivos.Add(d);
            Guardar();
            return d;
        }
    }

    public Dispositivo? BuscarPorTokenHash(string tokenHash)
    {
        lock (_cerrojo)
        {
            var d = Ajustes.Dispositivos.FirstOrDefault(x =>
                Seguridad.ComparacionConstante(x.TokenHash, tokenHash));
            if (d != null) { d.UltimoUso = DateTimeOffset.UtcNow; Guardar(); }
            return d;
        }
    }

    public bool Revocar(string id)
    {
        lock (_cerrojo)
        {
            var n = Ajustes.Dispositivos.RemoveAll(d => d.Id == id);
            if (n > 0) Guardar();
            return n > 0;
        }
    }
}

/// <summary>Registro en memoria (anillo) + archivo registro.log en la carpeta de datos.</summary>
public sealed class Registro
{
    private readonly object _cerrojo = new();
    private readonly List<string> _lineas = new();
    private readonly string? _rutaArchivo;

    public Registro(string? carpetaDatos = null)
    {
        if (carpetaDatos != null)
        {
            Directory.CreateDirectory(carpetaDatos);
            _rutaArchivo = Path.Combine(carpetaDatos, "registro.log");
        }
    }

    public void Escribir(string mensaje)
    {
        var linea = $"{DateTime.Now:yyyy-MM-dd HH:mm:ss}  {mensaje}";
        lock (_cerrojo)
        {
            _lineas.Add(linea);
            if (_lineas.Count > 500) _lineas.RemoveRange(0, _lineas.Count - 500);
            try { if (_rutaArchivo != null) File.AppendAllText(_rutaArchivo, linea + Environment.NewLine); }
            catch { /* el registro nunca tumba el servidor */ }
        }
    }

    public IReadOnlyList<string> Ultimas(int n = 200)
    {
        lock (_cerrojo) return _lineas.TakeLast(n).ToList();
    }
}
