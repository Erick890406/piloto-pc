using NexaRemote.Core;

// Servidor de prueba multiplataforma (Linux/VM): mismo protocolo v1 con
// acciones simuladas registradas. Nada toca el sistema de verdad.
// Uso: PilotoPC.Prueba [--datos <carpeta>] [--manager N] [--descubrimiento N]
//                        [--control N] [--web N] [--nombre NOMBRE] [--web-dir <carpeta>]
// También acepta los comandos CLI (--estado, --instalar…) para probarlos en VM.
if (Cli.EsComando(args)) return Cli.Ejecutar(args);
var conocidos = new[] { "--datos", "--manager", "--descubrimiento", "--control", "--web", "--nombre", "--web-dir" };
if (args.Length > 0 && args[0].StartsWith("--") && !conocidos.Contains(args[0]))
    return Cli.Ejecutar(args); // desconocido => ayuda + salida 64
var args2 = args.ToList();
string? Valor(string nombre)
{
    var i = args2.IndexOf(nombre);
    return i >= 0 && i + 1 < args2.Count ? args2[i + 1] : null;
}
int Puerto(string nombre, int defecto) =>
    int.TryParse(Valor(nombre), out var p) ? p : defecto;

var puertos = new Puertos(
    Manager: Puerto("--manager", 29510),
    Descubrimiento: Puerto("--descubrimiento", 29511),
    Control: Puerto("--control", 29512),
    Web: Puerto("--web", 29513));

var acciones = new AccionesSimuladas();
using var motor = new MotorServidor(acciones, new OpcionesMotor
{
    Puertos = puertos,
    CarpetaDatos = Valor("--datos"),
    NombreServidor = Valor("--nombre") ?? "PC-DE-PRUEBA",
    CarpetaWeb = Valor("--web-dir")
});
motor.Iniciar();
Console.WriteLine($"LISTO manager={puertos.Manager} descubrimiento={puertos.Descubrimiento} " +
    $"control={puertos.Control} web={puertos.Web} codigo={motor.Emparejamiento.CodigoVigente()} huella={motor.Huella}");
Console.Out.Flush();

using var espera = new ManualResetEventSlim();
Console.CancelKeyPress += (_, e) => { e.Cancel = true; espera.Set(); };
AppDomain.CurrentDomain.ProcessExit += (_, _) => espera.Set();
espera.Wait();
motor.Detener();
Console.WriteLine("Acciones simuladas registradas:");
foreach (var linea in acciones.Registro) Console.WriteLine("  " + linea);

return 0;
