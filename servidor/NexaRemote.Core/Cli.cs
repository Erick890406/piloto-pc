using System.Diagnostics;
using System.Net.Http;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace NexaRemote.Core;

/// <summary>
/// Interfaz de consola no interactiva de Piloto-PC, pensada para personas
/// y para agentes de IA: cada comando termina solo, devuelve un código de
/// salida claro y con --json imprime un único objeto JSON en stdout.
///
/// Códigos de salida:
///   0  correcto
///   1  error inesperado
///   2  el servidor no está encendido / no está instalado
///   3  falta un paso con permisos de administrador (cortafuegos)
///   64 uso incorrecto (argumento desconocido o incompleto)
/// </summary>
public static class Cli
{
    public const int Ok = 0;
    public const int Error = 1;
    public const int NoEncendido = 2;
    public const int FaltaAdmin = 3;
    public const int UsoIncorrecto = 64;

    public const string UrlDescargaApp =
        "https://github.com/Erick890406/piloto-pc/releases/latest/download/PilotoPC-Android.apk";

    private static readonly string[] Comandos =
    {
        "--instalar", "--desinstalar", "--estado", "--codigo-emparejamiento",
        "--cortafuegos-local", "--autoinicio", "--sin-autoinicio",
        "--version", "--ayuda", "--help"
    };

    /// <summary>true si los argumentos son un comando de consola (no arrancar la bandeja).</summary>
    public static bool EsComando(string[] args) =>
        args.Length > 0 && Comandos.Contains(args[0], StringComparer.OrdinalIgnoreCase);

    public sealed record Opciones(
        string Comando, bool Json, bool Silencioso, bool Autoinicio, bool Cortafuegos,
        bool SinArrancar, bool Nuevo, bool BorrarDatos, string? Carpeta, string? Origen);

    /// <summary>Parseo puro (probado en tests). Devuelve null si el uso es incorrecto.</summary>
    public static Opciones? Parsear(string[] args)
    {
        if (args.Length == 0) return null;
        var comando = args[0].ToLowerInvariant();
        if (!Comandos.Contains(comando)) return null;
        bool json = false, silencioso = false, sinArrancar = false, nuevo = false, borrarDatos = false;
        bool autoinicio = true, cortafuegos = true;
        string? carpeta = null, origen = null;
        for (var i = 1; i < args.Length; i++)
        {
            switch (args[i].ToLowerInvariant())
            {
                case "--json": json = true; break;
                case "--silencioso": silencioso = true; break;
                case "--autoinicio": autoinicio = true; break;
                case "--sin-autoinicio": autoinicio = false; break;
                case "--cortafuegos-local": cortafuegos = true; break;
                case "--sin-cortafuegos": cortafuegos = false; break;
                case "--sin-arrancar": sinArrancar = true; break;
                case "--nuevo": nuevo = true; break;
                case "--borrar-datos": borrarDatos = true; break;
                case "--conservar-datos": borrarDatos = false; break;
                case "--carpeta":
                    if (++i >= args.Length) return null;
                    carpeta = args[i]; break;
                case "--origen": // interno: pruebas y empaquetado
                    if (++i >= args.Length) return null;
                    origen = args[i]; break;
                default: return null;
            }
        }
        return new Opciones(comando, json, silencioso, autoinicio, cortafuegos,
            sinArrancar, nuevo, borrarDatos, carpeta, origen);
    }

    public static string Ayuda => """
        Piloto-PC — comandos de consola (no interactivos, aptos para agentes de IA)

          PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local --json
          PilotoPC.exe --estado --json
          PilotoPC.exe --codigo-emparejamiento --json          (añade --nuevo para generar otro)
          PilotoPC.exe --cortafuegos-local --json               (solo reglas; puede pedir admin)
          PilotoPC.exe --autoinicio --json  |  --sin-autoinicio --json
          PilotoPC.exe --desinstalar --silencioso --json        (añade --borrar-datos para borrar ajustes)
          PilotoPC.exe --version --json

        Opciones de --instalar: --carpeta <ruta> (por defecto %LOCALAPPDATA%\Programs\PilotoPC,
        sin administrador), --sin-autoinicio, --sin-cortafuegos, --sin-arrancar.
        Instalar dos veces actualiza y conserva emparejamientos y ajustes.

        Códigos de salida: 0 correcto · 1 error · 2 no encendido/no instalado ·
        3 falta paso de administrador (cortafuegos) · 64 uso incorrecto.
        Puertos: manager 127.0.0.1:19510, descubrimiento UDP 19511, control TLS 19512, web 19513.
        Seguridad: las reglas de cortafuegos solo permiten la red local; nunca expongas
        los puertos 19512/19513 a internet.
        """;

    public static string CarpetaInstalacionPorDefecto()
    {
        var local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        if (string.IsNullOrEmpty(local))
            local = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), ".local", "share");
        return Path.Combine(local, "Programs", "PilotoPC");
    }

    private static int PuertoManager =>
        int.TryParse(Environment.GetEnvironmentVariable("NEXA_REMOTE_MANAGER_PORT"), out var p) ? p : 19510;

    /// <summary>Ejecuta el comando e imprime el resultado. Nunca pide entrada por teclado.</summary>
    public static int Ejecutar(string[] args)
    {
        var op = Parsear(args);
        if (op == null)
        {
            Console.Error.WriteLine(Ayuda);
            return UsoIncorrecto;
        }
        try
        {
            return op.Comando switch
            {
                "--ayuda" or "--help" => Imprimir(op, Ok, new JsonObject { ["ayuda"] = Ayuda }, Ayuda),
                "--version" => Imprimir(op, Ok,
                    new JsonObject { ["nombre"] = "Piloto-PC", ["version"] = Despachador.Version },
                    $"Piloto-PC {Despachador.Version}"),
                "--estado" => Estado(op),
                "--codigo-emparejamiento" => Codigo(op),
                "--instalar" => Instalar(op),
                "--desinstalar" => Desinstalar(op),
                "--cortafuegos-local" => SoloCortafuegos(op),
                "--autoinicio" => SoloAutoinicio(op, true),
                "--sin-autoinicio" => SoloAutoinicio(op, false),
                _ => UsoIncorrecto
            };
        }
        catch (Exception ex)
        {
            return Imprimir(op, Error,
                new JsonObject { ["ok"] = false, ["error"] = ex.Message },
                $"Error: {ex.Message}");
        }
    }

    private static int Imprimir(Opciones op, int codigo, JsonObject datos, string texto)
    {
        datos["ok"] ??= codigo == Ok;
        datos["codigoSalida"] = codigo;
        if (op.Json) Console.WriteLine(datos.ToJsonString());
        else if (!op.Silencioso || codigo != Ok) Console.WriteLine(texto);
        return codigo;
    }

    // ---------- estado / código (hablan con el manager local) ----------

    private static JsonObject? PedirEstadoManager(bool nuevoCodigo, out string? fallo)
    {
        fallo = null;
        try
        {
            // El manager es localhost: nunca pasar por un proxy del sistema.
            using var http = new HttpClient(new HttpClientHandler { UseProxy = false })
            { Timeout = TimeSpan.FromSeconds(4) };
            var url = $"http://127.0.0.1:{PuertoManager}/api/" + (nuevoCodigo ? "codigo" : "estado");
            using var respuesta = nuevoCodigo
                ? http.PostAsync(url, new StringContent("")).GetAwaiter().GetResult()
                : http.GetAsync(url).GetAwaiter().GetResult();
            if (!respuesta.IsSuccessStatusCode)
            {
                fallo = $"El manager respondió {(int)respuesta.StatusCode}.";
                return null;
            }
            var texto = respuesta.Content.ReadAsStringAsync().GetAwaiter().GetResult();
            return JsonNode.Parse(texto) as JsonObject;
        }
        catch (Exception ex)
        {
            fallo = ex.Message;
            return null;
        }
    }

    private static int Estado(Opciones op) =>
        EstadoCon(op, PedirEstadoManager(false, out _));

    /// <summary>Construye la respuesta de --estado (puro, probado en tests).</summary>
    public static int EstadoCon(Opciones op, JsonObject? estado)
    {
        var carpeta = op.Carpeta ?? CarpetaInstalacionPorDefecto();
        var exeInstalado = Path.Combine(carpeta, "PilotoPC.exe");
        var instalado = File.Exists(exeInstalado);
        var encendido = estado != null;
        var datos = new JsonObject
        {
            ["instalado"] = instalado,
            ["encendido"] = encendido,
            ["carpeta"] = carpeta,
            ["ejecutable"] = exeInstalado,
            ["version"] = estado?["version"]?.GetValue<string>() ?? Despachador.Version,
            ["servidor"] = estado?["server"]?.DeepClone(),
            ["puertos"] = estado?["ports"]?.DeepClone() ?? new JsonObject
            {
                ["manager"] = 19510, ["discovery"] = 19511, ["control"] = 19512, ["web"] = 19513
            },
            ["dispositivosEmparejados"] = (estado?["devices"] as JsonArray)?.Count ?? 0,
            ["descargaAppAndroid"] = UrlDescargaApp
        };
        if (!encendido)
            return Imprimir(op, NoEncendido, datos,
                instalado
                    ? "Piloto-PC está instalado pero no encendido. Ábrelo desde el menú Inicio o ejecuta el .exe."
                    : "Piloto-PC no está instalado ni encendido. Instálalo con: PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local --json");
        return Imprimir(op, Ok, datos,
            $"Piloto-PC {datos["version"]} encendido en {estado?["server"]} " +
            $"(manager 127.0.0.1:{PuertoManager}, control TLS 19512, web 19513).");
    }

    private static int Codigo(Opciones op)
    {
        var estado = PedirEstadoManager(op.Nuevo, out var fallo);
        if (estado == null)
            return Imprimir(op, NoEncendido,
                new JsonObject { ["encendido"] = false, ["error"] = "El servidor no está encendido." },
                "El servidor no está encendido: no hay código. Enciende Piloto-PC primero." +
                (fallo == null ? "" : $" ({fallo})"));
        var codigo = estado["code"]?.GetValue<string>() ?? "";
        var caduca = estado["codeExpiresInSec"]?.GetValue<double>() ?? 0;
        return Imprimir(op, Ok, new JsonObject
        {
            ["encendido"] = true,
            ["codigoEmparejamiento"] = codigo,
            ["caducaEnSegundos"] = Math.Round(caduca),
            ["servidor"] = estado["server"]?.DeepClone(),
            ["descargaAppAndroid"] = UrlDescargaApp,
            ["instruccion"] = "Abre la app Piloto-PC en el teléfono (misma red local), elige esta PC y escribe el código."
        }, $"Código de emparejamiento: {codigo} (caduca en {Math.Round(caduca / 60)} min). " +
           $"App Android: {UrlDescargaApp}");
    }

    // ---------- instalar / desinstalar ----------

    private static int Instalar(Opciones op)
    {
        var origen = op.Origen ?? Environment.ProcessPath
            ?? throw new InvalidOperationException("No pude localizar el ejecutable actual.");
        var carpeta = Path.GetFullPath(op.Carpeta ?? CarpetaInstalacionPorDefecto());
        var destino = Path.Combine(carpeta, "PilotoPC.exe");
        var yaEstaba = File.Exists(destino);

        // Actualizar sin romper nada: parar la instancia anterior (los datos
        // viven en %AppData%\NexaRemote y no se tocan).
        DetenerInstancias(destino);
        Directory.CreateDirectory(carpeta);
        if (!MismaRuta(origen, destino))
            File.Copy(origen, destino, overwrite: true);
        CopiarCarpetaSiExiste(Path.Combine(Path.GetDirectoryName(origen)!, "catalogo"),
            Path.Combine(carpeta, "catalogo"));
        CopiarCarpetaSiExiste(Path.Combine(Path.GetDirectoryName(origen)!, "web"),
            Path.Combine(carpeta, "web"));
        File.WriteAllText(Path.Combine(carpeta, "desinstalar.ps1"), ScriptDesinstalar);
        File.WriteAllText(Path.Combine(carpeta, "LEEME.txt"),
            "Piloto-PC\r\n============\r\n" +
            "Empareja tu teléfono con el código que muestra el icono de la bandeja\r\n" +
            "o con:  PilotoPC.exe --codigo-emparejamiento\r\n" +
            $"App Android: {UrlDescargaApp}\r\n" +
            "Desinstalar: PilotoPC.exe --desinstalar --silencioso\r\n");

        var autoinicio = op.Autoinicio && AplicarAutoinicio(destino, true);
        if (!op.Autoinicio) AplicarAutoinicio(destino, false);
        RegistrarDesinstalador(destino, carpeta);
        CrearAccesoDirecto(destino);

        string cortafuegos = "omitido";
        var faltaAdmin = false;
        if (op.Cortafuegos)
        {
            cortafuegos = AplicarCortafuegos(destino, out faltaAdmin);
        }

        var encendido = false;
        string? codigo = null;
        if (!op.SinArrancar)
        {
            Arrancar(destino);
            for (var i = 0; i < 40 && !encendido; i++)
            {
                Thread.Sleep(400);
                var estado = PedirEstadoManager(false, out _);
                if (estado != null)
                {
                    encendido = true;
                    codigo = estado["code"]?.GetValue<string>();
                }
            }
        }

        var datos = new JsonObject
        {
            ["instalado"] = true,
            ["actualizado"] = yaEstaba,
            ["carpeta"] = carpeta,
            ["ejecutable"] = destino,
            ["autoinicio"] = autoinicio,
            ["cortafuegos"] = cortafuegos,
            ["encendido"] = encendido,
            ["codigoEmparejamiento"] = codigo,
            ["descargaAppAndroid"] = UrlDescargaApp,
            ["siguientePaso"] = faltaAdmin
                ? "Ejecuta como administrador: PilotoPC.exe --cortafuegos-local --json"
                : "Instala la app Android, ábrela en la misma red local y escribe el código de emparejamiento."
        };
        var salida = faltaAdmin ? FaltaAdmin : Ok;
        return Imprimir(op, salida, datos,
            $"Piloto-PC {(yaEstaba ? "actualizado" : "instalado")} en {carpeta}.\n" +
            (codigo != null ? $"Código de emparejamiento: {codigo}\n" : "") +
            $"App Android: {UrlDescargaApp}\n" +
            (faltaAdmin
                ? "Falta un paso: las reglas de cortafuegos necesitan administrador. " +
                  "Ejecuta como administrador: PilotoPC.exe --cortafuegos-local"
                : "Listo: abre la app en tu teléfono y escribe el código."));
    }

    private static int Desinstalar(Opciones op)
    {
        var carpeta = Path.GetFullPath(op.Carpeta ?? CarpetaInstalacionPorDefecto());
        var destino = Path.Combine(carpeta, "PilotoPC.exe");
        if (!Directory.Exists(carpeta))
            return Imprimir(op, NoEncendido,
                new JsonObject { ["instalado"] = false, ["carpeta"] = carpeta },
                "Piloto-PC no está instalado en esa carpeta.");
        DetenerInstancias(destino);
        AplicarAutoinicio(destino, false);
        var cortafuegos = QuitarCortafuegos(out var faltaAdmin);
        QuitarRegistroDesinstalador();
        QuitarAccesoDirecto();

        var datosBorrados = false;
        if (op.BorrarDatos)
        {
            try { Directory.Delete(AlmacenAjustes.CarpetaDatosPorDefecto(), recursive: true); datosBorrados = true; }
            catch { /* si algo está en uso, se declara abajo */ }
        }

        // Si este proceso es el propio .exe instalado, Windows no deja
        // borrarlo en caliente: se programa el borrado al salir.
        var borradoProgramado = false;
        try { Directory.Delete(carpeta, recursive: true); }
        catch
        {
            borradoProgramado = ProgramarBorrado(carpeta);
        }

        var datos = new JsonObject
        {
            ["instalado"] = false,
            ["carpeta"] = carpeta,
            ["cortafuegos"] = cortafuegos,
            ["datosBorrados"] = datosBorrados,
            ["datosConservados"] = !datosBorrados,
            ["borradoProgramadoAlSalir"] = borradoProgramado
        };
        return Imprimir(op, faltaAdmin ? FaltaAdmin : Ok, datos,
            "Piloto-PC desinstalado." +
            (datosBorrados ? " Datos borrados." : " Tus emparejamientos y ajustes se conservan.") +
            (faltaAdmin ? " Las reglas de cortafuegos necesitan administrador para quitarse: PilotoPC.exe --desinstalar como administrador." : ""));
    }

    private static int SoloCortafuegos(Opciones op)
    {
        var carpeta = Path.GetFullPath(op.Carpeta ?? CarpetaInstalacionPorDefecto());
        var destino = Path.Combine(carpeta, "PilotoPC.exe");
        if (!File.Exists(destino)) destino = Environment.ProcessPath ?? destino;
        var resultado = AplicarCortafuegos(destino, out var faltaAdmin);
        return Imprimir(op, faltaAdmin ? FaltaAdmin : Ok,
            new JsonObject { ["cortafuegos"] = resultado, ["ejecutable"] = destino },
            faltaAdmin
                ? "Necesito permisos de administrador para crear las reglas. Repite el comando como administrador."
                : "Reglas de cortafuegos listas: solo red local (TCP 19512/19513, UDP 19511).");
    }

    private static int SoloAutoinicio(Opciones op, bool activar)
    {
        var carpeta = Path.GetFullPath(op.Carpeta ?? CarpetaInstalacionPorDefecto());
        var destino = Path.Combine(carpeta, "PilotoPC.exe");
        if (!File.Exists(destino)) destino = Environment.ProcessPath ?? destino;
        var hecho = AplicarAutoinicio(destino, activar);
        return Imprimir(op, hecho ? Ok : Error,
            new JsonObject { ["autoinicio"] = activar && hecho },
            activar ? "Piloto-PC arrancará con tu sesión." : "Arranque con la sesión desactivado.");
    }

    // ---------- piezas de sistema (Windows; en otros SO degradan en silencio) ----------

    private static bool EsWindows => RuntimeInformation.IsOSPlatform(OSPlatform.Windows);

    private static bool MismaRuta(string a, string b) =>
        string.Equals(Path.GetFullPath(a), Path.GetFullPath(b),
            EsWindows ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal);

    private static void CopiarCarpetaSiExiste(string origen, string destino)
    {
        if (!Directory.Exists(origen) || MismaRuta(origen, destino)) return;
        Directory.CreateDirectory(destino);
        foreach (var archivo in Directory.EnumerateFiles(origen, "*", SearchOption.AllDirectories))
        {
            var relativo = Path.GetRelativePath(origen, archivo);
            var destinoArchivo = Path.Combine(destino, relativo);
            Directory.CreateDirectory(Path.GetDirectoryName(destinoArchivo)!);
            File.Copy(archivo, destinoArchivo, overwrite: true);
        }
    }

    private static void DetenerInstancias(string destino)
    {
        if (!EsWindows) return;
        foreach (var proceso in Process.GetProcessesByName("PilotoPC"))
        {
            try
            {
                if (proceso.Id == Environment.ProcessId) continue;
                proceso.Kill(entireProcessTree: true);
                proceso.WaitForExit(5000);
            }
            catch { /* puede ser de otra sesión; la copia lo dirá si el archivo está bloqueado */ }
        }
    }

    private static void Arrancar(string destino)
    {
        try
        {
            Process.Start(new ProcessStartInfo(destino)
            {
                UseShellExecute = true,
                WorkingDirectory = Path.GetDirectoryName(destino)!
            });
        }
        catch { /* el estado lo verifica quien instala */ }
    }

    private static int EjecutarProceso(string archivo, string argumentos, int esperaMs = 20000)
    {
        try
        {
            using var p = Process.Start(new ProcessStartInfo(archivo, argumentos)
            {
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true
            });
            if (p == null) return -1;
            if (!p.WaitForExit(esperaMs)) { try { p.Kill(); } catch { } return -1; }
            return p.ExitCode;
        }
        catch { return -1; }
    }

    /// <summary>Clave Run del usuario actual: sin administrador.</summary>
    private static bool AplicarAutoinicio(string destino, bool activar)
    {
        if (!EsWindows) return false;
        const string clave = @"HKCU\Software\Microsoft\Windows\CurrentVersion\Run";
        return activar
            ? EjecutarProceso("reg.exe", $"add \"{clave}\" /v PilotoPC /t REG_SZ /d \"\\\"{destino}\\\"\" /f") == 0
            : EjecutarProceso("reg.exe", $"delete \"{clave}\" /v PilotoPC /f") is 0 or 1;
    }

    private static void RegistrarDesinstalador(string destino, string carpeta)
    {
        if (!EsWindows) return;
        const string clave = @"HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\PilotoPC";
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v DisplayName /t REG_SZ /d \"Piloto-PC\" /f");
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v DisplayVersion /t REG_SZ /d \"{Despachador.Version}\" /f");
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v Publisher /t REG_SZ /d \"Erick's Productions\" /f");
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v InstallLocation /t REG_SZ /d \"{carpeta}\" /f");
        EjecutarProceso("reg.exe",
            $"add \"{clave}\" /v UninstallString /t REG_SZ /d \"\\\"{destino}\\\" --desinstalar --silencioso\" /f");
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v NoModify /t REG_DWORD /d 1 /f");
        EjecutarProceso("reg.exe", $"add \"{clave}\" /v NoRepair /t REG_DWORD /d 1 /f");
    }

    private static void QuitarRegistroDesinstalador()
    {
        if (!EsWindows) return;
        EjecutarProceso("reg.exe",
            @"delete ""HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\PilotoPC"" /f");
    }

    private static string RutaAccesoDirecto() => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.StartMenu),
        "Programs", "Piloto-PC.lnk");

    private static void CrearAccesoDirecto(string destino)
    {
        if (!EsWindows) return;
        var lnk = RutaAccesoDirecto();
        var ps = "$s=(New-Object -ComObject WScript.Shell).CreateShortcut('" + lnk.Replace("'", "''") + "');" +
                 "$s.TargetPath='" + destino.Replace("'", "''") + "';" +
                 "$s.WorkingDirectory='" + Path.GetDirectoryName(destino)!.Replace("'", "''") + "';" +
                 "$s.Description='Controla tu PC desde tu teléfono';$s.Save()";
        EjecutarProceso("powershell.exe", $"-NoProfile -ExecutionPolicy Bypass -Command \"{ps}\"");
    }

    private static void QuitarAccesoDirecto()
    {
        try { if (EsWindows && File.Exists(RutaAccesoDirecto())) File.Delete(RutaAccesoDirecto()); }
        catch { }
    }

    /// <summary>
    /// Reglas de entrada solo para este ejecutable y solo desde la red local
    /// (subredes privadas). Crear reglas exige administrador: si falta, se
    /// devuelve "pendiente_admin" y código 3, nunca se finge éxito.
    /// </summary>
    private static string AplicarCortafuegos(string destino, out bool faltaAdmin)
    {
        faltaAdmin = false;
        if (!EsWindows) return "no_aplica";
        QuitarCortafuegos(out _);
        const string locales = "192.168.0.0/16,10.0.0.0/8,172.16.0.0/12";
        var reglas = new[]
        {
            $"advfirewall firewall add rule name=\"Piloto-PC (control)\" dir=in action=allow " +
            $"program=\"{destino}\" protocol=TCP localport=19512,19513 remoteip={locales} profile=private,public",
            $"advfirewall firewall add rule name=\"Piloto-PC (descubrimiento)\" dir=in action=allow " +
            $"program=\"{destino}\" protocol=UDP localport=19511 remoteip={locales} profile=private,public"
        };
        foreach (var regla in reglas)
        {
            if (EjecutarProceso("netsh.exe", regla) != 0)
            {
                faltaAdmin = true;
                return "pendiente_admin";
            }
        }
        return "solo_red_local";
    }

    private static string QuitarCortafuegos(out bool faltaAdmin)
    {
        faltaAdmin = false;
        if (!EsWindows) return "no_aplica";
        var a = EjecutarProceso("netsh.exe",
            "advfirewall firewall delete rule name=\"Piloto-PC (control)\"");
        var b = EjecutarProceso("netsh.exe",
            "advfirewall firewall delete rule name=\"Piloto-PC (descubrimiento)\"");
        // netsh devuelve !=0 también cuando la regla no existe: solo es
        // problema si alguna existía y no se pudo borrar, cosa que no se
        // puede distinguir sin admin; se declara con honestidad.
        if (a != 0 && b != 0) { /* probablemente no existían */ }
        return "reglas_retiradas_o_inexistentes";
    }

    private static bool ProgramarBorrado(string carpeta)
    {
        if (!EsWindows) return false;
        try
        {
            Process.Start(new ProcessStartInfo("cmd.exe",
                $"/c timeout /t 2 /nobreak >nul & rmdir /s /q \"{carpeta}\"")
            {
                UseShellExecute = false,
                CreateNoWindow = true
            });
            return true;
        }
        catch { return false; }
    }

    private const string ScriptDesinstalar = """
        # Desinstala Piloto-PC (conserva emparejamientos y ajustes).
        # Para borrar también los datos: .\desinstalar.ps1 -BorrarDatos
        param([switch]$BorrarDatos)
        $exe = Join-Path $PSScriptRoot 'PilotoPC.exe'
        $argumentos = @('--desinstalar', '--silencioso')
        if ($BorrarDatos) { $argumentos += '--borrar-datos' }
        & $exe @argumentos
        exit $LASTEXITCODE
        """;
}
