package com.ericksproductions.nexaremote;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Piloto-PC: shell con navegación inferior (Inicio, Mandos, Trackpad,
 * Teclado, Extras), conexión/emparejamiento, catálogo con buscador y
 * favoritos, render de mandos declarativos y pantalla de extras.
 * Las pantallas nativas viven en PantallasNativas.
 */
public class MainActivity extends Activity {
    public static final String ACCION_ABRIR_MANDO =
            "com.ericksproductions.nexaremote.ABRIR_MANDO";
    private static final int COD_ARCHIVO = 41;
    private static final int COD_VOZ = 42;

    interface ReceptorFrames { void frame(Map<String, Object> mensaje); }
    interface ReceptorArchivo { void elegido(Uri uri); }

    static final class Entrada {
        final String titulo;
        View vista;
        Runnable alSalir;
        Entrada(String titulo, View vista, Runnable alSalir) {
            this.titulo = titulo; this.vista = vista; this.alSalir = alSalir;
        }
    }

    private Cliente cliente;
    private Prefs prefs;
    private FrameLayout contenido;
    private TextView tituloCabecera;
    private TextView chipEstado;
    private View puntoEstado;
    private LinearLayout barraNav;
    private View vistaCabecera;
    private Runnable reconstruirAlGirar;
    private final List<Entrada> pila = new ArrayList<Entrada>();
    private List<Map<String, Object>> catalogo = new ArrayList<Map<String, Object>>();
    private boolean catalogoServidorPedido;
    private ReceptorFrames receptorFrames;
    private ReceptorArchivo receptorArchivo;
    private TextView estadoInicio;
    private SpeechRecognizer reconocedor;
    private boolean desconexionManual;
    /** Si no es null, el botón atrás lo ejecuta (salir de pantalla completa). */
    public Runnable alAtras;

    public Cliente cliente() { return cliente; }
    public Prefs prefs() { return prefs; }
    public List<Map<String, Object>> catalogo() { return catalogo; }
    public void setReceptorFrames(ReceptorFrames r) { receptorFrames = r; }

    public void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    public void toastLargo(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        Tema.claro = prefs.temaClaro();
        cliente = Cliente.get(this);
        catalogo = Catalogo.mezclar(Catalogo.integrados(), Catalogo.desdeAssets(this));

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Tema.fondo());
        raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                return insets;
            }
        });

        vistaCabecera = cabecera();
        raiz.addView(vistaCabecera);
        contenido = new FrameLayout(this);
        contenido.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        raiz.addView(contenido);
        barraNav = barraNavegacion();
        raiz.addView(barraNav);
        setContentView(raiz);

        getWindow().setStatusBarColor(Tema.fondo());
        getWindow().setNavigationBarColor(Tema.fondo());

        cliente.agregarEscucha(escucha);
        mostrarRaiz("Inicio", pantallaInicio());
        manejarIntent(getIntent());
        if (prefs.emparejado() && !cliente.conectado()) {
            cliente.conectarGuardado(null);
        }
        PausaLlamada.registrar(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Al volver a la app, reconectar solos con el emparejamiento
        // guardado (hello), salvo desconexión pedida a mano.
        if (prefs != null && cliente != null && prefs.emparejado()
                && !cliente.conectado() && !desconexionManual) {
            cliente.conectarGuardado(null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        manejarIntent(intent);
    }

    @Override
    protected void onDestroy() {
        cliente.quitarEscucha(escucha);
        if (reconocedor != null) reconocedor.destroy();
        super.onDestroy();
    }

    private final Cliente.Escucha escucha = new Cliente.Escucha() {
        public void estado(String texto, boolean conectado) {
            actualizarChip(texto, conectado);
            if (estadoInicio != null) estadoInicio.setText(texto);
            if (conectado && !catalogoServidorPedido) pedirCatalogoServidor(false);
        }

        public void frame(Map<String, Object> mensaje) {
            if (receptorFrames != null && "frame".equals(Json.texto(mensaje, "type")))
                receptorFrames.frame(mensaje);
        }
    };

    private void manejarIntent(Intent intent) {
        if (intent == null) return;
        String mando = intent.getStringExtra("mando");
        if (mando != null && !mando.isEmpty()) {
            abrirMandoId(mando);
            return;
        }
        String rapida = intent.getStringExtra("accion_rapida");
        if (rapida != null) Acciones.rapida(this, rapida);
    }

    // ---------- Shell ----------

    private View cabecera() {
        LinearLayout c = Tema.fila(this);
        c.setPadding(Tema.dp(this, 16), Tema.dp(this, 12), Tema.dp(this, 12), Tema.dp(this, 8));
        Iconos.Vista logo = new Iconos.Vista(this, "core", Tema.AMBAR);
        int tam = Tema.dp(this, 34);
        logo.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        c.addView(logo);

        LinearLayout textos = new LinearLayout(this);
        textos.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Tema.dp(this, 10);
        textos.setLayoutParams(lp);
        tituloCabecera = Tema.texto(this, "Piloto-PC", 20, Tema.texto(), true);
        textos.addView(tituloCabecera);
        LinearLayout filaEstado = Tema.fila(this);
        puntoEstado = new View(this);
        int pd = Tema.dp(this, 9);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(pd, pd);
        plp.rightMargin = Tema.dp(this, 6);
        puntoEstado.setLayoutParams(plp);
        puntoEstado.setBackground(Tema.redondo(Tema.ROJO, 5, this));
        filaEstado.addView(puntoEstado);
        chipEstado = Tema.texto(this, cliente.estadoTexto(), 12.5f, Tema.humo(), false);
        filaEstado.addView(chipEstado);
        textos.addView(filaEstado);
        c.addView(textos);

        LinearLayout tema = Tema.botonIcono(this, "sun", null, false, new View.OnClickListener() {
            public void onClick(View v) {
                prefs.temaClaro(!prefs.temaClaro());
                recreate();
            }
        });
        tema.setContentDescription("Cambiar tema claro u oscuro");
        c.addView(tema);
        return c;
    }

    private void actualizarChip(String texto, boolean conectado) {
        if (chipEstado != null) chipEstado.setText(texto);
        if (puntoEstado != null)
            puntoEstado.setBackground(Tema.redondo(conectado ? Tema.VERDE : Tema.ROJO, 5, this));
    }

    private LinearLayout barraNavegacion() {
        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setBackgroundColor(Tema.superficie());
        barra.setPadding(Tema.dp(this, 6), Tema.dp(this, 6), Tema.dp(this, 6), Tema.dp(this, 8));
        final String[][] items = {
                {"home", "Inicio"}, {"grid", "Mandos"}, {"mouse", "Trackpad"},
                {"keyboard", "Teclado"}, {"sliders", "Extras"}};
        for (int i = 0; i < items.length; i++) {
            final int indice = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Tema.dp(this, 6), 0, Tema.dp(this, 4));
            item.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Iconos.Vista iv = new Iconos.Vista(this, items[i][0], Tema.humo());
            int tam = Tema.dp(this, 26);
            iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
            item.addView(iv);
            TextView t = Tema.texto(this, items[i][1], 11.5f, Tema.humo(), false);
            t.setGravity(Gravity.CENTER);
            item.addView(t);
            item.setTag(items[i][1]);
            item.setClickable(true);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Tema.vibrar(MainActivity.this);
                    switch (indice) {
                        case 0: mostrarRaiz("Inicio", pantallaInicio()); break;
                        case 1: mostrarRaiz("Mandos", pantallaCatalogo()); break;
                        case 2: mostrarRaiz("Trackpad", PantallasNativas.trackpad(MainActivity.this)); break;
                        case 3: mostrarRaiz("Teclado", PantallasNativas.teclado(MainActivity.this)); break;
                        default: mostrarRaiz("Extras", pantallaExtras()); break;
                    }
                }
            });
            barra.addView(item);
        }
        return barra;
    }

    private void marcarNav(String titulo) {
        if (barraNav == null) return;
        for (int i = 0; i < barraNav.getChildCount(); i++) {
            View item = barraNav.getChildAt(i);
            boolean activo = titulo.equals(item.getTag());
            if (item instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) item;
                for (int j = 0; j < ll.getChildCount(); j++) {
                    View hijo = ll.getChildAt(j);
                    String icono = new String[]{"home", "grid", "mouse", "keyboard", "sliders"}[i];
                    if (hijo instanceof Iconos.Vista)
                        ((Iconos.Vista) hijo).setIcono(icono, activo ? Tema.AMBAR : Tema.humo());
                    if (hijo instanceof TextView)
                        ((TextView) hijo).setTextColor(activo ? Tema.AMBAR : Tema.humo());
                }
            }
        }
    }

    public void mostrarRaiz(String titulo, View vista) {
        reconstruirAlGirar = null;
        modoCompacto(false);
        for (Entrada e : pila) if (e.alSalir != null) e.alSalir.run();
        pila.clear();
        pila.add(new Entrada(titulo, vista, null));
        pintar();
    }

    public void irA(String titulo, View vista) { irA(titulo, vista, null); }

    public void irA(String titulo, View vista, Runnable alSalir) {
        reconstruirAlGirar = null;
        pila.add(new Entrada(titulo, vista, alSalir));
        pintar();
    }

    private void pintar() {
        Entrada actual = pila.get(pila.size() - 1);
        contenido.removeAllViews();
        if (actual.vista.getParent() != null)
            ((ViewGroup) actual.vista.getParent()).removeView(actual.vista);
        contenido.addView(actual.vista);
        tituloCabecera.setText(pila.size() == 1 ? "Piloto-PC" : actual.titulo);
        marcarNav(pila.get(0).titulo);
        actualizarChip(cliente.estadoTexto(), cliente.conectado());
    }

    /**
     * Shell compacto para vistas que deben ocupar la pantalla en
     * apaisado (teclado de PC, ratón + teclado): sin header grande ni
     * barra inferior comiendo espacio. Se restaura al salir.
     */
    public void modoCompacto(boolean compacto) {
        if (vistaCabecera != null)
            vistaCabecera.setVisibility(compacto ? View.GONE : View.VISIBLE);
        if (barraNav != null)
            barraNav.setVisibility(compacto ? View.GONE : View.VISIBLE);
    }

    /**
     * La vista actual se reconstruye al girar el teléfono. Sin esto, el
     * teclado extendido construido en vertical quedaba ocupando media
     * pantalla en horizontal (captura de Erick, 2026-12-22): la
     * actividad declara configChanges y no se recrea sola.
     */
    public void registrarReconstruccion(Runnable r) { reconstruirAlGirar = r; }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration nueva) {
        super.onConfigurationChanged(nueva);
        if (reconstruirAlGirar != null) reconstruirAlGirar.run();
    }

    /** Sustituye la vista actual por otra (reconstrucción al girar). */
    public void reemplazarActual(View vista, Runnable alSalir) {
        if (pila.isEmpty()) return;
        Entrada actual = pila.get(pila.size() - 1);
        actual.vista = vista;
        actual.alSalir = alSalir;
        pintar();
    }

    private android.widget.FrameLayout capaCompleta;

    /**
     * Pantalla completa de verdad: la vista y su barra de controles van
     * en una capa sobre TODA la ventana (sin header de la app, sin barra
     * inferior, sin tarjetas ni márgenes): solo la PC en vivo llenando
     * el teléfono.
     */
    public void entrarCompleta(View vista, View... capas) {
        salirCompleta();
        capaCompleta = new android.widget.FrameLayout(this);
        capaCompleta.setBackgroundColor(0xFF000000);
        if (vista.getParent() != null)
            ((ViewGroup) vista.getParent()).removeView(vista);
        capaCompleta.addView(vista, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        for (View capa : capas) {
            if (capa.getParent() != null)
                ((ViewGroup) capa.getParent()).removeView(capa);
            capaCompleta.addView(capa);
        }
        android.widget.FrameLayout decor = (android.widget.FrameLayout)
                getWindow().getDecorView();
        decor.addView(capaCompleta, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        ocultarBarrasSistema();
    }

    public void salirCompleta() {
        if (capaCompleta == null) return;
        if (capaCompleta.getParent() != null)
            ((ViewGroup) capaCompleta.getParent()).removeView(capaCompleta);
        capaCompleta.removeAllViews();
        capaCompleta = null;
        mostrarBarrasSistema();
    }

    /** Modo inmersivo para la pantalla completa de la vista Pantalla. */
    public void ocultarBarrasSistema() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c =
                    getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(android.view.WindowInsetsController
                        .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(android.view.WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    public void mostrarBarrasSistema() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c =
                    getWindow().getInsetsController();
            if (c != null) c.show(android.view.WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    public void onBackPressed() {
        if (alAtras != null) {
            Runnable r = alAtras;
            alAtras = null;
            r.run();
        } else if (pila.size() > 1) {
            reconstruirAlGirar = null;
            Entrada fuera = pila.remove(pila.size() - 1);
            if (fuera.alSalir != null) fuera.alSalir.run();
            pintar();
        } else {
            super.onBackPressed();
        }
    }

    public ScrollView scroll(LinearLayout contenidoInterno) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        contenidoInterno.setPadding(Tema.dp(this, 16), Tema.dp(this, 8),
                Tema.dp(this, 16), Tema.dp(this, 24));
        s.addView(contenidoInterno);
        return s;
    }

    public LinearLayout columna() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    public AlertDialog.Builder crearDialogo() {
        return new AlertDialog.Builder(this, Tema.claro
                ? android.R.style.Theme_Material_Light_Dialog_Alert
                : android.R.style.Theme_Material_Dialog_Alert);
    }

    /**
     * Diálogo propio Nexa: negro profundo + ámbar #FFB224, icono vectorial
     * propio centrado de trazo grueso. Nada del AlertDialog nativo
     * gris/turquesa (defecto visual en captura real, 2026-12-22).
     * accionPositiva devuelve true si el diálogo debe cerrarse.
     */
    public interface AccionDialogo { boolean ejecutar(); }

    public Dialog dialogoNexa(String icono, String titulo, View contenido,
                              String textoPositivo, final AccionDialogo positiva) {
        final Dialog dialogo = new Dialog(this);
        dialogo.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout caja = columna();
        caja.setBackground(Tema.tarjetaFondo(this, true));
        caja.setPadding(Tema.dp(this, 20), Tema.dp(this, 18),
                Tema.dp(this, 20), Tema.dp(this, 16));
        LinearLayout cabecera = Tema.fila(this);
        cabecera.setGravity(Gravity.CENTER_VERTICAL);
        Iconos.Vista iv = new Iconos.Vista(this, icono, Tema.AMBAR);
        int tam = Tema.dp(this, 30);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        cabecera.addView(iv);
        TextView t = Tema.texto(this, titulo, 19, Tema.texto(), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(this, 12);
        t.setLayoutParams(tlp);
        cabecera.addView(t);
        caja.addView(cabecera);
        caja.addView(Tema.espacio(this, 14));
        caja.addView(contenido);
        caja.addView(Tema.espacio(this, 18));
        LinearLayout botones = Tema.fila(this);
        View cancelar = Tema.boton(this, "Cancelar", false, new View.OnClickListener() {
            public void onClick(View v) { dialogo.dismiss(); }
        });
        cancelar.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        botones.addView(cancelar);
        View aceptar = Tema.boton(this, textoPositivo, true, new View.OnClickListener() {
            public void onClick(View v) {
                if (positiva == null || positiva.ejecutar()) dialogo.dismiss();
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp.leftMargin = Tema.dp(this, 10);
        aceptar.setLayoutParams(alp);
        botones.addView(aceptar);
        caja.addView(botones);
        dialogo.setContentView(caja);
        Window ventana = dialogo.getWindow();
        if (ventana != null) {
            ventana.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            ventana.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialogo.show();
        return dialogo;
    }

    public void confirmar(String titulo, String mensaje, final Runnable si) {
        dialogoNexa("screen", titulo,
                Tema.texto(this, mensaje, 14.5f, Tema.humo(), false),
                "Sí", new AccionDialogo() {
                    public boolean ejecutar() { si.run(); return true; }
                });
    }

    public void pedirTexto(String titulo, String inicial, final ReceptorTexto receptor) {
        final EditText campo = Tema.campo(this, titulo, false, false);
        campo.setText(inicial == null ? "" : inicial);
        campo.setSelection(campo.getText().length());
        dialogoNexa("keyboard", titulo, campo, "Aceptar", new AccionDialogo() {
            public boolean ejecutar() {
                receptor.texto(campo.getText().toString().trim());
                return true;
            }
        });
    }

    public interface ReceptorTexto { void texto(String texto); }

    public void pedirArchivo(ReceptorArchivo receptor) {
        receptorArchivo = receptor;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, COD_ARCHIVO);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == COD_ARCHIVO && resultCode == RESULT_OK && data != null
                && receptorArchivo != null) {
            receptorArchivo.elegido(data.getData());
        }
        if (requestCode == COD_VOZ && resultCode == RESULT_OK && data != null) {
            ArrayList<String> textos = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (textos != null && !textos.isEmpty()) procesarVoz(textos.get(0));
        }
    }

    // ---------- Inicio: conexión ----------

    private View pantallaInicio() {
        LinearLayout col = columna();
        TextView saludo = Tema.texto(this, "Tu PC, en tu mano", 26, Tema.texto(), true);
        col.addView(saludo);
        TextView sub = Tema.texto(this,
                "Controla la computadora desde el teléfono: ratón, teclado, pantalla, archivos y mandos para tus programas. Todo liberado, sin bloqueos.",
                14.5f, Tema.humo(), false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Tema.dp(this, 6);
        slp.bottomMargin = Tema.dp(this, 16);
        sub.setLayoutParams(slp);
        col.addView(sub);

        // Tarjeta de servidor guardado / estado
        LinearLayout tarjeta = Tema.tarjeta(this);
        LinearLayout filaTitulo = Tema.fila(this);
        Iconos.Vista iv = new Iconos.Vista(this, "screen", Tema.AMBAR);
        int tam = Tema.dp(this, 30);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        filaTitulo.addView(iv);
        LinearLayout textos = columna();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(this, 12);
        textos.setLayoutParams(tlp);
        String nombre = prefs.emparejado()
                ? (prefs.nombrePc().isEmpty() ? prefs.host() : prefs.nombrePc())
                : "Ninguna PC emparejada";
        textos.addView(Tema.texto(this, nombre, 18, Tema.texto(), true));
        estadoInicio = Tema.texto(this, cliente.estadoTexto(), 13.5f, Tema.humo(), false);
        textos.addView(estadoInicio);
        if (prefs.emparejado()) {
            textos.addView(Tema.texto(this, prefs.host() + ":" + prefs.puerto()
                    + (prefs.mac().isEmpty() ? "" : "  ·  " + prefs.mac()), 12.5f, Tema.humo(), false));
            if (!prefs.huella().isEmpty())
                textos.addView(Tema.texto(this, "Huella fijada: "
                        + prefs.huella().substring(0, Math.min(16, prefs.huella().length())) + "…",
                        12, Tema.humo(), false));
        }
        filaTitulo.addView(textos);
        tarjeta.addView(filaTitulo);
        tarjeta.addView(Tema.espacio(this, 12));

        LinearLayout botones = Tema.fila(this);
        if (prefs.emparejado()) {
            View conectar = Tema.boton(this, cliente.conectado() ? "Desconectar" : "Conectar", true,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            if (cliente.conectado()) {
                                desconexionManual = true;
                                cliente.desconectar();
                                mostrarRaiz("Inicio", pantallaInicio());
                            } else {
                                desconexionManual = false;
                                cliente.conectarGuardado(new Cliente.Resultado() {
                                    public void ok(Map<String, Object> d) {
                                        mostrarRaiz("Inicio", pantallaInicio());
                                    }
                                    public void error(String m) { toastLargo(m); }
                                });
                            }
                        }
                    });
            conectar.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            botones.addView(conectar);
            View despertar = Tema.boton(this, "Despertar", false, new View.OnClickListener() {
                public void onClick(View v) { Acciones.rapida(MainActivity.this, "wol"); }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            dlp.leftMargin = Tema.dp(this, 10);
            despertar.setLayoutParams(dlp);
            botones.addView(despertar);
        }
        tarjeta.addView(botones);
        if (prefs.emparejado()) {
            View olvidar = Tema.boton(this, "Olvidar emparejamiento", false,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            confirmar("Olvidar emparejamiento",
                                    "Se borran el token y la huella guardados. Tendrás que emparejar de nuevo con el código de la PC.",
                                    new Runnable() {
                                        public void run() {
                                            desconexionManual = true;
                                            cliente.desconectar();
                                            prefs.olvidar();
                                            catalogoServidorPedido = false;
                                            mostrarRaiz("Inicio", pantallaInicio());
                                        }
                                    });
                        }
                    });
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.topMargin = Tema.dp(this, 10);
            olvidar.setLayoutParams(olp);
            tarjeta.addView(olvidar);
        }
        col.addView(tarjeta);

        // Accesos directos
        col.addView(Tema.tituloSeccion(this, "Accesos directos"));
        LinearLayout fila1 = Tema.fila(this);
        fila1.addView(celdaAcceso("mouse", "Trackpad", new View.OnClickListener() {
            public void onClick(View v) { abrirMandoId("entrada-basica"); }
        }));
        fila1.addView(celdaAcceso("media", "Multimedia", new View.OnClickListener() {
            public void onClick(View v) { abrirMandoId("multimedia"); }
        }));
        fila1.addView(celdaAcceso("screen", "Pantalla", new View.OnClickListener() {
            public void onClick(View v) { abrirMandoId("pantalla"); }
        }));
        fila1.addView(celdaAcceso("folder", "Archivos", new View.OnClickListener() {
            public void onClick(View v) { abrirMandoId("archivos"); }
        }));
        col.addView(fila1);

        // Descubrimiento
        col.addView(Tema.tituloSeccion(this, "Buscar mi PC en la red"));
        final LinearLayout resultados = columna();
        View buscar = Tema.boton(this, "Buscar en la red local", true, new View.OnClickListener() {
            public void onClick(final View v) {
                v.setEnabled(false);
                resultados.removeAllViews();
                resultados.addView(Tema.texto(MainActivity.this,
                        "Buscando… primero por descubrimiento y, si la red lo bloquea, "
                                + "escaneando tu red local. Asegúrate de estar en la misma red que la PC.",
                        14, Tema.humo(), false));
                cliente.descubrir(new Cliente.Descubrimiento() {
                    public void encontrado(Map<String, Object> servidor, final String ip) {
                        if (resultados.getChildCount() == 1
                                && resultados.getChildAt(0) instanceof TextView)
                            resultados.removeAllViews();
                        final int puerto = (int) Json.numero(servidor, "port", 19512);
                        final String nombrePc = Json.texto(servidor, "name", ip);
                        LinearLayout tarjetaPc = Tema.tarjeta(MainActivity.this);
                        tarjetaPc.addView(Tema.texto(MainActivity.this, nombrePc, 17, Tema.texto(), true));
                        String versionPc = Json.texto(servidor, "version", "");
                        tarjetaPc.addView(Tema.texto(MainActivity.this,
                                ip + ":" + puerto
                                        + (versionPc.isEmpty() ? "  ·  encontrada en tu red"
                                                : "  ·  versión " + versionPc),
                                13, Tema.humo(), false));
                        tarjetaPc.addView(Tema.espacio(MainActivity.this, 10));
                        boolean misma = prefs.emparejado() && ip.equals(prefs.host());
                        tarjetaPc.addView(Tema.boton(MainActivity.this,
                                misma ? "Conectar" : "Emparejar con código", true,
                                new View.OnClickListener() {
                                    public void onClick(View vv) {
                                        if (prefs.emparejado() && ip.equals(prefs.host())) {
                                            cliente.conectarGuardado(resultadoConexion());
                                        } else {
                                            dialogoEmparejar(ip, puerto, nombrePc);
                                        }
                                    }
                                }));
                        resultados.addView(tarjetaPc);
                    }

                    public void terminado(int total) {
                        v.setEnabled(true);
                        if (total == 0) {
                            resultados.removeAllViews();
                            resultados.addView(Tema.texto(MainActivity.this,
                                    "No apareció ninguna PC ni escaneando la red. Revisa que Piloto-PC esté abierto en la computadora, que estés en la misma red y prueba la conexión manual con su IP.",
                                    14, Tema.humo(), false));
                        }
                    }
                });
            }
        });
        col.addView(buscar);
        col.addView(Tema.espacio(this, 10));
        col.addView(resultados);

        // Conexión manual
        col.addView(Tema.tituloSeccion(this, "Conexión manual"));
        final EditText campoIp = Tema.campo(this, "IP de la PC, por ejemplo 192.168.1.50", false, false);
        campoIp.setText(prefs.host());
        col.addView(campoIp);
        col.addView(Tema.espacio(this, 10));
        final EditText campoPuerto = Tema.campo(this, "Puerto (19512)", true, false);
        campoPuerto.setText(String.valueOf(prefs.puerto()));
        col.addView(campoPuerto);
        col.addView(Tema.espacio(this, 10));
        LinearLayout filaManual = Tema.fila(this);
        View btnEmparejar = Tema.boton(this, "Emparejar con código", true, new View.OnClickListener() {
            public void onClick(View v) {
                String ip = campoIp.getText().toString().trim();
                if (ip.isEmpty()) { toast("Escribe la IP de la PC"); return; }
                dialogoEmparejar(ip, puertoDe(campoPuerto), ip);
            }
        });
        btnEmparejar.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaManual.addView(btnEmparejar);
        View btnConectar = Tema.boton(this, "Conectar", false, new View.OnClickListener() {
            public void onClick(View v) {
                String ip = campoIp.getText().toString().trim();
                if (ip.isEmpty()) { toast("Escribe la IP de la PC"); return; }
                if (!prefs.emparejado()) {
                    toastLargo("Primero empareja con el código de 6 dígitos que muestra la PC.");
                    return;
                }
                prefs.guardarServidor(ip, puertoDe(campoPuerto), null, null);
                cliente.conectarGuardado(resultadoConexion());
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Tema.dp(this, 10);
        btnConectar.setLayoutParams(clp);
        filaManual.addView(btnConectar);
        col.addView(filaManual);

        return scroll(col);
    }

    private int puertoDe(EditText campo) {
        try {
            int p = Integer.parseInt(campo.getText().toString().trim());
            return p > 0 && p < 65536 ? p : 19512;
        } catch (NumberFormatException e) {
            return 19512;
        }
    }

    private Cliente.Resultado resultadoConexion() {
        return new Cliente.Resultado() {
            public void ok(Map<String, Object> d) {
                toast("Conectado a " + prefs.nombrePc());
                // La notificación mantiene viva la conexión (servicio en
                // primer plano); sin permiso ColorOS puede matar el proceso.
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{
                            Manifest.permission.POST_NOTIFICATIONS}, 43);
                }
                mostrarRaiz("Inicio", pantallaInicio());
            }
            public void error(String m) { toastLargo(m); }
        };
    }

    private LinearLayout celdaAcceso(String icono, String etiqueta, View.OnClickListener click) {
        LinearLayout celda = Tema.botonIcono(this, icono, etiqueta, false, click);
        // Igual altura para las cuatro, pase lo que pase con la etiqueta.
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                Tema.dp(this, 104), 1f);
        lp.leftMargin = Tema.dp(this, 4);
        lp.rightMargin = Tema.dp(this, 4);
        celda.setLayoutParams(lp);
        return celda;
    }

    private void dialogoEmparejar(final String ip, final int puerto, String nombrePc) {
        LinearLayout caja = columna();
        caja.addView(Tema.texto(this,
                "Escribe el código de 6 dígitos que muestra Piloto-PC en " + nombrePc
                        + " (" + ip + "). Caduca a los 5 minutos.",
                14, Tema.humo(), false));
        caja.addView(Tema.espacio(this, 12));
        final EditText codigo = Tema.campo(this, "Código de 6 dígitos", true, false);
        caja.addView(codigo);
        caja.addView(Tema.espacio(this, 10));
        final EditText contrasena = Tema.campo(this, "Contraseña (solo si la PC la pide)", false, true);
        caja.addView(contrasena);
        dialogoNexa("wifi", "Emparejar", caja, "Emparejar", new AccionDialogo() {
            public boolean ejecutar() {
                String cod = codigo.getText().toString().trim();
                if (cod.length() != 6) {
                    toast("El código tiene 6 dígitos");
                    return false; // el diálogo se queda abierto para corregirlo
                }
                desconexionManual = false;
                cliente.emparejar(ip, puerto, cod,
                        contrasena.getText().toString(), resultadoConexion());
                return true;
            }
        });
    }

    // ---------- Catálogo ----------

    private void pedirCatalogoServidor(final boolean avisar) {
        catalogoServidorPedido = true;
        cliente.accion("catalog.list", null, new Cliente.Resultado() {
            public void ok(Map<String, Object> datos) {
                List<Map<String, Object>> delServidor = Catalogo.extraer(datos);
                if (delServidor.isEmpty() && datos.get("data") != null)
                    delServidor = Catalogo.extraer(datos.get("data"));
                catalogo = Catalogo.mezclar(Catalogo.integrados(),
                        Catalogo.desdeAssets(MainActivity.this), delServidor);
                if (avisar) toast("Catálogo actualizado: " + catalogo.size() + " mandos");
                if (!pila.isEmpty() && "Mandos".equals(pila.get(pila.size() - 1).titulo)
                        && pila.size() == 1) {
                    mostrarRaiz("Mandos", pantallaCatalogo());
                }
            }

            public void error(String mensaje) {
                if (avisar) toastLargo(mensaje);
            }
        });
    }

    private View pantallaCatalogo() {
        LinearLayout col = columna();
        final EditText buscador = Tema.campo(this, "Busca un mando…", false, false);
        col.addView(buscador);
        col.addView(Tema.espacio(this, 12));

        final List<String> categorias = new ArrayList<String>();
        categorias.add("Todos");
        categorias.add("Favoritos");
        for (Map<String, Object> m : catalogo) {
            String cat = Json.texto(m, "category", "Otros");
            if (!categorias.contains(cat)) categorias.add(cat);
        }
        final String[] categoriaActiva = {"Todos"};

        HorizontalScrollView scrollChips = new HorizontalScrollView(this);
        scrollChips.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = Tema.fila(this);
        scrollChips.addView(chips);
        col.addView(scrollChips);
        col.addView(Tema.espacio(this, 12));

        final LinearLayout lista = columna();
        col.addView(lista);

        final Runnable[] reconstruir = new Runnable[1];
        reconstruir[0] = new Runnable() {
            public void run() {
                // Chips
                chips.removeAllViews();
                for (final String cat : categorias) {
                    boolean activa = cat.equals(categoriaActiva[0]);
                    TextView chip = Tema.texto(MainActivity.this, cat, 13.5f,
                            activa ? Tema.SOBRE_AMBAR : Tema.texto(), activa);
                    chip.setPadding(Tema.dp(MainActivity.this, 14), Tema.dp(MainActivity.this, 8),
                            Tema.dp(MainActivity.this, 14), Tema.dp(MainActivity.this, 8));
                    chip.setBackground(Tema.conRipple(MainActivity.this,
                            activa ? Tema.AMBAR : Tema.tarjeta(), 20));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.rightMargin = Tema.dp(MainActivity.this, 8);
                    chip.setLayoutParams(lp);
                    chip.setClickable(true);
                    chip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            categoriaActiva[0] = cat;
                            reconstruir[0].run();
                        }
                    });
                    chips.addView(chip);
                }
                // Lista
                lista.removeAllViews();
                String filtro = buscador.getText().toString().trim().toLowerCase(Locale.ROOT);
                int mostrados = 0;
                for (final Map<String, Object> mando : catalogo) {
                    String id = Json.texto(mando, "id", "");
                    String nombre = Json.texto(mando, "name", id);
                    String cat = Json.texto(mando, "category", "Otros");
                    if ("Favoritos".equals(categoriaActiva[0]) && !prefs.esFavorito(id)) continue;
                    if (!"Todos".equals(categoriaActiva[0])
                            && !"Favoritos".equals(categoriaActiva[0])
                            && !cat.equals(categoriaActiva[0])) continue;
                    if (!filtro.isEmpty()
                            && !nombre.toLowerCase(Locale.ROOT).contains(filtro)
                            && !cat.toLowerCase(Locale.ROOT).contains(filtro)) continue;
                    mostrados++;
                    lista.addView(filaMando(mando, reconstruir[0]));
                }
                if (mostrados == 0) {
                    lista.addView(Tema.texto(MainActivity.this,
                            "Favoritos".equals(categoriaActiva[0])
                                    ? "Todavía no tienes favoritos. Toca la estrella de un mando para fijarlo aquí."
                                    : "Ningún mando coincide con tu búsqueda.",
                            14.5f, Tema.humo(), false));
                }
            }
        };
        buscador.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { reconstruir[0].run(); }
            public void afterTextChanged(Editable s) {}
        });
        reconstruir[0].run();

        col.addView(Tema.espacio(this, 6));
        col.addView(Tema.boton(this, "Actualizar catálogo desde la PC", false,
                new View.OnClickListener() {
                    public void onClick(View v) { pedirCatalogoServidor(true); }
                }));
        return scroll(col);
    }

    private View filaMando(final Map<String, Object> mando, final Runnable reconstruir) {
        final String id = Json.texto(mando, "id", "");
        LinearLayout fila = Tema.fila(this);
        fila.setBackground(Tema.tarjetaFondo(this, false));
        fila.setPadding(Tema.dp(this, 14), Tema.dp(this, 12), Tema.dp(this, 8), Tema.dp(this, 12));
        fila.setElevation(Tema.dp(this, 2));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.bottomMargin = Tema.dp(this, 10);
        fila.setLayoutParams(flp);
        fila.setClickable(true);
        fila.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Tema.vibrar(MainActivity.this);
                abrirMando(mando);
            }
        });

        LinearLayout cajaIcono = new LinearLayout(this);
        cajaIcono.setGravity(Gravity.CENTER);
        cajaIcono.setBackground(Tema.redondo(Tema.tarjeta2(), 14, this));
        int caja = Tema.dp(this, 52);
        cajaIcono.setLayoutParams(new LinearLayout.LayoutParams(caja, caja));
        Iconos.Vista iv = new Iconos.Vista(this, Json.texto(mando, "icon", "grid"), Tema.AMBAR);
        int tam = Tema.dp(this, 30);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        cajaIcono.addView(iv);
        fila.addView(cajaIcono);

        LinearLayout textos = columna();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(this, 14);
        textos.setLayoutParams(tlp);
        textos.addView(Tema.texto(this, Json.texto(mando, "name", id), 16.5f, Tema.texto(), true));
        String descripcion = Json.texto(mando, "description", "");
        if (!descripcion.isEmpty())
            textos.addView(Tema.texto(this, descripcion, 13, Tema.humo(), false));
        textos.addView(Tema.texto(this, Json.texto(mando, "category", "Otros"),
                11.5f, Tema.AMBAR, true));
        fila.addView(textos);

        final boolean favorito = prefs.esFavorito(id);
        LinearLayout estrella = Tema.botonIcono(this, "star", null, favorito,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        prefs.alternarFavorito(id);
                        Tema.vibrar(MainActivity.this);
                        if (reconstruir != null) reconstruir.run();
                    }
                });
        estrella.setContentDescription(favorito ? "Quitar de favoritos" : "Añadir a favoritos");
        fila.addView(estrella);
        return fila;
    }

    public void abrirMandoId(String id) {
        for (Map<String, Object> mando : catalogo) {
            if (id.equals(Json.texto(mando, "id"))) {
                abrirMando(mando);
                return;
            }
        }
        // Id desconocido (URI/atajo): si es nativo conocido se abre igual.
        Map<String, Object> improvisado = Json.mapa("id", id, "name", id,
                "category", "Otros", "icon", "grid");
        abrirMando(improvisado);
    }

    public void abrirMando(Map<String, Object> mando) {
        String id = Json.texto(mando, "id", "");
        String nombre = Json.texto(mando, "name", id);
        switch (id.toLowerCase(Locale.ROOT)) {
            case "entrada-basica": case "trackpad": case "basic-input":
                irA(nombre, PantallasNativas.trackpad(this)); return;
            case "teclado": case "keyboard":
                irA(nombre, PantallasNativas.teclado(this)); return;
            case "teclado-extendido": case "extended-keyboard": {
                PantallasNativas.VistaConSalida ext =
                        PantallasNativas.tecladoExtendido(this);
                irA(nombre, ext.vista, ext.alSalir); return;
            }
            case "raton-teclado": case "mouse-keyboard": {
                PantallasNativas.VistaConSalida comb =
                        PantallasNativas.ratonTeclado(this);
                irA(nombre, comb.vista, comb.alSalir); return;
            }
            case "enviar-texto": case "send-text":
                irA(nombre, PantallasNativas.teclado(this)); return;
            case "pantalla": case "screen":
                PantallasNativas.PantallaEnVivo p = PantallasNativas.pantalla(this);
                irA(nombre, p.vista, p.alSalir); return;
            case "archivos": case "files": case "file-manager":
                irA(nombre, PantallasNativas.archivos(this)); return;
            case "administrador-tareas": case "task-manager": case "procesos":
                irA(nombre, PantallasNativas.sistema(this, "Procesos")); return;
            case "ventanas": case "windows":
                irA(nombre, PantallasNativas.sistema(this, "Ventanas")); return;
            case "rendimiento": case "performance":
                irA(nombre, PantallasNativas.sistema(this, "Rendimiento")); return;
            case "portapapeles": case "clipboard":
                irA(nombre, PantallasNativas.sistema(this, "Portapapeles")); return;
            case "comando": case "command":
                irA(nombre, PantallasNativas.sistema(this, "Comando")); return;
            case "lanzador": case "launcher":
                irA(nombre, PantallasNativas.lanzador(this)); return;
            default:
                irA(nombre, pantallaMandoDeclarativo(mando));
        }
    }

    // ---------- Mando declarativo ----------

    private View pantallaMandoDeclarativo(final Map<String, Object> mando) {
        LinearLayout col = columna();
        String descripcion = Json.texto(mando, "description", "");
        if (!descripcion.isEmpty()) {
            TextView d = Tema.texto(this, descripcion, 14.5f, Tema.humo(), false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Tema.dp(this, 14);
            d.setLayoutParams(lp);
            col.addView(d);
        }
        List<Object> layout = Json.lista(mando, "layout");
        if (layout.isEmpty()) {
            col.addView(Tema.texto(this,
                    "Este mando no trae botones en su definición. Actualiza el catálogo desde la PC.",
                    14.5f, Tema.humo(), false));
            return scroll(col);
        }
        for (Object filaObj : layout) {
            Map<String, Object> filaMapa = Json.comoMapa(filaObj);
            if (filaMapa == null) continue;
            List<Object> celdas = Json.lista(filaMapa, "row");
            if (celdas.isEmpty() && filaMapa.containsKey("label")) {
                celdas = new ArrayList<Object>();
                celdas.add(filaMapa);
            }
            LinearLayout fila = Tema.fila(this);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.bottomMargin = Tema.dp(this, 10);
            fila.setLayoutParams(flp);
            for (Object celdaObj : celdas) {
                Map<String, Object> celda = Json.comoMapa(celdaObj);
                if (celda == null) continue;
                View vista = celdaDeclarativa(celda);
                float span = (float) Json.numero(celda, "span", 1);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Math.max(0.5f, span));
                lp.leftMargin = Tema.dp(this, 4);
                lp.rightMargin = Tema.dp(this, 4);
                vista.setLayoutParams(lp);
                fila.addView(vista);
            }
            col.addView(fila);
        }
        return scroll(col);
    }

    private View celdaDeclarativa(final Map<String, Object> celda) {
        String etiqueta = Json.texto(celda, "label", "");
        Map<String, Object> slider = Json.sub(celda, "slider");
        if (slider != null) return celdaSlider(etiqueta, slider);
        final Map<String, Object> accion = Json.sub(celda, "action");
        String icono = Json.texto(celda, "icon", null);
        if (accion == null) {
            TextView t = Tema.texto(this, etiqueta, 15, Tema.humo(), true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Tema.dp(this, 8), Tema.dp(this, 14), Tema.dp(this, 8), Tema.dp(this, 14));
            return t;
        }
        LinearLayout boton = Tema.botonIcono(this,
                icono == null ? "dot" : icono, etiqueta, false, new View.OnClickListener() {
                    public void onClick(View v) { ejecutarDeclarativa(accion); }
                });
        boton.setMinimumHeight(Tema.dp(this, 76));
        return boton;
    }

    private void ejecutarDeclarativa(final Map<String, Object> accion) {
        String tipo = Json.texto(accion, "type", "");
        if ("server".equals(tipo)) {
            String servidor = Json.texto(accion, "action", "");
            if (servidor.equals("power.shutdown") || servidor.equals("power.restart")
                    || servidor.equals("power.logoff")) {
                String que = servidor.equals("power.shutdown") ? "apagar"
                        : servidor.equals("power.restart") ? "reiniciar" : "cerrar la sesión de";
                confirmar("¿Seguro?", "Vas a " + que + " la PC. Guarda tu trabajo antes.",
                        new Runnable() {
                            public void run() { Acciones.declarativa(MainActivity.this, accion); }
                        });
                return;
            }
        }
        Acciones.declarativa(this, accion);
    }

    private View celdaSlider(String etiqueta, final Map<String, Object> slider) {
        LinearLayout caja = columna();
        caja.setBackground(Tema.tarjetaFondo(this, false));
        caja.setPadding(Tema.dp(this, 16), Tema.dp(this, 12), Tema.dp(this, 16), Tema.dp(this, 12));
        final TextView titulo = Tema.texto(this, etiqueta, 14.5f, Tema.texto(), true);
        caja.addView(titulo);
        final int min = (int) Json.numero(slider, "min", 0);
        final int max = (int) Json.numero(slider, "max", 100);
        final SeekBar barra = new SeekBar(this);
        barra.setMax(Math.max(1, max - min));
        barra.setProgress((max - min) / 2);
        barra.setProgressTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        barra.setThumbTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        caja.addView(barra);
        final int[] ultimo = {min + barra.getProgress()};
        final Map<String, Object> accion = Json.sub(slider, "action");
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progreso, boolean delUsuario) {
                if (!delUsuario || accion == null) return;
                int valor = min + progreso;
                int delta = valor - ultimo[0];
                if (delta == 0) return;
                String tipo = Json.texto(accion, "type", "");
                if ("media".equals(tipo)) {
                    // Volumen por pasos: cada salto manda la tecla en su dirección.
                    String tecla = Json.texto(accion, "key", "volup");
                    if (delta < 0) tecla = tecla.equals("volup") ? "voldown" : tecla;
                    int pasos = Math.min(8, Math.abs(delta) / 5 + 1);
                    for (int i = 0; i < pasos; i++) {
                        cliente.accion("keyboard.key", Json.mapa("key", tecla), null);
                    }
                    ultimo[0] = valor;
                }
            }

            public void onStartTrackingTouch(SeekBar sb) {}

            public void onStopTrackingTouch(SeekBar sb) {
                if (accion == null) return;
                int valor = min + sb.getProgress();
                String tipo = Json.texto(accion, "type", "");
                if ("server".equals(tipo)) {
                    Map<String, Object> params = new java.util.LinkedHashMap<String, Object>();
                    Map<String, Object> base = Json.sub(accion, "params");
                    if (base != null) params.putAll(base);
                    params.put("value", valor);
                    cliente.accion(Json.texto(accion, "action", ""), params, null);
                    Tema.vibrar(MainActivity.this);
                } else if (!"media".equals(tipo)) {
                    Acciones.declarativa(MainActivity.this, accion);
                }
                ultimo[0] = valor;
            }
        });
        return caja;
    }

    // ---------- Extras ----------

    private View pantallaExtras() {
        LinearLayout col = columna();

        col.addView(Tema.tituloSeccion(this, "Apariencia y tacto"));
        LinearLayout tarjetaApariencia = Tema.tarjeta(this);
        tarjetaApariencia.addView(filaInterruptor("Tema claro",
                "Por defecto, oscuro ámbar de Nexa", prefs.temaClaro(),
                new Interruptor() {
                    public void cambio(boolean v) {
                        prefs.temaClaro(v);
                        recreate();
                    }
                }));
        tarjetaApariencia.addView(filaInterruptor("Vibración háptica",
                "Un toque corto al pulsar acciones", prefs.haptica(),
                new Interruptor() {
                    public void cambio(boolean v) { prefs.haptica(v); }
                }));
        tarjetaApariencia.addView(filaInterruptor("Pausar al recibir una llamada",
                "Manda reproducir/pausa cuando el teléfono suena", prefs.pausaLlamada(),
                new Interruptor() {
                    public void cambio(boolean v) {
                        prefs.pausaLlamada(v);
                        if (v && checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                                != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, 51);
                        }
                        PausaLlamada.registrar(MainActivity.this);
                    }
                }));
        col.addView(tarjetaApariencia);

        col.addView(Tema.tituloSeccion(this, "Trackpad"));
        LinearLayout tarjetaTrackpad = Tema.tarjeta(this);
        tarjetaTrackpad.addView(Tema.texto(this, "Sensibilidad del puntero", 15, Tema.texto(), true));
        SeekBar sensibilidad = new SeekBar(this);
        sensibilidad.setMax(30);
        sensibilidad.setProgress(Math.round((prefs.sensibilidad() - 0.5f) * 10));
        sensibilidad.setProgressTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        sensibilidad.setThumbTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        sensibilidad.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) prefs.sensibilidad(0.5f + p / 10f);
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        tarjetaTrackpad.addView(sensibilidad);
        tarjetaTrackpad.addView(filaInterruptor("Invertir scroll",
                "Dos dedos hacia arriba baja la página", prefs.scrollInvertido(),
                new Interruptor() {
                    public void cambio(boolean v) { prefs.scrollInvertido(v); }
                }));
        col.addView(tarjetaTrackpad);

        col.addView(Tema.tituloSeccion(this, "Acciones rápidas"));
        LinearLayout tarjetaRapidas = Tema.tarjeta(this);
        tarjetaRapidas.addView(filaInterruptor("Notificación de acciones rápidas",
                "Anterior, reproducir/pausa y siguiente sin abrir la app",
                prefs.notificacionActiva(), new Interruptor() {
                    public void cambio(boolean v) {
                        prefs.notificacionActiva(v);
                        if (v) {
                            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                                    Manifest.permission.POST_NOTIFICATIONS)
                                    != PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(new String[]{
                                        Manifest.permission.POST_NOTIFICATIONS}, 52);
                            }
                            AccionesService.arrancar(MainActivity.this);
                        } else {
                            AccionesService.detener(MainActivity.this);
                        }
                    }
                }));
        tarjetaRapidas.addView(Tema.espacio(this, 8));
        tarjetaRapidas.addView(Tema.texto(this,
                "Botón de ajustes rápidos (tile): ahora hace «"
                        + Acciones.etiquetaRapida(prefs.accionTile())
                        + "». Añádelo desde el panel de ajustes rápidos del teléfono.",
                13.5f, Tema.humo(), false));
        tarjetaRapidas.addView(Tema.espacio(this, 8));
        tarjetaRapidas.addView(Tema.boton(this, "Elegir acción del tile", false,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        elegirAccionRapida(new ReceptorTexto() {
                            public void texto(String clave) {
                                prefs.accionTile(clave);
                                toast("Tile: " + Acciones.etiquetaRapida(clave));
                                mostrarRaiz("Extras", pantallaExtras());
                            }
                        });
                    }
                }));
        tarjetaRapidas.addView(Tema.espacio(this, 10));
        tarjetaRapidas.addView(Tema.texto(this,
                "Widget: mantén pulsada la pantalla de inicio, añade el widget «Piloto-PC» y elige qué hace cada uno de sus 4 botones.",
                13.5f, Tema.humo(), false));
        tarjetaRapidas.addView(Tema.espacio(this, 10));
        tarjetaRapidas.addView(Tema.boton(this, "Mando flotante sobre otras apps", false,
                new View.OnClickListener() {
                    public void onClick(View v) { alternarOverlay(); }
                }));
        tarjetaRapidas.addView(Tema.espacio(this, 10));
        tarjetaRapidas.addView(Tema.boton(this, "Fijar atajo de un mando en inicio", false,
                new View.OnClickListener() {
                    public void onClick(View v) { elegirMandoParaAtajo(); }
                }));
        col.addView(tarjetaRapidas);

        col.addView(Tema.tituloSeccion(this, "Voz"));
        LinearLayout tarjetaVoz = Tema.tarjeta(this);
        tarjetaVoz.addView(Tema.texto(this,
                "Di el nombre de un mando para abrirlo («VLC», «pantalla») o una acción: «pausa», «siguiente», «sube el volumen», «bloquea la PC».",
                13.5f, Tema.humo(), false));
        tarjetaVoz.addView(Tema.espacio(this, 10));
        tarjetaVoz.addView(Tema.boton(this, "Hablar ahora", true, new View.OnClickListener() {
            public void onClick(View v) { escucharVoz(); }
        }));
        col.addView(tarjetaVoz);

        col.addView(Tema.tituloSeccion(this, "NFC e infrarrojos"));
        LinearLayout tarjetaNfc = Tema.tarjeta(this);
        tarjetaNfc.addView(Tema.texto(this,
                "Escribe una acción en una etiqueta NFC: al acercar el teléfono se ejecuta, con la app cerrada también.",
                13.5f, Tema.humo(), false));
        tarjetaNfc.addView(Tema.espacio(this, 10));
        tarjetaNfc.addView(Tema.boton(this, "Escribir etiqueta NFC", false,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        elegirAccionRapida(new ReceptorTexto() {
                            public void texto(String clave) {
                                Intent i = new Intent(MainActivity.this, NfcEscribirActivity.class);
                                i.putExtra("uri", UriAcciones.uriParaClave(clave));
                                i.putExtra("etiqueta", Acciones.etiquetaRapida(clave));
                                startActivity(i);
                            }
                        });
                    }
                }));
        tarjetaNfc.addView(Tema.espacio(this, 14));
        if (Infrarrojos.tieneEmisor(this)) {
            tarjetaNfc.addView(Tema.texto(this,
                    "Tu teléfono tiene emisor infrarrojo. Pega un código Pronto en hexadecimal y envíalo.",
                    13.5f, Tema.humo(), false));
            tarjetaNfc.addView(Tema.espacio(this, 10));
            final EditText pronto = Tema.campo(this, "0000 006D 0022 0002 …", false, false);
            pronto.setSingleLine(false);
            pronto.setMinLines(2);
            tarjetaNfc.addView(pronto);
            tarjetaNfc.addView(Tema.espacio(this, 10));
            tarjetaNfc.addView(Tema.boton(this, "Enviar código IR", false,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            String error = Infrarrojos.enviarPronto(
                                    MainActivity.this, pronto.getText().toString());
                            toastLargo(error == null ? "Código IR enviado" : error);
                        }
                    }));
        } else {
            tarjetaNfc.addView(Tema.texto(this,
                    "Este teléfono no tiene emisor infrarrojo, así que el envío IR no está disponible aquí.",
                    13.5f, Tema.humo(), false));
        }
        col.addView(tarjetaNfc);

        col.addView(Tema.tituloSeccion(this, "Wake on LAN"));
        LinearLayout tarjetaWol = Tema.tarjeta(this);
        tarjetaWol.addView(Tema.texto(this,
                "MAC de la PC para despertarla aunque esté dormida. Se rellena sola al emparejar.",
                13.5f, Tema.humo(), false));
        tarjetaWol.addView(Tema.espacio(this, 10));
        final EditText campoMac = Tema.campo(this, "AA:BB:CC:DD:EE:FF", false, false);
        campoMac.setText(prefs.mac());
        tarjetaWol.addView(campoMac);
        tarjetaWol.addView(Tema.espacio(this, 10));
        LinearLayout filaWol = Tema.fila(this);
        View guardarMac = Tema.boton(this, "Guardar MAC", false, new View.OnClickListener() {
            public void onClick(View v) {
                String mac = campoMac.getText().toString().trim();
                if (Acciones.parseMac(mac) == null) {
                    toast("Esa MAC no tiene el formato AA:BB:CC:DD:EE:FF");
                    return;
                }
                prefs.guardarMac(mac.toUpperCase(Locale.ROOT));
                toast("MAC guardada");
            }
        });
        guardarMac.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaWol.addView(guardarMac);
        View despertar = Tema.boton(this, "Despertar la PC", true, new View.OnClickListener() {
            public void onClick(View v) {
                String mac = campoMac.getText().toString().trim();
                if (!mac.isEmpty()) prefs.guardarMac(mac.toUpperCase(Locale.ROOT));
                Acciones.rapida(MainActivity.this, "wol");
            }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wlp.leftMargin = Tema.dp(this, 10);
        despertar.setLayoutParams(wlp);
        filaWol.addView(despertar);
        tarjetaWol.addView(filaWol);
        col.addView(tarjetaWol);

        col.addView(Tema.tituloSeccion(this, "Automatización"));
        LinearLayout tarjetaAuto = Tema.tarjeta(this);
        tarjetaAuto.addView(Tema.texto(this,
                "URI propias:\npilotopc://abrir?mando=vlc\npilotopc://accion?tipo=media&key=playpause\n\n"
                        + "Tasker y apps parecidas: intent de acción com.ericksproductions.nexaremote.ACCION "
                        + "con extras «tipo» (media, energia, mando, wol) y «key» o «mando».",
                13.5f, Tema.humo(), false));
        col.addView(tarjetaAuto);

        return scroll(col);
    }

    interface Interruptor { void cambio(boolean valor); }

    private View filaInterruptor(String titulo, String descripcion, boolean valor,
                                 final Interruptor interruptor) {
        LinearLayout fila = Tema.fila(this);
        LinearLayout textos = columna();
        textos.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textos.addView(Tema.texto(this, titulo, 15.5f, Tema.texto(), true));
        if (descripcion != null)
            textos.addView(Tema.texto(this, descripcion, 12.5f, Tema.humo(), false));
        fila.addView(textos);
        Switch sw = new Switch(this);
        sw.setChecked(valor);
        sw.setShowText(false);
        sw.getThumbDrawable().setTint(sw.isChecked() ? Tema.AMBAR : Tema.humo());
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                ((Switch) b).getThumbDrawable().setTint(v ? Tema.AMBAR : Tema.humo());
                interruptor.cambio(v);
            }
        });
        fila.addView(sw);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Tema.dp(this, 6);
        lp.bottomMargin = Tema.dp(this, 6);
        fila.setLayoutParams(lp);
        return fila;
    }

    private void elegirAccionRapida(final ReceptorTexto receptor) {
        final List<String> claves = Acciones.clavesRapidas();
        String[] etiquetas = new String[claves.size()];
        for (int i = 0; i < claves.size(); i++) etiquetas[i] = Acciones.etiquetaRapida(claves.get(i));
        crearDialogo()
                .setTitle("Elige una acción")
                .setItems(etiquetas, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int cual) {
                        receptor.texto(claves.get(cual));
                    }
                })
                .show();
    }

    private void alternarOverlay() {
        if (OverlayService.activo()) {
            stopService(new Intent(this, OverlayService.class));
            toast("Mando flotante cerrado");
            return;
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            toastLargo("Permite «mostrar sobre otras apps» para Piloto-PC y vuelve a tocar el botón.");
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(new Intent(this, OverlayService.class));
        else startService(new Intent(this, OverlayService.class));
        toast("Mando flotante abierto: arrástralo por su barra");
    }

    private void elegirMandoParaAtajo() {
        final String[] nombres = new String[catalogo.size()];
        for (int i = 0; i < catalogo.size(); i++)
            nombres[i] = Json.texto(catalogo.get(i), "name", Json.texto(catalogo.get(i), "id", ""));
        crearDialogo()
                .setTitle("Atajo en pantalla de inicio")
                .setItems(nombres, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int cual) {
                        fijarAtajo(catalogo.get(cual));
                    }
                })
                .show();
    }

    private void fijarAtajo(Map<String, Object> mando) {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            toastLargo("Tu lanzador no acepta atajos fijados desde la app.");
            return;
        }
        String id = Json.texto(mando, "id", "mando");
        String nombre = Json.texto(mando, "name", id);
        Intent destino = new Intent(this, MainActivity.class);
        destino.setAction(ACCION_ABRIR_MANDO);
        destino.putExtra("mando", id);
        ShortcutInfo info = new ShortcutInfo.Builder(this, "mando-" + id)
                .setShortLabel(nombre)
                .setLongLabel("Abrir " + nombre + " en Piloto-PC")
                .setIcon(Icon.createWithResource(this, R.drawable.ic_atajo))
                .setIntent(destino)
                .build();
        boolean pedido = sm.requestPinShortcut(info, null);
        toast(pedido ? "Atajo pedido: confírmalo en tu pantalla de inicio"
                : "No se pudo pedir el atajo");
    }

    // ---------- Voz ----------

    private void escucharVoz() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 53);
            toast("Concede el micrófono y vuelve a tocar «Hablar ahora»");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Di un mando o una acción");
            try {
                startActivityForResult(i, COD_VOZ);
            } catch (Exception e) {
                toastLargo("Este teléfono no tiene reconocimiento de voz disponible.");
            }
            return;
        }
        if (reconocedor != null) reconocedor.destroy();
        reconocedor = SpeechRecognizer.createSpeechRecognizer(this);
        reconocedor.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle params) { toast("Escuchando… di un mando o una acción"); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rmsdB) {}
            public void onBufferReceived(byte[] buffer) {}
            public void onEndOfSpeech() {}
            public void onError(int error) {
                toastLargo(error == SpeechRecognizer.ERROR_NO_MATCH
                        ? "No te entendí. Prueba otra vez, más cerca del micrófono."
                        : "La voz falló (código " + error + "). Revisa el micrófono e internet si tu reconocedor lo necesita.");
            }
            public void onResults(Bundle results) {
                ArrayList<String> textos = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (textos != null && !textos.isEmpty()) procesarVoz(textos.get(0));
            }
            public void onPartialResults(Bundle partialResults) {}
            public void onEvent(int eventType, Bundle params) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        reconocedor.startListening(i);
    }

    private static String sinAcentos(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "");
    }

    void procesarVoz(String dicho) {
        String texto = sinAcentos(dicho == null ? "" : dicho);
        // 1) Nombre de mando
        for (Map<String, Object> mando : catalogo) {
            String nombre = sinAcentos(Json.texto(mando, "name", ""));
            String id = Json.texto(mando, "id", "");
            if (!nombre.isEmpty() && texto.contains(nombre)) {
                toast("Abriendo " + Json.texto(mando, "name", id));
                abrirMando(mando);
                return;
            }
            if (texto.contains(sinAcentos(id.replace('-', ' ')))) {
                abrirMando(mando);
                return;
            }
        }
        // 2) Acciones media / energía
        String[][] reglas = {
                {"pausa", "playpause"}, {"reproduce", "playpause"}, {"play", "playpause"},
                {"siguiente", "next"}, {"anterior", "prev"}, {"deten", "stop"}, {"para", "stop"},
                {"sube", "volup"}, {"mas volumen", "volup"}, {"baja", "voldown"},
                {"menos volumen", "voldown"}, {"silencio", "mute"}, {"mutea", "mute"},
                {"bloquea", "lock"}, {"duerme", "sleep"}, {"dormir", "sleep"},
                {"apaga el monitor", "monitorOff"}, {"despierta", "wol"},
                {"trackpad", "abrir:entrada-basica"}, {"raton", "abrir:entrada-basica"},
                {"pantalla", "abrir:pantalla"}, {"archivos", "abrir:archivos"},
                {"teclado", "abrir:teclado"},
        };
        for (String[] regla : reglas) {
            if (texto.contains(regla[0])) {
                toast("Entendido: «" + dicho + "»");
                Acciones.rapida(this, regla[1]);
                return;
            }
        }
        toastLargo("Escuché «" + dicho + "» pero no coincide con un mando ni una acción conocida.");
    }
}
