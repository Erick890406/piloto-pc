using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using System.Drawing.Drawing2D;
using System.Windows.Forms;
using Microsoft.Win32;
using NexaRemote.Core;

namespace NexaRemote.Server;

/// <summary>
/// Piloto-PC para Windows: bandeja del sistema + motor del protocolo v1.
/// Icono Piloto-PC dibujado por código (timón ámbar + cursor, trazo grueso,
/// centrado por construcción), sin assets externos.
/// </summary>
internal static class Program
{
    [DllImport("kernel32.dll")]
    private static extern bool AttachConsole(int processId);

    [DllImport("kernel32.dll")]
    private static extern bool AllocConsole();

    [STAThread]
    private static int Main(string[] args)
    {
        // Consola no interactiva (personas y agentes de IA): --instalar,
        // --estado, --codigo-emparejamiento, --desinstalar… con --json.
        // Como el exe es WinExe, hay que engancharse a la consola del padre.
        if (Cli.EsComando(args) ||
            (args.Length > 0 && args[0].StartsWith("--") && args[0] != "--manager"))
        {
            if (!AttachConsole(-1)) AllocConsole();
            return Cli.Ejecutar(args); // desconocido => ayuda + salida 64
        }

        Application.SetHighDpiMode(HighDpiMode.SystemAware);
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        using var mutex = new Mutex(initiallyOwned: true, "PilotoPC-Servidor", out var esUnico);
        if (!esUnico)
        {
            MessageBox.Show("Piloto-PC ya está encendido en tu bandeja del sistema.",
                "Piloto-PC", MessageBoxButtons.OK, MessageBoxIcon.Information);
            return 0;
        }

        MotorServidor motor;
        try
        {
            motor = new MotorServidor(new AccionesWindows(), new OpcionesMotor
            {
                AlCambiarArranqueConSesion = AplicarArranqueConSesion
            });
            motor.Iniciar();
            if (motor.Almacen.Ajustes.ArranqueConSesion)
                AplicarArranqueConSesion(true); // refresca la ruta si el exe se movió
        }
        catch (Exception ex)
        {
            MessageBox.Show($"No pude encender Piloto-PC:\n\n{ex.Message}\n\n" +
                "Revisa que ningún otro programa esté usando los puertos 19510-19513.",
                "Piloto-PC", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }

        using (motor)
        using (var bandeja = new Bandeja(motor))
        {
            if (args.Contains("--manager")) bandeja.AbrirManager();
            Application.Run();
        }
        return 0;
    }

    internal static void AplicarArranqueConSesion(bool activar)
    {
        using var clave = Registry.CurrentUser.OpenSubKey(
            @"Software\Microsoft\Windows\CurrentVersion\Run", writable: true);
        if (clave == null) return;
        if (activar)
            clave.SetValue("PilotoPC", $"\"{Environment.ProcessPath}\"");
        else
            clave.DeleteValue("PilotoPC", throwOnMissingValue: false);
    }

    /// <summary>Icono Piloto-PC: timón ámbar + cursor hueso sobre fondo abismo, centrado exacto.</summary>
    internal static Icon CrearIcono()
    {
        const int lado = 32;
        using var bmp = new Bitmap(lado, lado);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.Transparent);
            using var fondo = new SolidBrush(Color.FromArgb(0x0B, 0x0D, 0x10));
            using var camino = new GraphicsPath();
            camino.AddEllipse(1, 1, lado - 2, lado - 2);
            g.FillPath(fondo, camino);
            using var pluma = new Pen(Color.FromArgb(0xFF, 0xB2, 0x24), 2.6f);
            float c = lado / 2f, r = lado * 0.30f;
            // Radios del timón y aro, centrados por construcción en (c,c).
            g.DrawLine(pluma, c, c, c - r, c);
            g.DrawLine(pluma, c, c, c + r, c);
            g.DrawLine(pluma, c, c, c, c + r);
            g.DrawEllipse(pluma, c - r, c - r, r * 2, r * 2);
            using var nucleo = new SolidBrush(Color.FromArgb(0xFF, 0xB2, 0x24));
            g.FillEllipse(nucleo, c - 2.8f, c - 2.8f, 5.6f, 5.6f);
            using var cursor = new SolidBrush(Color.FromArgb(0xEC, 0xE9, 0xE2));
            g.FillPolygon(cursor, new[]
            {
                new PointF(lado * 0.60f, lado * 0.585f), new PointF(lado * 0.80f, lado * 0.76f),
                new PointF(lado * 0.715f, lado * 0.765f), new PointF(lado * 0.745f, lado * 0.855f),
                new PointF(lado * 0.685f, lado * 0.88f), new PointF(lado * 0.655f, lado * 0.795f),
                new PointF(lado * 0.585f, lado * 0.845f),
            });
        }
        var handle = bmp.GetHicon();
        using var temporal = Icon.FromHandle(handle);
        return (Icon)temporal.Clone();
    }
}

internal sealed class Bandeja : IDisposable
{
    private readonly MotorServidor _motor;
    private readonly NotifyIcon _icono;
    private readonly ToolStripMenuItem _itemCodigo;
    private readonly ToolStripMenuItem _itemArranque;

    public Bandeja(MotorServidor motor)
    {
        _motor = motor;
        _itemCodigo = new ToolStripMenuItem("Código de emparejamiento: ------");
        _itemCodigo.Click += (_, _) => CopiarCodigo();
        var itemNuevo = new ToolStripMenuItem("Generar código nuevo");
        itemNuevo.Click += (_, _) =>
        {
            _motor.Emparejamiento.NuevoCodigo();
            RefrescarMenu();
            MostrarCodigo("Código nuevo listo");
        };
        var itemManager = new ToolStripMenuItem("Abrir manager");
        itemManager.Click += (_, _) => AbrirManager();
        _itemArranque = new ToolStripMenuItem("Arrancar con mi sesión")
        {
            CheckOnClick = true,
            Checked = _motor.Almacen.Ajustes.ArranqueConSesion
        };
        _itemArranque.Click += (_, _) =>
        {
            _motor.Almacen.Ajustes.ArranqueConSesion = _itemArranque.Checked;
            _motor.Almacen.Guardar();
            Program.AplicarArranqueConSesion(_itemArranque.Checked);
        };
        var itemSalir = new ToolStripMenuItem("Salir");
        itemSalir.Click += (_, _) => Application.Exit();

        var menu = new ContextMenuStrip();
        menu.Items.Add(_itemCodigo);
        menu.Items.Add(itemNuevo);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(itemManager);
        menu.Items.Add(_itemArranque);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(itemSalir);
        menu.Opening += (_, _) => RefrescarMenu();

        _icono = new NotifyIcon
        {
            Icon = Program.CrearIcono(),
            Text = "Piloto-PC",
            Visible = true,
            ContextMenuStrip = menu
        };
        _icono.DoubleClick += (_, _) => AbrirManager();
        _icono.BalloonTipClicked += (_, _) => AbrirManager();
        RefrescarMenu();
        MostrarCodigo("Piloto-PC está encendido");
    }

    private void RefrescarMenu()
    {
        _itemCodigo.Text = $"Código de emparejamiento: {_motor.Emparejamiento.CodigoVigente()} (toca para copiar)";
        _itemArranque.Checked = _motor.Almacen.Ajustes.ArranqueConSesion;
    }

    private void MostrarCodigo(string titulo)
    {
        _icono.ShowBalloonTip(6000, titulo,
            $"Empareja tu teléfono con el código {_motor.Emparejamiento.CodigoVigente()}. " +
            "Toca aquí para abrir el manager.", ToolTipIcon.Info);
    }

    private void CopiarCodigo()
    {
        try { Clipboard.SetText(_motor.Emparejamiento.CodigoVigente()); } catch { }
        MostrarCodigo("Código copiado");
    }

    public void AbrirManager()
    {
        try
        {
            Process.Start(new ProcessStartInfo($"http://127.0.0.1:{_motor.Puertos.Manager}/")
            {
                UseShellExecute = true
            });
        }
        catch { }
    }

    public void Dispose()
    {
        _icono.Visible = false;
        _icono.Dispose();
    }
}
