using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Authentication;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace NexaRemote.Core;

public sealed class OpcionesMotor
{
    public Puertos Puertos { get; init; } = new();
    public string? CarpetaDatos { get; init; }
    public string NombreServidor { get; init; } = Environment.MachineName;
    /// <summary>Carpeta del cliente web; si es null se busca ../web y variantes.</summary>
    public string? CarpetaWeb { get; init; }
    /// <summary>La app Windows lo usa para escribir/borrar la clave Run del registro.</summary>
    public Action<bool>? AlCambiarArranqueConSesion { get; init; }
}

/// <summary>
/// Motor del servidor Piloto-PC (protocolo v1):
/// manager HTTP solo 127.0.0.1, descubrimiento UDP, control TCP+TLS JSON por
/// línea y cliente web HTTP+WebSocket. Multiplataforma: la plataforma real
/// (Win32) o la simulada se inyecta.
/// </summary>
public sealed class MotorServidor : IDisposable
{
    private readonly IPlatformActions _plataforma;
    private readonly OpcionesMotor _opciones;
    private readonly Despachador _despachador;
    private readonly Dictionary<string, DateTimeOffset> _tokensWeb = new(); // hash -> caduca
    private readonly object _cerrojoWeb = new();
    private CancellationTokenSource? _cts;
    private TcpListener? _control;
    private UdpClient? _udp;
    private ServidorHttp? _manager;
    private ServidorHttp? _web;
    private X509Certificate2? _certificado;

    public AlmacenAjustes Almacen { get; }
    public Registro Registro { get; }
    public Catalogo Catalogo { get; }
    public Emparejamiento Emparejamiento { get; } = new();
    public Puertos Puertos => _opciones.Puertos;
    public string Nombre => _opciones.NombreServidor;
    public string Huella => _certificado == null ? "" : Certificado.Huella(_certificado);
    public string Mac => Certificado.MacPrincipal();

    public MotorServidor(IPlatformActions plataforma, OpcionesMotor? opciones = null)
    {
        _plataforma = plataforma;
        _opciones = opciones ?? new OpcionesMotor();
        Almacen = new AlmacenAjustes(_opciones.CarpetaDatos);
        Registro = new Registro(Almacen.CarpetaDatos);
        Catalogo = new Catalogo(Almacen.CarpetaDatos, Registro);
        _despachador = new Despachador(plataforma, Almacen, Catalogo, Registro, Nombre);
    }

    public void Iniciar()
    {
        _cts = new CancellationTokenSource();
        var ct = _cts.Token;
        _certificado = Certificado.ObtenerOCrear(Almacen.CarpetaDatos, Nombre);
        Directory.CreateDirectory(Catalogo.CarpetaRemotos);

        _manager = new ServidorHttp(IPAddress.Loopback, Puertos.Manager,
            AtenderManagerAsync, null, Registro);
        _manager.Iniciar(ct);

        _web = new ServidorHttp(IPAddress.Any, Puertos.Web,
            AtenderWebAsync, AtenderWebSocketAsync, Registro);
        _web.Iniciar(ct);

        _control = new TcpListener(IPAddress.Any, Puertos.Control);
        _control.Start();
        _ = Task.Run(() => BucleControlAsync(ct), ct);

        _udp = new UdpClient(new IPEndPoint(IPAddress.Any, Puertos.Descubrimiento));
        _ = Task.Run(() => BucleDescubrimientoAsync(ct), ct);

        Registro.Escribir($"Piloto-PC {Despachador.Version} en {Nombre}: manager 127.0.0.1:{Puertos.Manager}, " +
            $"descubrimiento UDP {Puertos.Descubrimiento}, control TLS {Puertos.Control}, web {Puertos.Web}.");
        Registro.Escribir($"Huella del certificado: {Huella}");
    }

    public void Detener()
    {
        try { _cts?.Cancel(); } catch { }
        try { _control?.Stop(); } catch { }
        try { _udp?.Dispose(); } catch { }
        _manager?.Detener();
        _web?.Detener();
    }

    public void Dispose() => Detener();

    // ---------------- Descubrimiento UDP ----------------
    private async Task BucleDescubrimientoAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _udp != null)
        {
            UdpReceiveResult recibido;
            try { recibido = await _udp.ReceiveAsync(ct); }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                if (ct.IsCancellationRequested) break;
                Registro.Escribir($"Descubrimiento UDP: {ex.GetType().Name}: {ex.Message}");
                continue;
            }
            var texto = Encoding.UTF8.GetString(recibido.Buffer).Trim();
            if (texto != "NEXA_REMOTE_DISCOVER v1") continue;
            Registro.Escribir($"Descubrimiento desde {recibido.RemoteEndPoint}.");
            var respuesta = new JsonObject
            {
                ["service"] = "piloto-pc",
                ["name"] = Nombre,
                ["version"] = Despachador.Version,
                ["port"] = Puertos.Control,
                ["webPort"] = Puertos.Web,
                ["mac"] = Mac,
                ["fingerprint"] = Huella
            }.ToJsonString();
            var bytes = Encoding.UTF8.GetBytes(respuesta);
            try { await _udp.SendAsync(bytes, recibido.RemoteEndPoint, ct); }
            catch (SocketException)
            {
                // Algunos entornos bloquean sendto(). La respuesta debe salir
                // del mismo puerto 19511 (el cliente puede estar conectado):
                // se conecta el socket oyente, se envía y se recrea el oyente.
                try
                {
                    _udp.Client.Connect(recibido.RemoteEndPoint);
                    await _udp.SendAsync(bytes, ct);
                }
                catch (Exception ex)
                {
                    Registro.Escribir($"Descubrimiento UDP (respuesta): {ex.GetType().Name}: {ex.Message}");
                }
                finally
                {
                    try { _udp.Dispose(); } catch { }
                    _udp = new UdpClient(new IPEndPoint(IPAddress.Any, Puertos.Descubrimiento));
                }
            }
            catch (Exception ex)
            {
                Registro.Escribir($"Descubrimiento UDP (envío): {ex.GetType().Name}: {ex.Message}");
            }
        }
    }

    // ---------------- Control TCP+TLS ----------------
    private async Task BucleControlAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _control != null)
        {
            TcpClient cliente;
            try { cliente = await _control.AcceptTcpClientAsync(ct); }
            catch { break; }
            _ = Task.Run(() => AtenderControlAsync(cliente, ct), ct);
        }
    }

    private async Task AtenderControlAsync(TcpClient cliente, CancellationToken ct)
    {
        var origen = (cliente.Client.RemoteEndPoint as IPEndPoint)?.Address.ToString() ?? "?";
        using (cliente)
        {
            try
            {
                cliente.NoDelay = true;
                using var ssl = new SslStream(cliente.GetStream(), leaveInnerStreamOpen: false);
                await ssl.AuthenticateAsServerAsync(new SslServerAuthenticationOptions
                {
                    ServerCertificate = _certificado,
                    EnabledSslProtocols = SslProtocols.Tls12 | SslProtocols.Tls13,
                    ClientCertificateRequired = false
                }, ct);

                var cerrojoEnvio = new SemaphoreSlim(1, 1);
                async Task Enviar(string linea)
                {
                    var bytes = Encoding.UTF8.GetBytes(linea + "\n");
                    await cerrojoEnvio.WaitAsync(ct);
                    try { await ssl.WriteAsync(bytes, ct); await ssl.FlushAsync(ct); }
                    finally { cerrojoEnvio.Release(); }
                }

                var sesion = new Sesion(this, Enviar, origen, esWeb: false);
                Registro.Escribir($"Conexión de control desde {origen}.");
                using var lector = new StreamReader(ssl, Encoding.UTF8, detectEncodingFromByteOrderMarks: false,
                    bufferSize: 8192, leaveOpen: true);
                string? linea;
                while ((linea = await lector.ReadLineAsync(ct)) != null)
                {
                    if (linea.Length > 40 * 1024 * 1024) break;
                    if (string.IsNullOrWhiteSpace(linea)) continue;
                    var respuesta = await sesion.ProcesarAsync(linea);
                    if (respuesta != null) await Enviar(respuesta);
                }
                sesion.DetenerPantalla();
            }
            catch (Exception ex) when (ex is IOException or SocketException or AuthenticationException or OperationCanceledException)
            {
                Registro.Escribir($"Conexión de control cerrada ({origen}): {ex.GetType().Name}");
            }
            catch (Exception ex)
            {
                Registro.Escribir($"Error en conexión de control ({origen}): {ex.Message}");
            }
        }
    }

    // ---------------- Cliente web + WebSocket ----------------
    private async Task<bool> AtenderWebSocketAsync(PeticionHttp peticion, ConexionWebSocket ws)
    {
        if (peticion.Ruta != "/ws") return false;
        var ct = _cts?.Token ?? CancellationToken.None;
        var sesion = new Sesion(this, linea => ws.EnviarTextoAsync(linea, ct), peticion.Origen, esWeb: true);
        Registro.Escribir($"Conexión web desde {peticion.Origen}.");
        string? mensaje;
        while ((mensaje = await ws.RecibirTextoAsync(ct)) != null)
        {
            if (string.IsNullOrWhiteSpace(mensaje)) continue;
            var respuesta = await sesion.ProcesarAsync(mensaje);
            if (respuesta != null) await ws.EnviarTextoAsync(respuesta, ct);
        }
        sesion.DetenerPantalla();
        return true;
    }

    private string? CarpetaWebExistente()
    {
        var exe = AppContext.BaseDirectory;
        var cwd = Directory.GetCurrentDirectory();
        var candidatas = new List<string>();
        if (_opciones.CarpetaWeb != null) candidatas.Add(_opciones.CarpetaWeb);
        candidatas.Add(Path.GetFullPath(Path.Combine(exe, "..", "web")));
        candidatas.Add(Path.Combine(exe, "web"));
        candidatas.Add(Path.GetFullPath(Path.Combine(exe, "..", "..", "web")));
        candidatas.Add(Path.GetFullPath(Path.Combine(cwd, "..", "web")));
        candidatas.Add(Path.Combine(cwd, "web"));
        candidatas.Add(Path.GetFullPath(Path.Combine(cwd, "..", "..", "web")));
        return candidatas.FirstOrDefault(d => File.Exists(Path.Combine(d, "index.html")));
    }

    private Task<RespuestaHttp> AtenderWebAsync(PeticionHttp peticion)
    {
        if (peticion.Metodo != "GET")
            return Task.FromResult(RespuestaHttp.Texto("Método no permitido", 405, "text/plain; charset=utf-8"));
        var carpeta = CarpetaWebExistente();
        if (carpeta == null)
            return Task.FromResult(RespuestaHttp.Texto(ManagerHtml.PaginaWebMinima));
        var relativa = peticion.Ruta.TrimStart('/');
        if (string.IsNullOrEmpty(relativa)) relativa = "index.html";
        var ruta = Path.GetFullPath(Path.Combine(carpeta, relativa));
        var raiz = Path.GetFullPath(carpeta);
        if (!ruta.StartsWith(raiz + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase) &&
            !string.Equals(ruta, Path.Combine(raiz, "index.html"), StringComparison.OrdinalIgnoreCase))
            return Task.FromResult(RespuestaHttp.Texto("No encontrado", 404, "text/plain; charset=utf-8"));
        if (!File.Exists(ruta))
        {
            // Ruta de la app web sin extensión: se sirve index.html.
            if (!Path.HasExtension(relativa)) ruta = Path.Combine(raiz, "index.html");
            else return Task.FromResult(RespuestaHttp.Texto("No encontrado", 404, "text/plain; charset=utf-8"));
        }
        return Task.FromResult(new RespuestaHttp(200, TipoMime(ruta), File.ReadAllBytes(ruta)));
    }

    private static string TipoMime(string ruta) => Path.GetExtension(ruta).ToLowerInvariant() switch
    {
        ".html" => "text/html; charset=utf-8",
        ".css" => "text/css; charset=utf-8",
        ".js" => "text/javascript; charset=utf-8",
        ".json" => "application/json; charset=utf-8",
        ".png" => "image/png",
        ".jpg" or ".jpeg" => "image/jpeg",
        ".svg" => "image/svg+xml",
        ".ico" => "image/x-icon",
        ".woff2" => "font/woff2",
        ".webmanifest" => "application/manifest+json",
        _ => "application/octet-stream"
    };

    // ---------------- Manager (solo 127.0.0.1) ----------------
    private Task<RespuestaHttp> AtenderManagerAsync(PeticionHttp peticion)
    {
        try
        {
            switch ((peticion.Metodo, peticion.Ruta))
            {
                case ("GET", "/"):
                case ("GET", "/index.html"):
                    return Task.FromResult(RespuestaHttp.Texto(ManagerHtml.Pagina));
                case ("GET", "/api/estado"):
                    return Task.FromResult(RespuestaHttp.Json(EstadoJson()));
                case ("POST", "/api/codigo"):
                    Emparejamiento.NuevoCodigo();
                    Registro.Escribir("Código de emparejamiento nuevo generado desde el manager.");
                    return Task.FromResult(RespuestaHttp.Json(EstadoJson()));
                case ("POST", "/api/revocar"):
                {
                    using var doc = JsonDocument.Parse(peticion.CuerpoTexto);
                    var id = doc.RootElement.TryGetProperty("id", out var v) ? v.GetString() : null;
                    if (id != null && Almacen.Revocar(id))
                        Registro.Escribir("Dispositivo revocado desde el manager.");
                    return Task.FromResult(RespuestaHttp.Json(EstadoJson()));
                }
                case ("POST", "/api/ajustes"):
                {
                    using var doc = JsonDocument.Parse(peticion.CuerpoTexto);
                    var r = doc.RootElement;
                    var a = Almacen.Ajustes;
                    if (r.TryGetProperty("filesEnabled", out var fe)) a.ArchivosActivados = fe.GetBoolean();
                    if (r.TryGetProperty("roots", out var roots) && roots.ValueKind == JsonValueKind.Array)
                        a.RaicesArchivos = roots.EnumerateArray()
                            .Select(x => x.GetString() ?? "").Where(s => s.Length > 0).ToList();
                    if (r.TryGetProperty("commandEnabled", out var ce)) a.ComandoActivado = ce.GetBoolean();
                    if (r.TryGetProperty("startWithSession", out var sw))
                    {
                        a.ArranqueConSesion = sw.GetBoolean();
                        try { _opciones.AlCambiarArranqueConSesion?.Invoke(a.ArranqueConSesion); }
                        catch (Exception ex) { Registro.Escribir($"Arranque con sesión: {ex.Message}"); }
                    }
                    if (r.TryGetProperty("clearPassword", out var cp) && cp.GetBoolean())
                    {
                        a.ContrasenaSal = null; a.ContrasenaHash = null;
                    }
                    else if (r.TryGetProperty("password", out var pw) &&
                             pw.ValueKind == JsonValueKind.String && !string.IsNullOrEmpty(pw.GetString()))
                    {
                        var (sal, hash) = Seguridad.HashContrasena(pw.GetString()!);
                        a.ContrasenaSal = sal; a.ContrasenaHash = hash;
                    }
                    Almacen.Guardar();
                    Registro.Escribir("Ajustes guardados desde el manager.");
                    return Task.FromResult(RespuestaHttp.Json(EstadoJson()));
                }
                default:
                    return Task.FromResult(RespuestaHttp.Texto("No encontrado", 404, "text/plain; charset=utf-8"));
            }
        }
        catch (Exception ex)
        {
            Registro.Escribir($"Error en el manager: {ex.Message}");
            return Task.FromResult(RespuestaHttp.Json(
                new JsonObject { ["error"] = ex.Message }.ToJsonString(), 500));
        }
    }

    private string EstadoJson()
    {
        var a = Almacen.Ajustes;
        var dispositivos = new JsonArray();
        foreach (var d in a.Dispositivos.OrderByDescending(d => d.UltimoUso))
            dispositivos.Add(new JsonObject
            {
                ["id"] = d.Id, ["name"] = d.Nombre,
                ["created"] = d.Creado.ToString("o"), ["lastUse"] = d.UltimoUso.ToString("o")
            });
        var raices = new JsonArray();
        foreach (var r in a.RaicesArchivos) raices.Add(r);
        var registro = new JsonArray();
        foreach (var l in Registro.Ultimas()) registro.Add(l);
        return new JsonObject
        {
            ["server"] = Nombre,
            ["version"] = Despachador.Version,
            ["code"] = Emparejamiento.CodigoVigente(),
            ["codeExpiresInSec"] = Math.Max(0, (Emparejamiento.Caduca - DateTimeOffset.UtcNow).TotalSeconds),
            ["fingerprint"] = Huella,
            ["mac"] = Mac,
            ["ports"] = new JsonObject
            {
                ["manager"] = Puertos.Manager, ["discovery"] = Puertos.Descubrimiento,
                ["control"] = Puertos.Control, ["web"] = Puertos.Web
            },
            ["devices"] = dispositivos,
            ["settings"] = new JsonObject
            {
                ["filesEnabled"] = a.ArchivosActivados,
                ["roots"] = raices,
                ["commandEnabled"] = a.ComandoActivado,
                ["startWithSession"] = a.ArranqueConSesion,
                ["hasPassword"] = a.TieneContrasena
            },
            ["log"] = registro
        }.ToJsonString();
    }

    // ---------------- Sesión del protocolo ----------------
    private sealed class Sesion : IControlPantalla
    {
        private readonly MotorServidor _motor;
        private readonly Func<string, Task> _enviar;
        private readonly string _origen;
        private readonly bool _esWeb;
        private bool _autenticado;
        private string _dispositivo = "";
        private CancellationTokenSource? _pantallaCts;

        public Sesion(MotorServidor motor, Func<string, Task> enviar, string origen, bool esWeb)
        {
            _motor = motor; _enviar = enviar; _origen = origen; _esWeb = esWeb;
        }

        public async Task<string?> ProcesarAsync(string linea)
        {
            long id = 0;
            try
            {
                using var doc = JsonDocument.Parse(linea);
                var r = doc.RootElement;
                if (r.TryGetProperty("id", out var idEl) && idEl.ValueKind == JsonValueKind.Number)
                    id = idEl.TryGetInt64(out var i) ? i : 0;
                var tipo = r.TryGetProperty("type", out var t) ? t.GetString() : null;
                return tipo switch
                {
                    "pair" => Emparejar(id, r),
                    "hello" => Saludar(id, r),
                    "action" => await AccionAsync(id, r),
                    _ => Error(id, "unauthorized", "Mensaje no reconocido. Empareja tu teléfono primero.")
                };
            }
            catch (JsonException)
            {
                return Error(id, "unauthorized", "Mensaje no válido (JSON por línea).");
            }
            catch (Exception ex)
            {
                _motor.Registro.Escribir($"Error procesando mensaje: {ex.Message}");
                return Error(id, "unauthorized", "Algo falló en el servidor. Inténtalo otra vez.");
            }
        }

        private string Emparejar(long id, JsonElement r)
        {
            var nombre = Texto(r, "device") ?? "Teléfono";
            var ajustes = _motor.Almacen.Ajustes;
            if (ajustes.TieneContrasena)
            {
                var pw = Texto(r, "password") ?? "";
                if (!Seguridad.VerificarContrasena(pw, ajustes.ContrasenaSal, ajustes.ContrasenaHash))
                {
                    var limitado = _motor.Emparejamiento.RegistrarFalloExterno(_origen);
                    _motor.Registro.Escribir($"Emparejamiento rechazado (contraseña) desde {_origen}.");
                    return limitado
                        ? Error(id, "rate_limited", "Demasiados intentos. Espera un minuto y prueba otra vez.")
                        : Error(id, "bad_password", "La contraseña no es correcta.");
                }
            }
            var resultado = _motor.Emparejamiento.Intentar(Texto(r, "code"), _origen);
            switch (resultado)
            {
                case ResultadoCodigo.Limitado:
                    return Error(id, "rate_limited", "Demasiados intentos. Espera un minuto y prueba otra vez.");
                case ResultadoCodigo.Caducado:
                    return Error(id, "bad_code", "Ese código ya caducó. Mira el código nuevo en tu PC.");
                case ResultadoCodigo.Incorrecto:
                    _motor.Registro.Escribir($"Código incorrecto desde {_origen}.");
                    return Error(id, "bad_code", "Ese código no es correcto. Revisa los 6 dígitos de tu PC.");
            }
            var token = Seguridad.NuevoToken();
            if (_esWeb)
            {
                // Sesión web de corta vida (8 h), solo en memoria.
                lock (_motor._cerrojoWeb)
                    _motor._tokensWeb[Seguridad.HashToken(token)] = DateTimeOffset.UtcNow.AddHours(8);
            }
            else
            {
                _motor.Almacen.RegistrarDispositivo(nombre, Seguridad.HashToken(token));
            }
            _autenticado = true;
            _dispositivo = nombre;
            _motor.Registro.Escribir($"Dispositivo emparejado: {nombre} ({_origen}){(_esWeb ? " [web]" : "")}.");
            return new JsonObject
            {
                ["id"] = id, ["type"] = "pair_ok", ["token"] = token,
                ["fingerprint"] = _motor.Huella, ["server"] = _motor.Nombre,
                ["version"] = Despachador.Version, ["mac"] = _motor.Mac
            }.ToJsonString();
        }

        private string Saludar(long id, JsonElement r)
        {
            var token = Texto(r, "token") ?? "";
            var hash = Seguridad.HashToken(token);
            var dispositivo = _motor.Almacen.BuscarPorTokenHash(hash);
            var esWebValido = false;
            if (dispositivo == null)
            {
                lock (_motor._cerrojoWeb)
                {
                    if (_motor._tokensWeb.TryGetValue(hash, out var caduca))
                    {
                        if (caduca > DateTimeOffset.UtcNow) esWebValido = true;
                        else _motor._tokensWeb.Remove(hash);
                    }
                }
            }
            if (dispositivo == null && !esWebValido)
            {
                _motor.Registro.Escribir($"Token rechazado desde {_origen}.");
                return Error(id, "bad_token", "Este teléfono ya no está emparejado. Empareja otra vez con el código de tu PC.");
            }
            _autenticado = true;
            _dispositivo = dispositivo?.Nombre ?? Texto(r, "device") ?? "Web";
            return new JsonObject
            {
                ["id"] = id, ["type"] = "hello_ok", ["server"] = _motor.Nombre,
                ["version"] = Despachador.Version, ["mac"] = _motor.Mac,
                ["capabilities"] = new JsonArray("mouse", "keyboard", "screen", "files",
                    "process", "system", "catalog", "custom")
            }.ToJsonString();
        }

        private async Task<string> AccionAsync(long id, JsonElement r)
        {
            if (!_autenticado)
                return Error(id, "unauthorized", "Primero empareja tu teléfono con el código de tu PC.");
            var accion = Texto(r, "action") ?? "";
            var parametros = r.TryGetProperty("params", out var p) ? p : default;
            try
            {
                var data = await _motor._despachador.EjecutarAsync(accion, parametros, this);
                return new JsonObject
                {
                    ["id"] = id, ["type"] = "result", ["ok"] = true, ["data"] = data
                }.ToJsonString();
            }
            catch (ErrorAccion ex)
            {
                return ResultadoError(id, ex.Message);
            }
            catch (Exception ex)
            {
                _motor.Registro.Escribir($"Acción {accion} falló: {ex.Message}");
                return ResultadoError(id, $"No se pudo: {ex.Message}");
            }
        }

        private static string ResultadoError(long id, string mensaje) => new JsonObject
        {
            ["id"] = id, ["type"] = "result", ["ok"] = false, ["error"] = mensaje
        }.ToJsonString();

        private static string Error(long id, string codigo, string mensaje) => new JsonObject
        {
            ["id"] = id, ["type"] = "error", ["code"] = codigo, ["message"] = mensaje
        }.ToJsonString();

        private static string? Texto(JsonElement r, string nombre) =>
            r.ValueKind == JsonValueKind.Object && r.TryGetProperty(nombre, out var v) &&
            v.ValueKind == JsonValueKind.String ? v.GetString() : null;

        // ---- frame push ----
        public void IniciarPantalla(int monitor, int quality, double scale, int fps)
        {
            DetenerPantalla();
            _pantallaCts = new CancellationTokenSource();
            var ct = _pantallaCts.Token;
            var intervalo = TimeSpan.FromMilliseconds(1000.0 / fps);
            _ = Task.Run(async () =>
            {
                while (!ct.IsCancellationRequested)
                {
                    var inicio = DateTime.UtcNow;
                    try
                    {
                        var f = _motor._plataforma.CaptureFrame(monitor, quality, scale);
                        var marco = new JsonObject
                        {
                            ["id"] = 0, ["type"] = "frame", ["monitor"] = f.Monitor,
                            ["w"] = f.W, ["h"] = f.H,
                            ["jpeg"] = Convert.ToBase64String(f.Jpeg)
                        }.ToJsonString();
                        await _enviar(marco);
                    }
                    catch (Exception ex)
                    {
                        _motor.Registro.Escribir($"Captura de pantalla falló: {ex.Message}");
                        break;
                    }
                    var espera = intervalo - (DateTime.UtcNow - inicio);
                    if (espera > TimeSpan.Zero)
                    {
                        try { await Task.Delay(espera, ct); } catch { break; }
                    }
                }
            }, ct);
        }

        public void DetenerPantalla()
        {
            try { _pantallaCts?.Cancel(); } catch { }
            _pantallaCts = null;
        }
    }
}
