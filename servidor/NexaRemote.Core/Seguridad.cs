using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;

namespace NexaRemote.Core;

public static class Seguridad
{
    public static string Sha256Hex(string texto) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(texto))).ToLowerInvariant();

    public static string Sha256Hex(byte[] datos) =>
        Convert.ToHexString(SHA256.HashData(datos)).ToLowerInvariant();

    /// <summary>Token aleatorio de 32 bytes en base64url (protocolo v1).</summary>
    public static string NuevoToken()
    {
        var bytes = RandomNumberGenerator.GetBytes(32);
        return Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');
    }

    public static string HashToken(string token) => Sha256Hex(token);

    public static bool ComparacionConstante(string a, string b)
    {
        var ba = Encoding.UTF8.GetBytes(a ?? "");
        var bb = Encoding.UTF8.GetBytes(b ?? "");
        return ba.Length == bb.Length && CryptographicOperations.FixedTimeEquals(ba, bb);
    }

    public static (string sal, string hash) HashContrasena(string contrasena)
    {
        var sal = RandomNumberGenerator.GetBytes(16);
        var hash = Rfc2898DeriveBytes.Pbkdf2(contrasena, sal, 120_000, HashAlgorithmName.SHA256, 32);
        return (Convert.ToBase64String(sal), Convert.ToBase64String(hash));
    }

    public static bool VerificarContrasena(string contrasena, string? salB64, string? hashB64)
    {
        if (string.IsNullOrEmpty(salB64) || string.IsNullOrEmpty(hashB64)) return false;
        try
        {
            var sal = Convert.FromBase64String(salB64);
            var esperado = Convert.FromBase64String(hashB64);
            var calculado = Rfc2898DeriveBytes.Pbkdf2(contrasena, sal, 120_000, HashAlgorithmName.SHA256, esperado.Length);
            return CryptographicOperations.FixedTimeEquals(calculado, esperado);
        }
        catch { return false; }
    }
}

public enum ResultadoCodigo { Correcto, Incorrecto, Caducado, Limitado }

/// <summary>
/// Código de emparejamiento de 6 dígitos: caduca a los 5 minutos, se quema tras
/// un uso correcto y admite máximo 5 intentos fallidos por minuto y origen.
/// El reloj es inyectable para las pruebas.
/// </summary>
public sealed class Emparejamiento
{
    private readonly object _cerrojo = new();
    private readonly Func<DateTimeOffset> _reloj;
    private readonly Dictionary<string, List<DateTimeOffset>> _fallos = new();
    private string _codigo = "";
    private DateTimeOffset _caduca;

    public static readonly TimeSpan VidaCodigo = TimeSpan.FromMinutes(5);
    public const int MaxFallosPorMinuto = 5;

    public Emparejamiento(Func<DateTimeOffset>? reloj = null)
    {
        _reloj = reloj ?? (() => DateTimeOffset.UtcNow);
        NuevoCodigo();
    }

    public string Codigo { get { lock (_cerrojo) return _codigo; } }
    public DateTimeOffset Caduca { get { lock (_cerrojo) return _caduca; } }

    public string NuevoCodigo()
    {
        lock (_cerrojo)
        {
            _codigo = RandomNumberGenerator.GetInt32(0, 1_000_000).ToString("D6");
            _caduca = _reloj() + VidaCodigo;
            return _codigo;
        }
    }

    /// <summary>Si el código caducó, genera uno nuevo para mostrar en bandeja/manager.</summary>
    public string CodigoVigente()
    {
        lock (_cerrojo)
        {
            if (_reloj() >= _caduca) NuevoCodigo();
            return _codigo;
        }
    }

    public ResultadoCodigo Intentar(string? codigo, string origen)
    {
        lock (_cerrojo)
        {
            var ahora = _reloj();
            if (FallosRecientes(origen, ahora) >= MaxFallosPorMinuto)
                return ResultadoCodigo.Limitado;
            if (ahora >= _caduca)
            {
                RegistrarFallo(origen, ahora);
                NuevoCodigo();
                return ResultadoCodigo.Caducado;
            }
            if (codigo != null && Seguridad.ComparacionConstante(codigo.Trim(), _codigo))
            {
                NuevoCodigo(); // un solo uso: se quema y nace el siguiente
                return ResultadoCodigo.Correcto;
            }
            RegistrarFallo(origen, ahora);
            return ResultadoCodigo.Incorrecto;
        }
    }

    /// <summary>Cuenta un fallo ajeno al código (p. ej. contraseña) contra el mismo límite.</summary>
    public bool RegistrarFalloExterno(string origen)
    {
        lock (_cerrojo)
        {
            var ahora = _reloj();
            if (FallosRecientes(origen, ahora) >= MaxFallosPorMinuto) return true;
            RegistrarFallo(origen, ahora);
            return false;
        }
    }

    private int FallosRecientes(string origen, DateTimeOffset ahora)
    {
        if (!_fallos.TryGetValue(origen, out var lista)) return 0;
        lista.RemoveAll(t => ahora - t >= TimeSpan.FromMinutes(1));
        return lista.Count;
    }

    private void RegistrarFallo(string origen, DateTimeOffset ahora)
    {
        if (!_fallos.TryGetValue(origen, out var lista))
            _fallos[origen] = lista = new List<DateTimeOffset>();
        lista.Add(ahora);
    }
}

/// <summary>Certificado TLS autofirmado persistente + huella SHA-256 (TOFU en el cliente).</summary>
public static class Certificado
{
    public static X509Certificate2 ObtenerOCrear(string carpetaDatos, string nombreServidor)
    {
        Directory.CreateDirectory(carpetaDatos);
        var ruta = Path.Combine(carpetaDatos, "certificado.pfx");
        if (File.Exists(ruta))
        {
            try
            {
                var existente = new X509Certificate2(ruta, (string?)null,
                    X509KeyStorageFlags.Exportable | X509KeyStorageFlags.PersistKeySet);
                if (existente.NotAfter > DateTime.Now.AddDays(30) && existente.HasPrivateKey)
                    return existente;
            }
            catch { /* se regenera abajo */ }
        }
        var cert = Crear(nombreServidor);
        File.WriteAllBytes(ruta, cert.Export(X509ContentType.Pfx));
        return cert;
    }

    public static X509Certificate2 Crear(string nombreServidor)
    {
        using var rsa = RSA.Create(2048);
        var peticion = new CertificateRequest(
            $"CN=Piloto-PC ({nombreServidor})", rsa, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
        var san = new SubjectAlternativeNameBuilder();
        san.AddDnsName("localhost");
        san.AddDnsName(nombreServidor);
        san.AddIpAddress(IPAddress.Loopback);
        foreach (var ip in IpsLocales()) san.AddIpAddress(ip);
        peticion.CertificateExtensions.Add(san.Build());
        peticion.CertificateExtensions.Add(new X509BasicConstraintsExtension(false, false, 0, false));
        peticion.CertificateExtensions.Add(new X509KeyUsageExtension(
            X509KeyUsageFlags.DigitalSignature | X509KeyUsageFlags.KeyEncipherment, false));
        peticion.CertificateExtensions.Add(new X509EnhancedKeyUsageExtension(
            new OidCollection { new Oid("1.3.6.1.5.5.7.3.1") }, false)); // serverAuth
        var cert = peticion.CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddYears(5));
        // Reimportar desde PFX para que la clave privada sea usable por SslStream en Windows.
        return new X509Certificate2(cert.Export(X509ContentType.Pfx), (string?)null,
            X509KeyStorageFlags.Exportable | X509KeyStorageFlags.PersistKeySet);
    }

    public static string Huella(X509Certificate2 cert) => Seguridad.Sha256Hex(cert.RawData);

    public static IEnumerable<IPAddress> IpsLocales()
    {
        foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (nic.OperationalStatus != OperationalStatus.Up) continue;
            if (nic.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
            foreach (var ua in nic.GetIPProperties().UnicastAddresses)
                if (ua.Address.AddressFamily == AddressFamily.InterNetwork)
                    yield return ua.Address;
        }
    }

    /// <summary>MAC de la primera interfaz activa (para Wake on LAN). "" si no hay.</summary>
    public static string MacPrincipal()
    {
        foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (nic.OperationalStatus != OperationalStatus.Up) continue;
            if (nic.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
            var mac = nic.GetPhysicalAddress().GetAddressBytes();
            if (mac.Length == 6 && mac.Any(b => b != 0))
                return string.Join(":", mac.Select(b => b.ToString("X2")));
        }
        return "";
    }
}
