namespace NexaRemote.Core;

/// <summary>
/// Guard de rutas de archivos: nada fuera de las raíces permitidas, y con el
/// servicio apagado no se sirve nada. Normaliza .., barras y prefijos tramposos
/// (C:\Datos2 no está dentro de C:\Datos).
/// </summary>
public sealed class GuardRutas
{
    private readonly Func<Ajustes> _ajustes;
    public GuardRutas(Func<Ajustes> ajustes) => _ajustes = ajustes;

    public bool Activado => _ajustes().ArchivosActivados;

    public IReadOnlyList<string> Raices()
    {
        if (!Activado) return Array.Empty<string>();
        return _ajustes().RaicesArchivos
            .Where(r => !string.IsNullOrWhiteSpace(r))
            .Select(Normalizar)
            .Distinct(StringComparer.OrdinalIgnoreCase)
            .ToList();
    }

    public static string Normalizar(string ruta)
    {
        var completa = Path.GetFullPath(ruta.Trim());
        var raiz = Path.GetPathRoot(completa) ?? "";
        if (completa.Length > raiz.Length)
            completa = completa.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);
        return completa;
    }

    /// <summary>Devuelve la ruta normalizada si está dentro de una raíz permitida; si no, null.</summary>
    public string? ResolverPermitida(string? ruta)
    {
        if (!Activado || string.IsNullOrWhiteSpace(ruta)) return null;
        string completa;
        try { completa = Normalizar(ruta); }
        catch { return null; }

        foreach (var raiz in Raices())
        {
            if (string.Equals(completa, raiz, StringComparison.OrdinalIgnoreCase))
                return completa;
            var prefijo = raiz.EndsWith(Path.DirectorySeparatorChar) ? raiz : raiz + Path.DirectorySeparatorChar;
            if (completa.StartsWith(prefijo, StringComparison.OrdinalIgnoreCase))
                return completa;
        }
        return null;
    }

    public bool EsRaiz(string rutaNormalizada) =>
        Raices().Any(r => string.Equals(r, rutaNormalizada, StringComparison.OrdinalIgnoreCase));

    /// <summary>Nombre simple sin separadores ni .. para subir/renombrar.</summary>
    public static string? NombreSimpleValido(string? nombre)
    {
        if (string.IsNullOrWhiteSpace(nombre)) return null;
        var n = nombre.Trim();
        if (n is "." or "..") return null;
        if (n.IndexOfAny(new[] { '/', '\\', '\0' }) >= 0) return null;
        if (n.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0) return null;
        return n;
    }
}
