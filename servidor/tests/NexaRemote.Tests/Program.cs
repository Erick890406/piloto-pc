using System.Text.Json.Nodes;
using NexaRemote.Core;

// Tests sin paquetes externos: asserts de protocolo y seguridad.
// Sale con código != 0 si algo falla.
var fallos = 0;
var total = 0;
void Ok(bool condicion, string nombre)
{
    total++;
    if (condicion) Console.WriteLine($"  ok    {nombre}");
    else { fallos++; Console.WriteLine($"  FALLO {nombre}"); }
}

Console.WriteLine("== Token y contraseña ==");
var token = Seguridad.NuevoToken();
Ok(token.Length >= 40, "token de 32 bytes en base64url");
Ok(!token.Contains('+') && !token.Contains('/') && !token.Contains('='), "token base64url sin +/= ");
var hash = Seguridad.HashToken(token);
Ok(hash.Length == 64 && hash != token, "hash SHA-256 hex, distinto del token");
Ok(Seguridad.HashToken(token) == hash, "hash estable");
Ok(Seguridad.HashToken(token + "x") != hash, "token distinto, hash distinto");
var (sal, hashPw) = Seguridad.HashContrasena("clave-de-prueba");
Ok(Seguridad.VerificarContrasena("clave-de-prueba", sal, hashPw), "contraseña correcta verifica");
Ok(!Seguridad.VerificarContrasena("otra", sal, hashPw), "contraseña incorrecta no verifica");

Console.WriteLine("== Código de emparejamiento ==");
var ahora = DateTimeOffset.UtcNow;
var emp = new Emparejamiento(() => ahora);
var codigo = emp.Codigo;
Ok(codigo.Length == 6 && codigo.All(char.IsDigit), "código de 6 dígitos");
Ok(emp.Intentar("000000" == codigo ? "111111" : "000000", "1.2.3.4") == ResultadoCodigo.Incorrecto,
    "código incorrecto rechazado");
Ok(emp.Intentar(codigo, "1.2.3.4") == ResultadoCodigo.Correcto, "código correcto aceptado");
Ok(emp.Intentar(codigo, "1.2.3.4") != ResultadoCodigo.Correcto, "código quemado tras un uso (no reutilizable)");

var emp2 = new Emparejamiento(() => ahora);
var codigo2 = emp2.Codigo;
ahora = ahora.AddMinutes(5).AddSeconds(1);
Ok(emp2.Intentar(codigo2, "5.6.7.8") == ResultadoCodigo.Caducado, "código caduca a los 5 minutos");

ahora = DateTimeOffset.UtcNow;
var emp3 = new Emparejamiento(() => ahora);
var malo = emp3.Codigo == "000000" ? "111111" : "000000";
for (var i = 0; i < 5; i++) emp3.Intentar(malo, "9.9.9.9");
Ok(emp3.Intentar(emp3.Codigo, "9.9.9.9") == ResultadoCodigo.Limitado,
    "rate-limit: 5 fallos/minuto bloquean incluso el código bueno");
Ok(emp3.Intentar(emp3.Codigo, "8.8.8.8") == ResultadoCodigo.Correcto,
    "rate-limit es por origen: otra IP sí entra");
ahora = ahora.AddMinutes(2);
var emp4 = new Emparejamiento(() => ahora);
for (var i = 0; i < 5; i++) emp4.Intentar(emp4.Codigo == "000000" ? "111111" : "000000", "7.7.7.7");
ahora = ahora.AddMinutes(1).AddSeconds(1);
Ok(emp4.Intentar(emp4.Codigo, "7.7.7.7") == ResultadoCodigo.Correcto,
    "rate-limit se libera pasado el minuto");

Console.WriteLine("== Guard de rutas ==");
var tmp = Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), "nexa-tests-" + Guid.NewGuid().ToString("N")));
var raiz = Directory.CreateDirectory(Path.Combine(tmp.FullName, "Datos")).FullName;
var vecina = Directory.CreateDirectory(Path.Combine(tmp.FullName, "Datos2")).FullName;
var ajustes = new Ajustes { ArchivosActivados = false, RaicesArchivos = new List<string> { raiz } };
var guard = new GuardRutas(() => ajustes);
Ok(guard.ResolverPermitida(raiz) == null, "apagado por defecto: ni la raíz se sirve");
ajustes.ArchivosActivados = true;
Ok(guard.ResolverPermitida(raiz) == GuardRutas.Normalizar(raiz), "la raíz misma permitida");
Ok(guard.ResolverPermitida(Path.Combine(raiz, "sub", "foto.jpg")) != null, "subruta permitida");
Ok(guard.ResolverPermitida(Path.Combine(raiz, "..", "Datos2", "secreto.txt")) == null,
    "traversal .. fuera de la raíz rechazado");
Ok(guard.ResolverPermitida(Path.Combine(vecina, "secreto.txt")) == null,
    "prefijo tramposo Datos2 no está dentro de Datos");
Ok(guard.ResolverPermitida(tmp.FullName) == null, "padre de la raíz rechazado");
Ok(guard.ResolverPermitida("") == null && guard.ResolverPermitida(null) == null, "ruta vacía rechazada");
Ok(guard.EsRaiz(GuardRutas.Normalizar(raiz)), "EsRaiz reconoce la raíz");
Ok(GuardRutas.NombreSimpleValido("foto.jpg") == "foto.jpg", "nombre simple válido");
Ok(GuardRutas.NombreSimpleValido("../foto.jpg") == null, "nombre con .. rechazado");
Ok(GuardRutas.NombreSimpleValido("a/b.txt") == null, "nombre con barra rechazado");
Ok(GuardRutas.NombreSimpleValido("..") == null, "nombre .. rechazado");

Console.WriteLine("== Combinaciones de teclas ==");
Ok(Combo.Parsear("ctrl+shift+t") is ["ctrl", "shift", "t"], "combo texto ctrl+shift+t");
Ok(Combo.Parsear(new[] { "alt", "f4" }) is ["alt", "f4"], "combo lista alt+f4");
Ok(Combo.Parsear("win+r") is ["win", "r"], "combo win+r");
Ok(Combo.Parsear("control+escape") is ["ctrl", "esc"], "alias control/escape normalizados");
Ok(Combo.Parsear("ctrl+inventada") == null, "tecla inventada rechazada");
Ok(Combo.Parsear("") == null && Combo.Parsear((string?)null) == null, "combo vacío rechazado");
Ok(Combo.Parsear("ctrl+ctrl+t") == null, "combo con duplicados rechazado");
Ok(Combo.Parsear("ctrl+alt") == null, "combo solo modificadores rechazado");
Ok(Combo.EsTeclaValida("playpause") && Combo.EsTeclaValida("f12") && !Combo.EsTeclaValida("f99"),
    "teclas nombradas y F1-F12");

Console.WriteLine("== Mandos personalizados (remote.json) ==");
var valido = JsonNode.Parse("""
    {"id":"mi-mando","name":"Mi mando","category":"Personal","icon":"play",
     "layout":[{"row":[{"label":"Pausa","action":{"type":"key","key":"space"}},
                       {"label":"Volumen","slider":{"min":0,"max":100,"action":{"type":"media","key":"volup"}}}]}]}
    """) as JsonObject;
Ok(Catalogo.ValidarMando(valido).Count == 0, "remote.json válido aceptado");
var conScript = JsonNode.Parse("""
    {"id":"malo","name":"Malo","layout":[{"row":[{"label":"X","action":{"type":"script","code":"rm -rf /"}}]}]}
    """) as JsonObject;
Ok(Catalogo.ValidarMando(conScript).Count > 0, "remote.json con script rechazado (sin ejecutables)");
var sinNombre = JsonNode.Parse("""{"id":"x","layout":[]}""") as JsonObject;
Ok(Catalogo.ValidarMando(sinNombre).Count > 0, "remote.json sin name rechazado");
var sinLayout = JsonNode.Parse("""{"id":"x","name":"X"}""") as JsonObject;
Ok(Catalogo.ValidarMando(sinLayout).Count > 0, "remote.json sin layout rechazado");
var teclaMala = JsonNode.Parse("""
    {"id":"x","name":"X","layout":[{"row":[{"label":"X","action":{"type":"key","key":"inventada"}}]}]}
    """) as JsonObject;
Ok(Catalogo.ValidarMando(teclaMala).Count > 0, "remote.json con tecla inventada rechazado");

var datosDir = Path.Combine(tmp.FullName, "datos");
var registro = new Registro(datosDir);
var catalogo = new Catalogo(datosDir, registro);
Directory.CreateDirectory(Path.Combine(catalogo.CarpetaRemotos, "mi-mando"));
File.WriteAllText(Path.Combine(catalogo.CarpetaRemotos, "mi-mando", "remote.json"), valido!.ToJsonString());
Directory.CreateDirectory(Path.Combine(catalogo.CarpetaRemotos, "malo"));
File.WriteAllText(Path.Combine(catalogo.CarpetaRemotos, "malo", "remote.json"), conScript!.ToJsonString());
var personalizados = catalogo.ListarPersonalizados();
Ok(personalizados.Count == 1 && personalizados[0]["id"]?.GetValue<string>() == "mi-mando",
    "escaneo de remotos: entra el válido, fuera el inválido");
Ok(Catalogo.EsencialEmbebido().Count >= 5, "catálogo esencial embebido no vacío");
Ok(Catalogo.EsencialEmbebido().All(m => Catalogo.ValidarMando(m).Count == 0),
    "todo el catálogo esencial embebido es válido");

Console.WriteLine("== Certificado y ajustes persistentes ==");
var cert = Certificado.Crear("PC-PRUEBA");
var huella = Certificado.Huella(cert);
Ok(huella.Length == 64 && huella.All(c => "0123456789abcdef".Contains(c)), "huella SHA-256 hex de 64");
var cert2 = Certificado.ObtenerOCrear(datosDir, "PC-PRUEBA");
var cert3 = Certificado.ObtenerOCrear(datosDir, "PC-PRUEBA");
Ok(Certificado.Huella(cert2) == Certificado.Huella(cert3), "certificado persistente: misma huella al reabrir");

var almacen = new AlmacenAjustes(datosDir);
var tokenDisp = Seguridad.NuevoToken();
almacen.RegistrarDispositivo("OnePlus de prueba", Seguridad.HashToken(tokenDisp));
var textoArchivo = File.ReadAllText(almacen.RutaArchivo);
Ok(!textoArchivo.Contains(tokenDisp), "el token en claro NUNCA se guarda en ajustes.json");
Ok(textoArchivo.Contains(Seguridad.HashToken(tokenDisp)), "solo se guarda el hash del token");
var almacen2 = new AlmacenAjustes(datosDir);
Ok(almacen2.BuscarPorTokenHash(Seguridad.HashToken(tokenDisp))?.Nombre == "OnePlus de prueba",
    "dispositivo persiste y se reconoce por hash");
Ok(almacen2.BuscarPorTokenHash(Seguridad.HashToken("token-falso")) == null, "token falso no reconoce a nadie");
var idDisp = almacen2.Ajustes.Dispositivos[0].Id;
Ok(almacen2.Revocar(idDisp) && almacen2.BuscarPorTokenHash(Seguridad.HashToken(tokenDisp)) == null,
    "revocar deja fuera al dispositivo");
Ok(!new Ajustes().ArchivosActivados && !new Ajustes().ComandoActivado,
    "archivos y comando apagados por defecto");

Console.WriteLine("== CLI de instalación (consola/agentes) ==");
Ok(Cli.EsComando(new[] { "--instalar" }) && !Cli.EsComando(Array.Empty<string>())
    && !Cli.EsComando(new[] { "--manager" }), "solo los comandos CLI entran en modo consola");
var opInstalar = Cli.Parsear(new[] { "--instalar", "--silencioso", "--autoinicio", "--cortafuegos-local", "--json" });
Ok(opInstalar is { Comando: "--instalar", Silencioso: true, Autoinicio: true, Cortafuegos: true, Json: true },
    "parseo: instalar silencioso con autoinicio, cortafuegos y json");
var opSin = Cli.Parsear(new[] { "--instalar", "--sin-autoinicio", "--sin-cortafuegos", "--carpeta", "C:\\Prueba" });
Ok(opSin is { Autoinicio: false, Cortafuegos: false, Carpeta: "C:\\Prueba" },
    "parseo: sin autoinicio/cortafuegos y carpeta propia");
Ok(Cli.Parsear(new[] { "--estado", "--json" }) is { Comando: "--estado", Json: true },
    "parseo: estado json");
Ok(Cli.Parsear(new[] { "--codigo-emparejamiento", "--nuevo" }) is { Nuevo: true },
    "parseo: código nuevo");
Ok(Cli.Parsear(new[] { "--desinstalar", "--borrar-datos" }) is { BorrarDatos: true },
    "parseo: desinstalar borrando datos");
Ok(Cli.Parsear(new[] { "--inventado" }) == null && Cli.Parsear(new[] { "--instalar", "--carpeta" }) == null
    && Cli.Parsear(Array.Empty<string>()) == null,
    "parseo: uso incorrecto rechazado (salida 64)");
Ok(Cli.Ayuda.Contains("--instalar") && Cli.Ayuda.Contains("19512"),
    "la ayuda documenta comandos y puertos");
Ok(Cli.CarpetaInstalacionPorDefecto().EndsWith(Path.Combine("Programs", "PilotoPC")),
    "carpeta por defecto en el perfil del usuario (sin admin)");
var carpetaCli = Directory.CreateDirectory(Path.Combine(tmp.FullName, "cli")).FullName;
File.WriteAllText(Path.Combine(carpetaCli, "PilotoPC.exe"), "prueba");
var estadoFalso = System.Text.Json.Nodes.JsonNode.Parse(
    """{"server":"PC-PRUEBA","version":"1.0.5","code":"123456","devices":[{"id":"a"}]}""")
    as System.Text.Json.Nodes.JsonObject;
Ok(Cli.EstadoCon(Cli.Parsear(new[] { "--estado", "--json", "--carpeta", carpetaCli })!, estadoFalso) == Cli.Ok,
    "estado con manager encendido devuelve 0");
Ok(Cli.EstadoCon(Cli.Parsear(new[] { "--estado", "--json", "--carpeta", carpetaCli })!, null) == Cli.NoEncendido,
    "estado sin manager devuelve 2");

try { Directory.Delete(tmp.FullName, recursive: true); } catch { }
Console.WriteLine(fallos == 0
    ? $"RESULTADO: {total}/{total} tests en verde."
    : $"RESULTADO: {fallos} FALLOS de {total} tests.");
return fallos == 0 ? 0 : 1;
