using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;

namespace NexaRemote.Core;

/// <summary>
/// HTTP mínimo propio (sin HttpListener: sin ACL de URL en Windows y funciona
/// igual en Linux para la prueba) + WebSocket RFC 6455 de texto.
/// </summary>
public sealed record PeticionHttp(
    string Metodo, string Ruta, IReadOnlyDictionary<string, string> Cabeceras, byte[] Cuerpo, string Origen)
{
    public string? Cabecera(string nombre) =>
        Cabeceras.TryGetValue(nombre.ToLowerInvariant(), out var v) ? v : null;
    public string CuerpoTexto => Encoding.UTF8.GetString(Cuerpo);
}

public sealed record RespuestaHttp(int Estado, string TipoContenido, byte[] Cuerpo)
{
    public static RespuestaHttp Texto(string texto, int estado = 200, string tipo = "text/html; charset=utf-8") =>
        new(estado, tipo, Encoding.UTF8.GetBytes(texto));
    public static RespuestaHttp Json(string json, int estado = 200) =>
        new(estado, "application/json; charset=utf-8", Encoding.UTF8.GetBytes(json));
}

public sealed class ServidorHttp
{
    private readonly TcpListener _listener;
    private readonly Func<PeticionHttp, Task<RespuestaHttp>> _http;
    private readonly Func<PeticionHttp, ConexionWebSocket, Task<bool>>? _webSocket;
    private readonly Registro _registro;

    public ServidorHttp(IPAddress direccion, int puerto,
        Func<PeticionHttp, Task<RespuestaHttp>> http,
        Func<PeticionHttp, ConexionWebSocket, Task<bool>>? webSocket,
        Registro registro)
    {
        _listener = new TcpListener(direccion, puerto);
        _http = http;
        _webSocket = webSocket;
        _registro = registro;
    }

    public void Iniciar(CancellationToken ct)
    {
        _listener.Start();
        _ = Task.Run(async () =>
        {
            while (!ct.IsCancellationRequested)
            {
                TcpClient cliente;
                try { cliente = await _listener.AcceptTcpClientAsync(ct); }
                catch { break; }
                _ = Task.Run(() => AtenderAsync(cliente, ct), ct);
            }
        }, ct);
    }

    public void Detener() { try { _listener.Stop(); } catch { } }

    private async Task AtenderAsync(TcpClient cliente, CancellationToken ct)
    {
        using (cliente)
        {
            try
            {
                cliente.NoDelay = true;
                var stream = cliente.GetStream();
                var origen = (cliente.Client.RemoteEndPoint as IPEndPoint)?.Address.ToString() ?? "?";
                var peticion = await LeerPeticionAsync(stream, origen, ct);
                if (peticion == null) return;

                var esUpgrade = string.Equals(peticion.Cabecera("upgrade"), "websocket",
                    StringComparison.OrdinalIgnoreCase);
                if (esUpgrade && _webSocket != null)
                {
                    var clave = peticion.Cabecera("sec-websocket-key");
                    if (string.IsNullOrEmpty(clave)) return;
                    var acepta = Convert.ToBase64String(SHA1.HashData(
                        Encoding.ASCII.GetBytes(clave + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11")));
                    var respuesta = "HTTP/1.1 101 Switching Protocols\r\n" +
                        "Upgrade: websocket\r\nConnection: Upgrade\r\n" +
                        $"Sec-WebSocket-Accept: {acepta}\r\n\r\n";
                    await stream.WriteAsync(Encoding.ASCII.GetBytes(respuesta), ct);
                    await _webSocket(peticion, new ConexionWebSocket(stream));
                    return;
                }

                var resp = await _http(peticion);
                var cabecera = $"HTTP/1.1 {resp.Estado} {Razon(resp.Estado)}\r\n" +
                    $"Content-Type: {resp.TipoContenido}\r\n" +
                    $"Content-Length: {resp.Cuerpo.Length}\r\n" +
                    "Cache-Control: no-store\r\nConnection: close\r\n\r\n";
                await stream.WriteAsync(Encoding.ASCII.GetBytes(cabecera), ct);
                await stream.WriteAsync(resp.Cuerpo, ct);
                await stream.FlushAsync(ct);
            }
            catch (Exception ex) when (ex is IOException or SocketException or OperationCanceledException)
            {
                // cliente que se va: normal
            }
            catch (Exception ex)
            {
                _registro.Escribir($"Error HTTP: {ex.Message}");
            }
        }
    }

    private static string Razon(int estado) => estado switch
    {
        200 => "OK", 400 => "Bad Request", 404 => "Not Found",
        405 => "Method Not Allowed", 500 => "Internal Server Error", _ => "OK"
    };

    private static async Task<PeticionHttp?> LeerPeticionAsync(NetworkStream stream, string origen, CancellationToken ct)
    {
        var buffer = new List<byte>(8192);
        var trozo = new byte[8192];
        int finCabeceras = -1;
        while (finCabeceras < 0)
        {
            var n = await stream.ReadAsync(trozo, ct);
            if (n == 0) return null;
            for (var i = 0; i < n; i++) buffer.Add(trozo[i]);
            if (buffer.Count > 64 * 1024) return null;
            finCabeceras = BuscarDobleCrlf(buffer);
        }
        var textoCabeceras = Encoding.ASCII.GetString(buffer.Take(finCabeceras).ToArray());
        var lineas = textoCabeceras.Split("\r\n");
        var partes = lineas[0].Split(' ');
        if (partes.Length < 2) return null;
        var cabeceras = new Dictionary<string, string>();
        foreach (var linea in lineas.Skip(1))
        {
            var idx = linea.IndexOf(':');
            if (idx > 0) cabeceras[linea[..idx].Trim().ToLowerInvariant()] = linea[(idx + 1)..].Trim();
        }
        var cuerpo = buffer.Skip(finCabeceras + 4).ToList();
        var longitud = cabeceras.TryGetValue("content-length", out var cl) && int.TryParse(cl, out var l) ? l : 0;
        if (longitud > 2 * 1024 * 1024) return null;
        while (cuerpo.Count < longitud)
        {
            var n = await stream.ReadAsync(trozo, ct);
            if (n == 0) break;
            for (var i = 0; i < n; i++) cuerpo.Add(trozo[i]);
        }
        var ruta = partes[1];
        var q = ruta.IndexOf('?');
        if (q >= 0) ruta = ruta[..q];
        return new PeticionHttp(partes[0].ToUpperInvariant(), Uri.UnescapeDataString(ruta),
            cabeceras, cuerpo.Take(longitud).ToArray(), origen);
    }

    private static int BuscarDobleCrlf(List<byte> b)
    {
        for (var i = 0; i + 3 < b.Count; i++)
            if (b[i] == '\r' && b[i + 1] == '\n' && b[i + 2] == '\r' && b[i + 3] == '\n') return i;
        return -1;
    }
}

/// <summary>WebSocket de texto: una trama de texto = un mensaje del protocolo.</summary>
public sealed class ConexionWebSocket
{
    private const int MaxMensaje = 40 * 1024 * 1024;
    private readonly Stream _stream;
    private readonly SemaphoreSlim _cerrojoEnvio = new(1, 1);

    public ConexionWebSocket(Stream stream) => _stream = stream;

    public async Task EnviarTextoAsync(string texto, CancellationToken ct = default)
    {
        var datos = Encoding.UTF8.GetBytes(texto);
        await _cerrojoEnvio.WaitAsync(ct);
        try { await EscribirTramaAsync(0x1, datos, ct); }
        finally { _cerrojoEnvio.Release(); }
    }

    private async Task EscribirTramaAsync(byte opcode, byte[] datos, CancellationToken ct)
    {
        using var ms = new MemoryStream();
        ms.WriteByte((byte)(0x80 | opcode));
        if (datos.Length < 126) ms.WriteByte((byte)datos.Length);
        else if (datos.Length <= 65535)
        {
            ms.WriteByte(126);
            ms.WriteByte((byte)(datos.Length >> 8));
            ms.WriteByte((byte)datos.Length);
        }
        else
        {
            ms.WriteByte(127);
            for (var i = 7; i >= 0; i--) ms.WriteByte((byte)((long)datos.Length >> (8 * i)));
        }
        ms.Write(datos, 0, datos.Length);
        var bytes = ms.ToArray();
        await _stream.WriteAsync(bytes, ct);
        await _stream.FlushAsync(ct);
    }

    /// <summary>Siguiente mensaje de texto completo, o null si el cliente cerró.</summary>
    public async Task<string?> RecibirTextoAsync(CancellationToken ct = default)
    {
        var acumulado = new MemoryStream();
        while (true)
        {
            var cab = await LeerExactoAsync(2, ct);
            if (cab == null) return null;
            var fin = (cab[0] & 0x80) != 0;
            var opcode = cab[0] & 0x0F;
            var enmascarado = (cab[1] & 0x80) != 0;
            long longitud = cab[1] & 0x7F;
            if (longitud == 126)
            {
                var ext = await LeerExactoAsync(2, ct);
                if (ext == null) return null;
                longitud = (ext[0] << 8) | ext[1];
            }
            else if (longitud == 127)
            {
                var ext = await LeerExactoAsync(8, ct);
                if (ext == null) return null;
                longitud = 0;
                foreach (var b in ext) longitud = (longitud << 8) | b;
            }
            if (longitud > MaxMensaje) return null;
            byte[]? mascara = enmascarado ? await LeerExactoAsync(4, ct) : null;
            if (enmascarado && mascara == null) return null;
            var datos = longitud > 0 ? await LeerExactoAsync((int)longitud, ct) : Array.Empty<byte>();
            if (datos == null) return null;
            if (mascara != null)
                for (var i = 0; i < datos.Length; i++) datos[i] ^= mascara[i % 4];

            switch (opcode)
            {
                case 0x8: // close
                    try { await EscribirTramaAsync(0x8, Array.Empty<byte>(), ct); } catch { }
                    return null;
                case 0x9: // ping -> pong
                    await _cerrojoEnvio.WaitAsync(ct);
                    try { await EscribirTramaAsync(0xA, datos, ct); }
                    finally { _cerrojoEnvio.Release(); }
                    continue;
                case 0xA: // pong
                    continue;
                case 0x1:
                case 0x2:
                case 0x0: // continuación
                    acumulado.Write(datos, 0, datos.Length);
                    if (acumulado.Length > MaxMensaje) return null;
                    if (fin) return Encoding.UTF8.GetString(acumulado.ToArray());
                    break;
                default:
                    return null;
            }
        }
    }

    private async Task<byte[]?> LeerExactoAsync(int n, CancellationToken ct)
    {
        var datos = new byte[n];
        var leidos = 0;
        while (leidos < n)
        {
            var r = await _stream.ReadAsync(datos.AsMemory(leidos, n - leidos), ct);
            if (r == 0) return null;
            leidos += r;
        }
        return datos;
    }
}
