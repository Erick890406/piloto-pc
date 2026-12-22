package com.ericksproductions.nexaremote;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pantallas nativas: trackpad multitouch, teclado, teclado extendido,
 * pantalla en vivo, archivos, sistema (procesos/ventanas/rendimiento/
 * portapapeles/comando) y lanzador.
 */
public final class PantallasNativas {
    private PantallasNativas() {}

    // ================= Trackpad =================

    public static View trackpad(final MainActivity a) {
        LinearLayout col = a.columna();
        col.setPadding(Tema.dp(a, 16), Tema.dp(a, 8), Tema.dp(a, 16), Tema.dp(a, 16));
        TextView ayuda = Tema.texto(a,
                "Un dedo mueve · toque = clic izquierdo · dos dedos toque = clic derecho · "
                        + "dos dedos desliza = scroll · pellizca = zoom · mantén y arrastra = arrastrar",
                12.5f, Tema.humo(), false);
        ayuda.setGravity(Gravity.CENTER);
        col.addView(ayuda);
        col.addView(Tema.espacio(a, 10));

        VistaTrackpad pad = new VistaTrackpad(a);
        pad.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(pad);
        col.addView(Tema.espacio(a, 12));

        LinearLayout botones = Tema.fila(a);
        botones.addView(botonRaton(a, "Izquierdo", "left", 2f));
        botones.addView(botonRaton(a, "Medio", "middle", 1f));
        botones.addView(botonRaton(a, "Derecho", "right", 2f));
        col.addView(botones);
        col.addView(Tema.espacio(a, 10));
        LinearLayout scroll = Tema.fila(a);
        scroll.addView(celda(a, "scroll", "Scroll arriba", new View.OnClickListener() {
            public void onClick(View v) {
                a.cliente().accion("mouse.scroll", Json.mapa("dy", -6), null);
            }
        }));
        scroll.addView(celda(a, "scroll", "Scroll abajo", new View.OnClickListener() {
            public void onClick(View v) {
                a.cliente().accion("mouse.scroll", Json.mapa("dy", 6), null);
            }
        }));
        scroll.addView(celda(a, "keyboard", "Teclado", new View.OnClickListener() {
            public void onClick(View v) { a.abrirMandoId("teclado"); }
        }));
        scroll.addView(celda(a, "mouse", "Ratón+teclado", new View.OnClickListener() {
            public void onClick(View v) { a.abrirMandoId("raton-teclado"); }
        }));
        col.addView(scroll);
        return col;
    }

    private static View botonRaton(final MainActivity a, String etiqueta, final String boton,
                                   float peso) {
        LinearLayout b = Tema.botonIcono(a, "mouse", etiqueta, false, new View.OnClickListener() {
            public void onClick(View v) {
                Tema.vibrar(a);
                a.cliente().accion("mouse.click", Json.mapa("button", boton, "count", 1), null);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, peso);
        lp.leftMargin = Tema.dp(a, 4);
        lp.rightMargin = Tema.dp(a, 4);
        b.setLayoutParams(lp);
        return b;
    }

    private static View celda(MainActivity a, String icono, String etiqueta,
                              View.OnClickListener click) {
        LinearLayout c = Tema.botonIcono(a, icono, etiqueta, false, click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Tema.dp(a, 4);
        lp.rightMargin = Tema.dp(a, 4);
        c.setLayoutParams(lp);
        return c;
    }

    static final class VistaTrackpad extends View {
        private final MainActivity a;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private float ultimoX, ultimoY, inicioX, inicioY;
        private long inicioMs;
        private int maxPunteros;
        private float recorrido;
        private boolean arrastrando;
        private boolean movio;
        private float acumDx, acumDy;
        private float ultimoCentroY;
        private float ultimaDistancia;
        private float acumScroll;
        private float acumZoom;
        private Runnable pulsacionLarga;

        VistaTrackpad(MainActivity a) {
            super(a);
            this.a = a;
            setBackground(Tema.tarjetaFondo(a, false));
            setContentDescription("Superficie del trackpad");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Tema.dp(getContext(), 1));
            p.setColor(Tema.borde());
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(getWidth(), getHeight()) * 0.30f;
            canvas.drawCircle(cx, cy, r, p);
            canvas.drawCircle(cx, cy, r * 0.62f, p);
            // Núcleo ámbar central como marca de agua, centrado por construcción.
            float lado = Tema.dp(getContext(), 72);
            canvas.save();
            canvas.translate(cx - lado / 2f, cy - lado / 2f);
            Iconos.dibujar(canvas, "core", Tema.AMBAR, lado, lado);
            canvas.restore();
        }

        private void enviarMovimiento() {
            int dx = Math.round(acumDx);
            int dy = Math.round(acumDy);
            if (dx == 0 && dy == 0) return;
            acumDx -= dx;
            acumDy -= dy;
            a.cliente().accion("mouse.move", Json.mapa("dx", dx, "dy", dy), null);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int accion = e.getActionMasked();
            int punteros = e.getPointerCount();
            switch (accion) {
                case MotionEvent.ACTION_DOWN: {
                    inicioX = ultimoX = e.getX();
                    inicioY = ultimoY = e.getY();
                    inicioMs = System.currentTimeMillis();
                    maxPunteros = 1;
                    recorrido = 0;
                    movio = false;
                    arrastrando = false;
                    acumDx = acumDy = 0;
                    final float ix = inicioX, iy = inicioY;
                    pulsacionLarga = new Runnable() {
                        public void run() {
                            if (maxPunteros == 1 && recorrido < Tema.dp(getContext(), 14)
                                    && !arrastrando) {
                                arrastrando = true;
                                Tema.vibrar(getContext());
                                a.cliente().accion("mouse.down",
                                        Json.mapa("button", "left"), null);
                            }
                        }
                    };
                    handler.postDelayed(pulsacionLarga, 450);
                    return true;
                }
                case MotionEvent.ACTION_POINTER_DOWN: {
                    maxPunteros = Math.max(maxPunteros, punteros);
                    if (pulsacionLarga != null) handler.removeCallbacks(pulsacionLarga);
                    if (punteros == 2) {
                        ultimoCentroY = (e.getY(0) + e.getY(1)) / 2f;
                        ultimaDistancia = distancia(e);
                        acumScroll = 0;
                        acumZoom = 0;
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (punteros == 1) {
                        float dx = e.getX() - ultimoX;
                        float dy = e.getY() - ultimoY;
                        ultimoX = e.getX();
                        ultimoY = e.getY();
                        recorrido += Math.abs(dx) + Math.abs(dy);
                        if (recorrido > Tema.dp(getContext(), 8)) movio = true;
                        float sens = a.prefs().sensibilidad();
                        acumDx += dx * sens;
                        acumDy += dy * sens;
                        enviarMovimiento();
                    } else if (punteros == 2) {
                        float centroY = (e.getY(0) + e.getY(1)) / 2f;
                        float dist = distancia(e);
                        float dCentro = centroY - ultimoCentroY;
                        float dDist = dist - ultimaDistancia;
                        ultimoCentroY = centroY;
                        ultimaDistancia = dist;
                        recorrido += Math.abs(dCentro);
                        if (GestosRaton.esPellizco(dDist, dCentro)) {
                            // Pellizco: zoom (Ctrl+rueda en la PC)
                            acumZoom += dDist;
                            float umbral = Tema.dp(getContext(), 26);
                            while (acumZoom > umbral) {
                                acumZoom -= umbral;
                                a.cliente().accion("mouse.scroll",
                                        Json.mapa("dy", 1, "zoom", true), null);
                                movio = true;
                            }
                            while (acumZoom < -umbral) {
                                acumZoom += umbral;
                                a.cliente().accion("mouse.scroll",
                                        Json.mapa("dy", -1, "zoom", true), null);
                                movio = true;
                            }
                        } else {
                            acumScroll += dCentro;
                            float umbral = Tema.dp(getContext(), 22);
                            int signo = a.prefs().scrollInvertido() ? 1 : -1;
                            while (acumScroll > umbral) {
                                acumScroll -= umbral;
                                a.cliente().accion("mouse.scroll",
                                        Json.mapa("dy", -signo * 3), null);
                                movio = true;
                            }
                            while (acumScroll < -umbral) {
                                acumScroll += umbral;
                                a.cliente().accion("mouse.scroll",
                                        Json.mapa("dy", signo * 3), null);
                                movio = true;
                            }
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_POINTER_UP:
                    return true;
                case MotionEvent.ACTION_UP: {
                    if (pulsacionLarga != null) handler.removeCallbacks(pulsacionLarga);
                    long duracion = System.currentTimeMillis() - inicioMs;
                    switch (GestosRaton.alSoltar(maxPunteros, movio,
                            duracion, arrastrando)) {
                        case SOLTAR_ARRASTRE:
                            a.cliente().accion("mouse.up",
                                    Json.mapa("button", "left"), null);
                            arrastrando = false;
                            break;
                        case CLIC_IZQUIERDO:
                        case CLIC_DERECHO:
                            Tema.vibrar(getContext());
                            a.cliente().accion("mouse.click", Json.mapa(
                                    "button", maxPunteros >= 2 ? "right" : "left",
                                    "count", 1), null);
                            break;
                        default:
                            break;
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: {
                    if (pulsacionLarga != null) handler.removeCallbacks(pulsacionLarga);
                    if (arrastrando) {
                        a.cliente().accion("mouse.up", Json.mapa("button", "left"), null);
                        arrastrando = false;
                    }
                    return true;
                }
                default:
                    return true;
            }
        }

        private float distancia(MotionEvent e) {
            float dx = e.getX(0) - e.getX(1);
            float dy = e.getY(0) - e.getY(1);
            return (float) Math.hypot(dx, dy);
        }
    }

    // ================= Teclado =================

    /** Tipo de entrada del campo en vivo según el ajuste de corrector. */
    private static void aplicarTipoCaptura(EditText captura, boolean corrector) {
        if (corrector) {
            captura.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    | android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                    | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            captura.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
    }

    public static View teclado(final MainActivity a) {
        LinearLayout col = a.columna();
        col.addView(Tema.texto(a,
                "Activa «Escribir en vivo» y el teclado sale solo: cada tecla viaja al instante a la PC, sin tocar ningún cuadro.",
                13.5f, Tema.humo(), false));
        col.addView(Tema.espacio(a, 12));

        // Indicador de en vivo (sustituye al cuadro cuando está activo).
        final LinearLayout indicador = Tema.fila(a);
        indicador.setGravity(Gravity.CENTER_VERTICAL);
        indicador.setBackground(Tema.tarjetaFondo(a, true));
        indicador.setPadding(Tema.dp(a, 16), Tema.dp(a, 14),
                Tema.dp(a, 16), Tema.dp(a, 14));
        indicador.setVisibility(View.GONE);
        Iconos.Vista ivVivo = new Iconos.Vista(a, "keyboard", Tema.AMBAR);
        int tamIcono = Tema.dp(a, 30);
        ivVivo.setLayoutParams(new LinearLayout.LayoutParams(tamIcono, tamIcono));
        indicador.addView(ivVivo);
        final TextView textoIndicador = Tema.texto(a,
                "Escribiendo en vivo en tu PC", 15.5f, Tema.texto(), true);
        LinearLayout.LayoutParams tip = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tip.leftMargin = Tema.dp(a, 12);
        textoIndicador.setLayoutParams(tip);
        indicador.addView(textoIndicador);
        indicador.setMinimumHeight(Tema.dp(a, 56));
        indicador.setClickable(true);
        indicador.setContentDescription(
                "Escribiendo en vivo en tu PC. Toca para abrir el teclado.");
        col.addView(indicador);
        col.addView(Tema.espacio(a, 10));

        final EditText campo = Tema.campo(a, "Texto para la PC…", false, false);
        campo.setSingleLine(false);
        campo.setMinLines(3);
        campo.setGravity(Gravity.TOP);
        campo.setContentDescription("Texto para enviar a la PC");
        col.addView(campo);
        col.addView(Tema.espacio(a, 10));

        // Campo de captura en vivo: mínimo, no parece un cuadro donde
        // escribir. Empieza vacío de verdad para que el corrector del
        // teclado autocapitalice, sugiera y autocorrija con contexto
        // natural; el borrado en vacío lo intercepta CampoCaptura.
        final CampoCaptura captura = new CampoCaptura(a);
        captura.setSingleLine(false);
        captura.setMaxLines(1);
        captura.setCursorVisible(false);
        captura.setTextSize(1);
        captura.setTextColor(0x00000000);
        captura.setBackgroundColor(0x00000000);
        captura.setPadding(0, 0, 0, 0);
        captura.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tema.dp(a, 2)));
        // Corrector del teclado usable (orden de Erick 2026-12-22):
        // sugerencias, autocorrección y autocapitalización. El Shift
        // pegado de la 1.0.4 venía de reiniciar el campo tras cada
        // tecla, no del corrector: ya no se reinicia, y el diff de
        // cursor final traduce cada reescritura del IME a borrados +
        // reemplazo exactos en la PC. Sin corrector = literal.
        aplicarTipoCaptura(captura, a.prefs().usarCorrector());
        captura.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        captura.setContentDescription(
                "Captura de teclado en vivo: lo que escribas va directo a la PC");
        captura.setVisibility(View.GONE);
        col.addView(captura);

        LinearLayout filaVivo = Tema.fila(a);
        filaVivo.setGravity(Gravity.CENTER_VERTICAL);
        filaVivo.setMinimumHeight(Tema.dp(a, 56));
        LinearLayout textos = a.columna();
        textos.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textos.addView(Tema.texto(a, "Escribir en vivo", 15, Tema.texto(), true));
        textos.addView(Tema.texto(a,
                "El teclado sale solo y cada tecla va al instante a la PC",
                12.5f, Tema.humo(), false));
        filaVivo.addView(textos);
        final Switch vivo = new Switch(a);
        vivo.setShowText(false);
        vivo.setMinimumWidth(Tema.dp(a, 56));
        vivo.setMinimumHeight(Tema.dp(a, 48));
        vivo.setContentDescription("Escribir en vivo en la PC");
        filaVivo.addView(vivo);
        col.addView(filaVivo);

        LinearLayout filaCorrector = Tema.fila(a);
        filaCorrector.setGravity(Gravity.CENTER_VERTICAL);
        filaCorrector.setMinimumHeight(Tema.dp(a, 56));
        LinearLayout textosCorrector = a.columna();
        textosCorrector.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textosCorrector.addView(Tema.texto(a,
                "Usar el corrector del teclado", 15, Tema.texto(), true));
        textosCorrector.addView(Tema.texto(a,
                "Sugerencias, autocorrección y mayúscula inicial al escribir en vivo",
                12.5f, Tema.humo(), false));
        filaCorrector.addView(textosCorrector);
        final Switch corrector = new Switch(a);
        corrector.setShowText(false);
        corrector.setMinimumWidth(Tema.dp(a, 56));
        corrector.setMinimumHeight(Tema.dp(a, 48));
        corrector.setContentDescription(
                "Usar el corrector del teclado al escribir en vivo");
        corrector.setChecked(a.prefs().usarCorrector());
        filaCorrector.addView(corrector);
        col.addView(filaCorrector);
        col.addView(Tema.espacio(a, 12));

        final LinearLayout botones = Tema.fila(a);
        final boolean[] suprimiendo = {false};

        final Runnable abrirTeclado = new Runnable() {
            public void run() {
                captura.requestFocus();
                captura.setSelection(captura.getText().length());
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    boolean mostrado = imm.showSoftInput(captura,
                            android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    if (!mostrado) {
                        imm.toggleSoftInput(
                                android.view.inputmethod.InputMethodManager.SHOW_FORCED,
                                0);
                    }
                }
            }
        };
        final Runnable cerrarTeclado = new Runnable() {
            public void run() {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(captura.getWindowToken(), 0);
                    imm.hideSoftInputFromWindow(campo.getWindowToken(), 0);
                }
            }
        };
        indicador.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { abrirTeclado.run(); }
        });
        captura.alBorrarEnVacio(new CampoCaptura.AlBorrarEnVacio() {
            public void borrar(int veces) {
                if (!vivo.isChecked()) return;
                for (int i = 0; i < veces; i++)
                    a.cliente().accion("keyboard.key",
                            Json.mapa("key", "backspace"), null);
            }
        });
        captura.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean tieneFoco) {
                if (tieneFoco)
                    captura.setSelection(captura.getText().length());
            }
        });
        corrector.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    public void onCheckedChanged(
                            android.widget.CompoundButton boton, boolean activo) {
                        a.prefs().usarCorrector(activo);
                        aplicarTipoCaptura(captura, activo);
                        // Aplicar el nuevo tipo sin perder texto, conexión
                        // ni emparejamiento: reiniciar solo la entrada IME.
                        android.view.inputmethod.InputMethodManager imm =
                                (android.view.inputmethod.InputMethodManager)
                                        a.getSystemService(
                                                Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.restartInput(captura);
                        if (vivo.isChecked()) captura.postDelayed(abrirTeclado, 250);
                        corrector.announceForAccessibility(activo
                                ? "Corrector del teclado activado."
                                : "Corrector desactivado. Escritura literal.");
                    }
                });

        captura.addTextChangedListener(new TextWatcher() {
            private String antes = "";
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
                antes = s.toString();
            }
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (!vivo.isChecked() || suprimiendo[0]) return;
                String ahora = s.toString();
                for (CapturaEnVivo.Op op : CapturaEnVivo.diff(antes, ahora)) {
                    if ("borrar".equals(op.tipo)) {
                        for (int i = 0; i < op.veces; i++)
                            a.cliente().accion("keyboard.key",
                                    Json.mapa("key", "backspace"), null);
                    } else if ("enter".equals(op.tipo)) {
                        a.cliente().accion("keyboard.key",
                                Json.mapa("key", "enter"), null);
                    } else {
                        a.cliente().accion("keyboard.text",
                                Json.mapa("text", op.texto), null);
                    }
                }
                // Acumular sin reiniciar por tecla (reiniciar rompía la
                // composición del corrector y pegaba el Shift). Solo se
                // recorta al cerrar palabra/frase si crece demasiado,
                // conservando contexto para que el corrector siga
                // sugiriendo bien; la PC no se entera del recorte.
                if (ahora.length() > 400
                        && (ahora.endsWith(" ") || ahora.endsWith("\n"))) {
                    int desde = ahora.length() - 160;
                    int corte = ahora.indexOf(' ', desde);
                    if (corte >= 0 && corte + 1 < ahora.length()) {
                        String cola = ahora.substring(corte + 1);
                        suprimiendo[0] = true;
                        captura.setText(cola);
                        captura.setSelection(cola.length());
                        suprimiendo[0] = false;
                    }
                }
            }
            public void afterTextChanged(Editable s) {}
        });
        captura.setOnEditorActionListener(
                new TextView.OnEditorActionListener() {
                    public boolean onEditorAction(TextView v, int actionId,
                                                  android.view.KeyEvent event) {
                        if (vivo.isChecked()) {
                            a.cliente().accion("keyboard.key",
                                    Json.mapa("key", "enter"), null);
                            return true;
                        }
                        return false;
                    }
                });
        captura.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int keyCode, android.view.KeyEvent event) {
                // Teclados que mandan Enter/borrado como KeyEvent.
                if (!vivo.isChecked()
                        || event.getAction() != android.view.KeyEvent.ACTION_DOWN)
                    return false;
                if (keyCode == android.view.KeyEvent.KEYCODE_ENTER) {
                    a.cliente().accion("keyboard.key",
                            Json.mapa("key", "enter"), null);
                    return true;
                }
                return false;
            }
        });

        vivo.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    public void onCheckedChanged(
                            android.widget.CompoundButton boton, boolean activo) {
                        a.prefs().escribirEnVivo(activo);
                        if (activo) {
                            String nombre = a.prefs().nombrePc();
                            textoIndicador.setText("Escribiendo en vivo en "
                                    + (nombre == null || nombre.isEmpty()
                                            ? "tu PC" : nombre));
                            indicador.setVisibility(View.VISIBLE);
                            captura.setVisibility(View.VISIBLE);
                            campo.setVisibility(View.GONE);
                            botones.setVisibility(View.GONE);
                            suprimiendo[0] = true;
                            captura.setText("");
                            captura.setSelection(0);
                            suprimiendo[0] = false;
                            vivo.announceForAccessibility(
                                    "Escribir en vivo activado. El teclado está abierto.");
                            // El teclado sale solo, sin tocar ningún cuadro.
                            captura.postDelayed(abrirTeclado, 250);
                        } else {
                            indicador.setVisibility(View.GONE);
                            captura.setVisibility(View.GONE);
                            campo.setVisibility(View.VISIBLE);
                            botones.setVisibility(View.VISIBLE);
                            cerrarTeclado.run();
                            a.cliente().accion("keyboard.releaseAll", null, null);
                            vivo.announceForAccessibility(
                                    "Escribir en vivo desactivado.");
                        }
                    }
                });

        View enviar = Tema.boton(a, "Enviar texto", true, new View.OnClickListener() {
            public void onClick(View v) {
                String texto = campo.getText().toString();
                if (texto.isEmpty()) { a.toast("Escribe algo primero"); return; }
                Tema.vibrar(a);
                a.cliente().accion("keyboard.text", Json.mapa("text", texto),
                        new Cliente.Resultado() {
                            public void ok(Map<String, Object> d) { a.toast("Texto enviado"); }
                            public void error(String m) { a.toastLargo(m); }
                        });
            }
        });
        enviar.setContentDescription("Enviar el texto escrito a la PC");
        enviar.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        botones.addView(enviar);
        View enviarLimpiar = Tema.boton(a, "Enviar y limpiar", false, new View.OnClickListener() {
            public void onClick(View v) {
                String texto = campo.getText().toString();
                if (texto.isEmpty()) { a.toast("Escribe algo primero"); return; }
                a.cliente().accion("keyboard.text", Json.mapa("text", texto),
                        new Cliente.Resultado() {
                            public void ok(Map<String, Object> d) {
                                campo.setText("");
                                a.toast("Texto enviado");
                            }
                            public void error(String m) { a.toastLargo(m); }
                        });
            }
        });
        enviarLimpiar.setContentDescription("Enviar el texto a la PC y limpiar el cuadro");
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.leftMargin = Tema.dp(a, 10);
        enviarLimpiar.setLayoutParams(lp2);
        botones.addView(enviarLimpiar);
        col.addView(botones);
        col.addView(Tema.espacio(a, 16));

        col.addView(Tema.tituloSeccion(a, "Teclas rápidas"));
        LinearLayout fila1 = Tema.fila(a);
        fila1.addView(tecla(a, "Intro", "enter"));
        fila1.addView(tecla(a, "Borrar", "backspace"));
        fila1.addView(tecla(a, "Tab", "tab"));
        fila1.addView(tecla(a, "Esc", "esc"));
        col.addView(fila1);
        col.addView(Tema.espacio(a, 10));
        LinearLayout fila2 = Tema.fila(a);
        fila2.addView(tecla(a, "Espacio", "space"));
        fila2.addView(tecla(a, "Supr", "delete"));
        fila2.addView(celda(a, "keyboard", "Extendido", new View.OnClickListener() {
            public void onClick(View v) { a.abrirMandoId("teclado-extendido"); }
        }));
        fila2.addView(celda(a, "mouse", "Ratón+teclado", new View.OnClickListener() {
            public void onClick(View v) { a.abrirMandoId("raton-teclado"); }
        }));
        col.addView(fila2);

        // Si en vivo quedó activado, al entrar el teclado sale solo.
        // Se pide tras adjuntar la vista: antes, el foco se perdía.
        if (a.prefs().escribirEnVivo()) {
            vivo.setChecked(true);
            captura.postDelayed(abrirTeclado, 900);
        }
        return a.scroll(col);
    }


    private static View tecla(final MainActivity a, String etiqueta, final String clave) {
        LinearLayout t = Tema.botonIcono(a, "keyboard", etiqueta, false,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        Tema.vibrar(a);
                        a.cliente().accion("keyboard.key", Json.mapa("key", clave), null);
                    }
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Tema.dp(a, 4);
        lp.rightMargin = Tema.dp(a, 4);
        t.setLayoutParams(lp);
        return t;
    }

    // ================= Teclado extendido =================

    /** Vista con limpieza al salir (shell compacto, modificadores…). */
    public static final class VistaConSalida {
        public View vista;
        public Runnable alSalir;
    }

    private static boolean apaisado(MainActivity a) {
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        return m.widthPixels > m.heightPixels;
    }

    private static float anchoDp(MainActivity a) {
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        return m.widthPixels / m.density;
    }

    /**
     * Teclado extendido similar al de una PC ocupando la pantalla: en
     * apaisado llena todo el ancho y el alto útil sin header grande ni
     * barra inferior (shell compacto con salida clara), teclas
     * proporcionadas más anchas que altas y etiquetas completas sin
     * partir. En vertical, desplazamiento horizontal con teclas
     * legibles. Al girar se reconstruye (antes quedaba a media pantalla).
     * Modificadores de un solo uso que se liberan solos; Bloq Mayús
     * deliberado con indicador; red de seguridad al salir.
     */
    public static VistaConSalida tecladoExtendido(final MainActivity a) {
        // El extendido no pelea con el teclado del teléfono.
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager)
                        a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && a.getCurrentFocus() != null)
            imm.hideSoftInputFromWindow(a.getCurrentFocus().getWindowToken(), 0);

        final boolean apaisado = apaisado(a);
        a.modoCompacto(apaisado);

        LinearLayout col = a.columna();
        col.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        col.setPadding(Tema.dp(a, apaisado ? 6 : 10), Tema.dp(a, 6),
                Tema.dp(a, apaisado ? 6 : 10), Tema.dp(a, apaisado ? 6 : 12));

        if (apaisado) {
            // Barra compacta: salida clara y título, sin comer pantalla.
            LinearLayout barra = Tema.fila(a);
            barra.setGravity(Gravity.CENTER_VERTICAL);
            barra.setMinimumHeight(Tema.dp(a, 44));
            LinearLayout salir = Tema.botonIcono(a, "back", "Salir", false,
                    new View.OnClickListener() {
                        public void onClick(View v) { a.onBackPressed(); }
                    });
            salir.setContentDescription("Salir del teclado de PC");
            barra.addView(salir);
            TextView titulo = Tema.texto(a, "Teclado de PC", 16, Tema.texto(), true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Tema.dp(a, 12);
            titulo.setLayoutParams(tlp);
            barra.addView(titulo);
            barra.addView(Tema.texto(a,
                    "Ctrl, Alt, Shift y Win se combinan y se sueltan solos",
                    12, Tema.humo(), false));
            col.addView(barra);
        } else {
            col.addView(Tema.texto(a,
                    "Teclado de PC completo. Gira el teléfono y ocupará toda la pantalla. Ctrl, Alt, Shift y Win se combinan con la siguiente tecla y se sueltan solos.",
                    13, Tema.humo(), false));
            col.addView(Tema.espacio(a, 8));
        }

        final TecladoPc.Modificadores mods = new TecladoPc.Modificadores();
        final java.util.Set<String> mantenidos =
                new java.util.HashSet<String>();
        final boolean[] bloqMayus = {false};
        final List<View> vistasMod = new ArrayList<View>();
        final List<String> codigosMod = new ArrayList<String>();
        final TextView[] vistaBloq = new TextView[1];

        // Con numérico las teclas saldrían estrechas y altísimas en un
        // teléfono apaisado (captura de Erick): navegación integrada y
        // teclas proporcionadas ocupando todo el ancho; el numérico
        // sigue en su mando y en la capa Fn del modo combinado.
        boolean numerico = false;
        float anchoUtilDp = apaisado ? anchoDp(a) - 28f : 780f - 28f;
        final float unidadDp = anchoUtilDp / TecladoPc.totalUnidades(numerico);

        LinearLayout teclado = a.columna();
        teclado.setBackground(Tema.redondo(Tema.claro ? 0xFFE8E2D4 : 0xFF05070A, 18, a));
        teclado.setPadding(Tema.dp(a, 6), Tema.dp(a, 6), Tema.dp(a, 6), Tema.dp(a, 6));
        teclado.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                apaisado ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT,
                apaisado ? 1f : 0f));

        final Runnable[] repintar = new Runnable[1];
        repintar[0] = new Runnable() {
            public void run() {
                for (int i = 0; i < vistasMod.size(); i++) {
                    boolean activo = mods.activo(codigosMod.get(i));
                    vistasMod.get(i).setBackground(Tema.conRipple(a,
                            activo ? Tema.AMBAR : Tema.tarjeta(), 10));
                    TextView t = (TextView) ((LinearLayout) vistasMod.get(i))
                            .getChildAt(0);
                    t.setTextColor(activo ? Tema.SOBRE_AMBAR : Tema.texto());
                }
                if (vistaBloq[0] != null) {
                    vistaBloq[0].setTextColor(bloqMayus[0]
                            ? Tema.AMBAR : Tema.texto());
                }
            }
        };

        List<List<TecladoPc.Tecla>> filas = TecladoPc.filas(numerico);
        for (int fi = 0; fi < filas.size(); fi++) {
            LinearLayout fila = Tema.fila(a);
            fila.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    apaisado ? 0 : Tema.dp(a, fi == 0 ? 48 : 56),
                    apaisado ? 1f : 0f));
            for (final TecladoPc.Tecla tecla : filas.get(fi)) {
                if ("vacio".equals(tecla.codigo)) {
                    View hueco = new View(a);
                    hueco.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.MATCH_PARENT, tecla.ancho));
                    fila.addView(hueco);
                    continue;
                }
                LinearLayout vista = new LinearLayout(a);
                vista.setOrientation(LinearLayout.VERTICAL);
                vista.setGravity(Gravity.CENTER);
                vista.setBackground(Tema.conRipple(a, Tema.tarjeta(), 10));
                vista.setElevation(Tema.dp(a, 2));
                vista.setClickable(true);
                vista.setFocusable(true);
                vista.setContentDescription("Tecla " + tecla.etiqueta);
                float anchoTeclaDp = unidadDp * tecla.ancho - 4f;
                TextView etiqueta = Tema.texto(a, tecla.etiqueta,
                        TecladoPc.tamanoEtiqueta(tecla.etiqueta, anchoTeclaDp),
                        Tema.texto(), true);
                etiqueta.setGravity(Gravity.CENTER);
                etiqueta.setSingleLine(true);
                etiqueta.setIncludeFontPadding(false);
                vista.addView(etiqueta);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, tecla.ancho);
                lp.leftMargin = Tema.dp(a, 2);
                lp.rightMargin = Tema.dp(a, 2);
                lp.topMargin = Tema.dp(a, apaisado ? 5 : 2);
                lp.bottomMargin = Tema.dp(a, apaisado ? 5 : 2);
                vista.setLayoutParams(lp);

                if (tecla.modificador) {
                    vistasMod.add(vista);
                    codigosMod.add(tecla.codigo);
                    // Dos vías: toque = armado para la siguiente tecla;
                    // mantener con un dedo = modificador abajo en la PC
                    // mientras con otro se toca la tecla (Alt+Tab recorre
                    // ventanas y al soltar Alt se elige, como en la PC).
                    vista.setOnTouchListener(new View.OnTouchListener() {
                        private final Handler h = new Handler(Looper.getMainLooper());
                        private boolean mantenido;
                        private Runnable entrarMantenido;
                        public boolean onTouch(View v, MotionEvent e) {
                            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                                mantenido = false;
                                entrarMantenido = new Runnable() {
                                    public void run() {
                                        mantenido = true;
                                        mantenidos.add(tecla.codigo);
                                        if (!mods.activo(tecla.codigo))
                                            mods.alternar(tecla.codigo);
                                        repintar[0].run();
                                        Tema.vibrar(a);
                                        a.cliente().accion("keyboard.down",
                                                Json.mapa("key", tecla.codigo), null);
                                    }
                                };
                                h.postDelayed(entrarMantenido, 250);
                                return true;
                            }
                            if (e.getAction() == MotionEvent.ACTION_UP
                                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                                if (entrarMantenido != null)
                                    h.removeCallbacks(entrarMantenido);
                                if (mantenido) {
                                    a.cliente().accion("keyboard.up",
                                            Json.mapa("key", tecla.codigo), null);
                                    mantenidos.remove(tecla.codigo);
                                    if (mods.activo(tecla.codigo))
                                        mods.alternar(tecla.codigo);
                                    mantenido = false;
                                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                                    Tema.vibrar(a);
                                    boolean activo = mods.alternar(tecla.codigo);
                                    v.announceForAccessibility(tecla.etiqueta
                                            + (activo
                                                    ? " activado para la siguiente tecla"
                                                    : " desactivado"));
                                }
                                repintar[0].run();
                                return true;
                            }
                            return false;
                        }
                    });
                } else if ("capslock".equals(tecla.codigo)) {
                    vistaBloq[0] = etiqueta;
                    vista.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            Tema.vibrar(a);
                            bloqMayus[0] = !bloqMayus[0];
                            a.cliente().accion("keyboard.key",
                                    Json.mapa("key", "capslock"), null);
                            repintar[0].run();
                            v.announceForAccessibility("Bloqueo de mayúsculas "
                                    + (bloqMayus[0] ? "activado" : "desactivado"));
                        }
                    });
                } else {
                    final Runnable enviar = new Runnable() {
                        public void run() {
                            if (!mantenidos.isEmpty()) {
                                // Modificador abajo en la PC (dedo puesto):
                                // solo la tecla, sin soltar el modificador.
                                a.cliente().accion("keyboard.key",
                                        Json.mapa("key", tecla.codigo), null);
                                return;
                            }
                            List<String> combo = mods.comboPara(tecla.codigo);
                            repintar[0].run();
                            if (combo.size() == 1) {
                                a.cliente().accion("keyboard.key",
                                        Json.mapa("key", tecla.codigo), null);
                            } else {
                                a.cliente().accion("keyboard.combo",
                                        Json.mapa("keys", new ArrayList<Object>(combo)),
                                        null);
                            }
                        }
                    };
                    boolean repetible = "backspace".equals(tecla.codigo)
                            || "delete".equals(tecla.codigo)
                            || "up".equals(tecla.codigo)
                            || "down".equals(tecla.codigo)
                            || "left".equals(tecla.codigo)
                            || "right".equals(tecla.codigo)
                            || "space".equals(tecla.codigo);
                    if (repetible) {
                        vista.setOnTouchListener(new View.OnTouchListener() {
                            private final Handler h =
                                    new Handler(Looper.getMainLooper());
                            private Runnable repetir;
                            public boolean onTouch(View v, MotionEvent e) {
                                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                                    Tema.vibrar(a);
                                    enviar.run();
                                    repetir = new Runnable() {
                                        public void run() {
                                            enviar.run();
                                            h.postDelayed(this, 65);
                                        }
                                    };
                                    h.postDelayed(repetir, 420);
                                    return true;
                                }
                                if (e.getAction() == MotionEvent.ACTION_UP
                                        || e.getAction() == MotionEvent.ACTION_CANCEL) {
                                    if (repetir != null) h.removeCallbacks(repetir);
                                    return true;
                                }
                                return false;
                            }
                        });
                    } else {
                        vista.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                Tema.vibrar(a);
                                enviar.run();
                            }
                        });
                    }
                }
                fila.addView(vista);
            }
            teclado.addView(fila);
        }

        final VistaConSalida resultado = new VistaConSalida();
        resultado.alSalir = new Runnable() {
            public void run() {
                mods.limpiar();
                mantenidos.clear();
                a.cliente().accion("keyboard.releaseAll", null, null);
                a.modoCompacto(false);
            }
        };

        if (apaisado) {
            // Ocupa toda la pantalla: sin scroll, sin márgenes de tarjeta.
            col.addView(teclado);
            resultado.vista = col;
        } else {
            android.widget.HorizontalScrollView desplaza =
                    new android.widget.HorizontalScrollView(a);
            desplaza.setHorizontalScrollBarEnabled(false);
            desplaza.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            teclado.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    Tema.dp(a, 780), ViewGroup.LayoutParams.WRAP_CONTENT));
            desplaza.addView(teclado);
            col.addView(desplaza);
            col.addView(Tema.espacio(a, 8));
            TextView pista = Tema.texto(a,
                    "Desliza de lado para ver todo el teclado, o gira el teléfono y ocupará toda la pantalla con el bloque numérico.",
                    12.5f, Tema.humo(), false);
            pista.setGravity(Gravity.CENTER);
            col.addView(pista);
            resultado.vista = a.scroll(col);
        }

        // Al girar, reconstruir con la nueva orientación ocupando todo.
        a.registrarReconstruccion(new Runnable() {
            public void run() {
                a.cliente().accion("keyboard.releaseAll", null, null);
                VistaConSalida nueva = tecladoExtendido(a);
                a.reemplazarActual(nueva.vista, nueva.alSalir);
            }
        });
        return resultado;
    }

    // ================= Ratón + teclado a la vez =================

    /**
     * Modo combinado propio: arriba la zona de ratón con gestos
     * completos y abajo el teclado del teléfono en vivo con corrector,
     * más barra de modificadores WIN/CTRL/SHIFT/ALT/FN armables para
     * combinaciones mientras escribes. La zona de ratón se ajusta al
     * espacio visible cuando el teclado del sistema está abierto.
     */
    public static VistaConSalida ratonTeclado(final MainActivity a) {
        final boolean apaisado = apaisado(a);
        a.modoCompacto(apaisado);

        final TecladoPc.Modificadores mods = new TecladoPc.Modificadores();
        final java.util.Set<String> mantenidos =
                new java.util.HashSet<String>();
        final boolean[] fnArmado = {false};

        LinearLayout col = a.columna();
        col.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        col.setPadding(Tema.dp(a, 10), Tema.dp(a, 6),
                Tema.dp(a, 10), Tema.dp(a, 8));

        // Barra de modificadores armables.
        final List<View> vistasBarra = new ArrayList<View>();
        final List<String> codigosBarra = new ArrayList<String>();
        final Runnable[] repintarBarra = new Runnable[1];
        repintarBarra[0] = new Runnable() {
            public void run() {
                for (int i = 0; i < vistasBarra.size(); i++) {
                    String codigo = codigosBarra.get(i);
                    boolean activo = "fn".equals(codigo)
                            ? fnArmado[0] : mods.activo(codigo);
                    vistasBarra.get(i).setBackground(Tema.conRipple(a,
                            activo ? Tema.AMBAR : Tema.tarjeta(), 12));
                    TextView t = (TextView) ((LinearLayout) vistasBarra.get(i))
                            .getChildAt(0);
                    t.setTextColor(activo ? Tema.SOBRE_AMBAR : Tema.texto());
                }
            }
        };

        LinearLayout barra = Tema.fila(a);
        barra.setMinimumHeight(Tema.dp(a, 52));
        LinearLayout salir = Tema.botonIcono(a, "back", null, false,
                new View.OnClickListener() {
                    public void onClick(View v) { a.onBackPressed(); }
                });
        salir.setContentDescription("Salir de ratón y teclado");
        salir.setLayoutParams(new LinearLayout.LayoutParams(
                Tema.dp(a, 52), ViewGroup.LayoutParams.MATCH_PARENT));
        barra.addView(salir);
        final String[][] modificadores = {
                {"WIN", "win"}, {"CTRL", "ctrl"}, {"SHIFT", "shift"},
                {"ALT", "alt"}, {"FN", "fn"}};
        for (final String[] mod : modificadores) {
            LinearLayout vista = new LinearLayout(a);
            vista.setOrientation(LinearLayout.VERTICAL);
            vista.setGravity(Gravity.CENTER);
            vista.setBackground(Tema.conRipple(a, Tema.tarjeta(), 12));
            vista.setClickable(true);
            vista.setFocusable(true);
            vista.setContentDescription("Modificador " + mod[0]
                    + ": tócalo y luego escribe la tecla de la combinación");
            TextView etiqueta = Tema.texto(a, mod[0], 14, Tema.texto(), true);
            etiqueta.setGravity(Gravity.CENTER);
            etiqueta.setSingleLine(true);
            etiqueta.setIncludeFontPadding(false);
            vista.addView(etiqueta);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.leftMargin = Tema.dp(a, 3);
            lp.rightMargin = Tema.dp(a, 3);
            vista.setLayoutParams(lp);
            vistasBarra.add(vista);
            codigosBarra.add(mod[1]);
            if ("fn".equals(mod[1])) {
                vista.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Tema.vibrar(a);
                        fnArmado[0] = !fnArmado[0];
                        repintarBarra[0].run();
                        v.announceForAccessibility(fnArmado[0]
                                ? "Fn activado: los números dan F1 a F12"
                                : "Fn desactivado");
                    }
                });
            } else {
                // Toque = armado para la siguiente tecla escrita;
                // mantener = modificador abajo en la PC (Alt+Tab recorre
                // con el teclado extendido; aquí combina al escribir).
                vista.setOnTouchListener(new View.OnTouchListener() {
                    private final Handler h = new Handler(Looper.getMainLooper());
                    private boolean mantenido;
                    private Runnable entrarMantenido;
                    public boolean onTouch(View v, MotionEvent e) {
                        if (e.getAction() == MotionEvent.ACTION_DOWN) {
                            mantenido = false;
                            entrarMantenido = new Runnable() {
                                public void run() {
                                    mantenido = true;
                                    mantenidos.add(mod[1]);
                                    if (!mods.activo(mod[1]))
                                        mods.alternar(mod[1]);
                                    repintarBarra[0].run();
                                    Tema.vibrar(a);
                                    a.cliente().accion("keyboard.down",
                                            Json.mapa("key", mod[1]), null);
                                }
                            };
                            h.postDelayed(entrarMantenido, 250);
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_UP
                                || e.getAction() == MotionEvent.ACTION_CANCEL) {
                            if (entrarMantenido != null)
                                h.removeCallbacks(entrarMantenido);
                            if (mantenido) {
                                a.cliente().accion("keyboard.up",
                                        Json.mapa("key", mod[1]), null);
                                mantenidos.remove(mod[1]);
                                if (mods.activo(mod[1])) mods.alternar(mod[1]);
                                mantenido = false;
                            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                                Tema.vibrar(a);
                                boolean activo = mods.alternar(mod[1]);
                                v.announceForAccessibility(mod[0] + (activo
                                        ? " activado para la siguiente tecla"
                                        : " desactivado"));
                            }
                            repintarBarra[0].run();
                            return true;
                        }
                        return false;
                    }
                });
            }
            barra.addView(vista);
        }
        col.addView(barra);
        col.addView(Tema.espacio(a, 8));

        // Zona de ratón: se ajusta al espacio que deja el teclado.
        android.widget.FrameLayout zona = new android.widget.FrameLayout(a);
        zona.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        VistaTrackpad pad = new VistaTrackpad(a);
        pad.setContentDescription("Zona de ratón: un dedo mueve, toque clic "
                + "izquierdo, dos dedos clic derecho, dos dedos deslizando "
                + "rueda, pellizco zoom, mantén y arrastra para arrastrar");
        zona.addView(pad, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (!a.prefs().ayudaCombinadoVista()) {
            final TextView ayuda = Tema.texto(a,
                    "Un dedo mueve · toque = clic · dos dedos = clic derecho\n"
                            + "Dos dedos deslizando = rueda · pellizco = zoom\n"
                            + "Mantén y arrastra = arrastrar · escribe abajo a la vez",
                    13.5f, Tema.humo(), false);
            ayuda.setGravity(Gravity.CENTER);
            ayuda.setPadding(Tema.dp(a, 16), Tema.dp(a, 12),
                    Tema.dp(a, 16), Tema.dp(a, 12));
            android.widget.FrameLayout.LayoutParams alp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER);
            ayuda.setLayoutParams(alp);
            zona.addView(ayuda);
            ayuda.postDelayed(new Runnable() {
                public void run() {
                    ayuda.animate().alpha(0f).setDuration(600)
                            .withEndAction(new Runnable() {
                                public void run() { ayuda.setVisibility(View.GONE); }
                            }).start();
                    a.prefs().marcarAyudaCombinadoVista();
                }
            }, 6000);
        }
        col.addView(zona);
        col.addView(Tema.espacio(a, 8));

        // Indicador + corrector, compacto sobre el teclado del sistema.
        LinearLayout filaEstado = Tema.fila(a);
        filaEstado.setGravity(Gravity.CENTER_VERTICAL);
        filaEstado.setMinimumHeight(Tema.dp(a, 48));
        String nombre = a.prefs().nombrePc();
        TextView indicador = Tema.texto(a, "Escribiendo en vivo en "
                + (nombre == null || nombre.isEmpty() ? "tu PC" : nombre),
                14, Tema.texto(), true);
        indicador.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaEstado.addView(indicador);
        TextView etiquetaCorrector = Tema.texto(a, "Corrector", 13,
                Tema.humo(), false);
        filaEstado.addView(etiquetaCorrector);
        final Switch corrector = new Switch(a);
        corrector.setShowText(false);
        corrector.setMinimumWidth(Tema.dp(a, 56));
        corrector.setMinimumHeight(Tema.dp(a, 48));
        corrector.setContentDescription("Usar el corrector del teclado");
        corrector.setChecked(a.prefs().usarCorrector());
        filaEstado.addView(corrector);
        col.addView(filaEstado);

        // Captura en vivo con corrector (1.0.5), sin Shift pegado.
        final CampoCaptura captura = new CampoCaptura(a);
        captura.setSingleLine(false);
        captura.setMaxLines(1);
        captura.setCursorVisible(false);
        captura.setTextSize(1);
        captura.setTextColor(0x00000000);
        captura.setBackgroundColor(0x00000000);
        captura.setPadding(0, 0, 0, 0);
        captura.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tema.dp(a, 2)));
        aplicarTipoCaptura(captura, a.prefs().usarCorrector());
        captura.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        captura.setContentDescription(
                "Captura de teclado en vivo: lo que escribas va directo a la PC");
        col.addView(captura);

        final boolean[] suprimiendo = {false};
        final Runnable abrirTeclado = new Runnable() {
            public void run() {
                captura.requestFocus();
                captura.setSelection(captura.getText().length());
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    boolean mostrado = imm.showSoftInput(captura,
                            android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    if (!mostrado) {
                        imm.toggleSoftInput(
                                android.view.inputmethod.InputMethodManager.SHOW_FORCED,
                                0);
                    }
                }
            }
        };
        zona.setOnClickListener(null);
        indicador.setClickable(true);
        indicador.setContentDescription(
                "Escribiendo en vivo. Toca para abrir el teclado.");
        indicador.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { abrirTeclado.run(); }
        });
        corrector.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    public void onCheckedChanged(
                            android.widget.CompoundButton boton, boolean activo) {
                        a.prefs().usarCorrector(activo);
                        aplicarTipoCaptura(captura, activo);
                        android.view.inputmethod.InputMethodManager imm =
                                (android.view.inputmethod.InputMethodManager)
                                        a.getSystemService(
                                                Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.restartInput(captura);
                        captura.postDelayed(abrirTeclado, 250);
                        corrector.announceForAccessibility(activo
                                ? "Corrector del teclado activado."
                                : "Corrector desactivado. Escritura literal.");
                    }
                });

        // Enviar una tecla respetando modificadores armados/mantenidos/Fn.
        final java.util.function.Consumer<String> enviarTecla =
                new java.util.function.Consumer<String>() {
                    public void accept(String codigo) {
                        String destino = codigo;
                        if (fnArmado[0]) {
                            String fn = TecladoPc.teclaFn(codigo);
                            if (fn != null) destino = fn;
                            fnArmado[0] = false;
                        }
                        if (!mantenidos.isEmpty()) {
                            a.cliente().accion("keyboard.key",
                                    Json.mapa("key", destino), null);
                        } else {
                            List<String> combo = mods.comboPara(destino);
                            if (combo.size() == 1) {
                                a.cliente().accion("keyboard.key",
                                        Json.mapa("key", destino), null);
                            } else {
                                a.cliente().accion("keyboard.combo",
                                        Json.mapa("keys",
                                                new ArrayList<Object>(combo)),
                                        null);
                            }
                        }
                        repintarBarra[0].run();
                    }
                };

        captura.alBorrarEnVacio(new CampoCaptura.AlBorrarEnVacio() {
            public void borrar(int veces) {
                for (int i = 0; i < veces; i++) enviarTecla.accept("backspace");
            }
        });
        captura.addTextChangedListener(new TextWatcher() {
            private String antes = "";
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
                antes = s.toString();
            }
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (suprimiendo[0]) return;
                String ahora = s.toString();
                for (CapturaEnVivo.Op op : CapturaEnVivo.diff(antes, ahora)) {
                    if ("borrar".equals(op.tipo)) {
                        for (int i = 0; i < op.veces; i++)
                            enviarTecla.accept("backspace");
                    } else if ("enter".equals(op.tipo)) {
                        enviarTecla.accept("enter");
                    } else if (op.texto != null && op.texto.length() == 1
                            && (mods.hayActivos() || !mantenidos.isEmpty()
                                    || fnArmado[0])) {
                        // Combinación mientras escribes: Ctrl+C, Win+D,
                        // Fn+1 = F1… La tecla viaja como código, no texto.
                        String ch = op.texto;
                        String codigo = ch.equals(" ") ? "space"
                                : ch.toLowerCase(Locale.ROOT);
                        enviarTecla.accept(codigo);
                    } else {
                        // Texto normal (incluida la autocorrección que
                        // reescribe la palabra): diff exacto a la PC.
                        if (mods.hayActivos() || fnArmado[0]) {
                            mods.limpiar();
                            fnArmado[0] = false;
                            repintarBarra[0].run();
                        }
                        a.cliente().accion("keyboard.text",
                                Json.mapa("text", op.texto), null);
                    }
                }
                if (ahora.length() > 400
                        && (ahora.endsWith(" ") || ahora.endsWith("\n"))) {
                    int desde = ahora.length() - 160;
                    int corte = ahora.indexOf(' ', desde);
                    if (corte >= 0 && corte + 1 < ahora.length()) {
                        String cola = ahora.substring(corte + 1);
                        suprimiendo[0] = true;
                        captura.setText(cola);
                        captura.setSelection(cola.length());
                        suprimiendo[0] = false;
                    }
                }
            }
            public void afterTextChanged(Editable s) {}
        });
        captura.setOnEditorActionListener(
                new TextView.OnEditorActionListener() {
                    public boolean onEditorAction(TextView v, int actionId,
                                                  android.view.KeyEvent event) {
                        enviarTecla.accept("enter");
                        return true;
                    }
                });

        // El teclado sale solo: escribir y ratón a la vez, sin tocar nada.
        captura.postDelayed(abrirTeclado, 450);

        final VistaConSalida resultado = new VistaConSalida();
        resultado.vista = col;
        resultado.alSalir = new Runnable() {
            public void run() {
                mods.limpiar();
                mantenidos.clear();
                fnArmado[0] = false;
                a.cliente().accion("keyboard.releaseAll", null, null);
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null)
                    imm.hideSoftInputFromWindow(captura.getWindowToken(), 0);
                a.modoCompacto(false);
            }
        };
        a.registrarReconstruccion(new Runnable() {
            public void run() {
                a.cliente().accion("keyboard.releaseAll", null, null);
                VistaConSalida nueva = ratonTeclado(a);
                a.reemplazarActual(nueva.vista, nueva.alSalir);
            }
        });
        return resultado;
    }

    // ================= Pantalla en vivo =================
    // Pantalla completa inmersiva + pellizco para agrandar (1x–5x) + pan,
    // siguiendo trabajando con zoom: clic, clic derecho (pulsación larga
    // sin mover o dos dedos), arrastre (pulsación larga y arrastrar) y
    // rueda (dos dedos deslizando) mapean al punto correcto de la PC con
    // cualquier zoom/pan (TransformacionPantalla, probada con tests).

    public static final class PantallaEnVivo {
        public View vista;
        public Runnable alSalir;
    }

    public static PantallaEnVivo pantalla(final MainActivity a) {
        final PantallaEnVivo resultado = new PantallaEnVivo();
        final android.widget.FrameLayout raiz = new android.widget.FrameLayout(a);
        raiz.setBackgroundColor(0xFF05070A);
        LinearLayout col = a.columna();
        col.setBackgroundColor(Tema.fondo());
        col.setPadding(Tema.dp(a, 16), Tema.dp(a, 8), Tema.dp(a, 16), Tema.dp(a, 16));

        final List<Map<String, Object>> monitores = new ArrayList<Map<String, Object>>();
        final Spinner selector = new Spinner(a);
        selector.setBackground(Tema.redondo(Tema.tarjeta(), 14, a));
        selector.setPadding(Tema.dp(a, 12), Tema.dp(a, 8), Tema.dp(a, 12), Tema.dp(a, 8));
        selector.setContentDescription("Monitor de la PC que se muestra");

        LinearLayout filaControles = Tema.fila(a);
        LinearLayout cajaSelector = a.columna();
        cajaSelector.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cajaSelector.addView(Tema.texto(a, "Monitor", 12.5f, Tema.humo(), true));
        cajaSelector.addView(selector);
        filaControles.addView(cajaSelector);

        final boolean[] corriendo = {false};
        final boolean[] completa = {false};
        final VistaPantalla vistaPantalla = new VistaPantalla(a, monitores, selector);
        final android.widget.Button boton = Tema.boton(a, "Ver pantalla", true, null);
        boton.setContentDescription("Ver la pantalla de la PC en vivo");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Tema.dp(a, 10);
        boton.setLayoutParams(blp);
        filaControles.addView(boton);
        col.addView(filaControles);
        col.addView(Tema.espacio(a, 10));

        final TextView etiquetaCalidad = Tema.texto(a, "Calidad 60 · Escala 60%", 13, Tema.humo(), false);
        col.addView(etiquetaCalidad);
        final SeekBar calidad = new SeekBar(a);
        calidad.setMax(85);
        calidad.setProgress(50); // 10..95
        calidad.setProgressTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        calidad.setThumbTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        calidad.setContentDescription("Calidad de la imagen de la pantalla");
        col.addView(calidad);
        final SeekBar escala = new SeekBar(a);
        escala.setMax(90);
        escala.setProgress(50); // 10..100 %
        escala.setProgressTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        escala.setThumbTintList(android.content.res.ColorStateList.valueOf(Tema.AMBAR));
        escala.setContentDescription("Escala de la imagen de la pantalla");
        col.addView(escala);
        SeekBar.OnSeekBarChangeListener oyente = new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                etiquetaCalidad.setText("Calidad " + (10 + calidad.getProgress())
                        + " · Escala " + (10 + escala.getProgress()) + "%");
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {
                if (corriendo[0]) arrancarPantalla(a, selector, calidad, escala,
                        vistaPantalla.transformacion.zoom());
            }
        };
        calidad.setOnSeekBarChangeListener(oyente);
        escala.setOnSeekBarChangeListener(oyente);
        col.addView(Tema.espacio(a, 8));

        final android.widget.FrameLayout hueco = new android.widget.FrameLayout(a);
        hueco.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        hueco.addView(vistaPantalla, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(hueco);
        col.addView(Tema.espacio(a, 8));

        LinearLayout filaBotones = Tema.fila(a);
        final View botonCompleta = Tema.botonIcono(a, "fullscreen",
                "Pantalla completa", true, null);
        botonCompleta.setContentDescription(
                "Poner la pantalla de la PC a pantalla completa");
        botonCompleta.setMinimumHeight(Tema.dp(a, 56));
        botonCompleta.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        filaBotones.addView(botonCompleta);
        final View botonAjustar = Tema.botonIcono(a, "screen", "Ajustar", false, null);
        botonAjustar.setContentDescription("Ajustar: volver a ver toda la pantalla");
        botonAjustar.setMinimumHeight(Tema.dp(a, 56));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp.leftMargin = Tema.dp(a, 10);
        botonAjustar.setLayoutParams(alp);
        filaBotones.addView(botonAjustar);
        col.addView(filaBotones);
        col.addView(Tema.espacio(a, 8));

        TextView ayuda = Tema.texto(a,
                "Pellizca para agrandar · doble toque alterna zoom · con zoom arrastra para moverte · "
                        + "toque = clic · mantén sin mover = clic derecho · mantén y arrastra = arrastrar en la PC · "
                        + "dos dedos deslizando = rueda",
                12.5f, Tema.humo(), false);
        ayuda.setGravity(Gravity.CENTER);
        col.addView(ayuda);

        // --- Barra de controles de pantalla completa (auto-oculta) ---
        final LinearLayout barraCompleta = Tema.fila(a);
        barraCompleta.setGravity(Gravity.CENTER_VERTICAL);
        barraCompleta.setPadding(Tema.dp(a, 10), Tema.dp(a, 6),
                Tema.dp(a, 10), Tema.dp(a, 6));
        barraCompleta.setBackground(Tema.redondo(0xE612151A, 18, a));
        final TextView indicadorZoom = Tema.texto(a, "1.0×", 15, Tema.AMBAR, true);
        indicadorZoom.setContentDescription("Nivel de zoom actual");
        indicadorZoom.setGravity(Gravity.CENTER);
        indicadorZoom.setMinWidth(Tema.dp(a, 56));
        barraCompleta.addView(indicadorZoom);
        final View ajustarCompleta = Tema.botonIcono(a, "screen", "Ajustar", false, null);
        ajustarCompleta.setContentDescription("Ajustar: volver a ver toda la pantalla");
        ajustarCompleta.setMinimumWidth(Tema.dp(a, 72));
        ajustarCompleta.setMinimumHeight(Tema.dp(a, 56));
        barraCompleta.addView(ajustarCompleta);
        final View salirCompleta = Tema.botonIcono(a, "fullscreen", "Salir", true, null);
        salirCompleta.setContentDescription("Salir de pantalla completa");
        salirCompleta.setMinimumWidth(Tema.dp(a, 72));
        salirCompleta.setMinimumHeight(Tema.dp(a, 56));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Tema.dp(a, 10);
        salirCompleta.setLayoutParams(slp);
        barraCompleta.addView(salirCompleta);
        android.widget.FrameLayout.LayoutParams barraLp =
                new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        barraLp.topMargin = Tema.dp(a, 10);
        barraCompleta.setLayoutParams(barraLp);
        barraCompleta.setVisibility(View.GONE);

        // Lengüeta mínima semitransparente en el borde superior: casi
        // invisible sobre la imagen, al tocarla despliega los controles
        // sin disparar clic en la PC.
        // Área táctil 96x48 dp (accesible), píldora visible de 72x10.
        final android.widget.FrameLayout lengueta =
                new android.widget.FrameLayout(a);
        View pildora = new View(a);
        pildora.setBackground(Tema.redondo(0x66FFB224, 10, a));
        android.widget.FrameLayout.LayoutParams pildoraLp =
                new android.widget.FrameLayout.LayoutParams(
                        Tema.dp(a, 72), Tema.dp(a, 10),
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pildoraLp.topMargin = Tema.dp(a, 6);
        lengueta.addView(pildora, pildoraLp);
        android.widget.FrameLayout.LayoutParams lengLp =
                new android.widget.FrameLayout.LayoutParams(
                        Tema.dp(a, 96), Tema.dp(a, 48),
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lengueta.setLayoutParams(lengLp);
        lengueta.setClickable(true);
        lengueta.setContentDescription(
                "Controles de pantalla completa. Toca para salir o ajustar.");
        lengueta.setVisibility(View.GONE);

        // Pista breve la primera vez, se desvanece sola.
        final TextView pista = Tema.texto(a,
                "Desliza desde arriba o toca la lengüeta para salir",
                14, 0xFFECE9E2, true);
        pista.setGravity(Gravity.CENTER);
        pista.setBackground(Tema.redondo(0xCC12151A, 16, a));
        pista.setPadding(Tema.dp(a, 18), Tema.dp(a, 12),
                Tema.dp(a, 18), Tema.dp(a, 12));
        android.widget.FrameLayout.LayoutParams pistaLp =
                new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pistaLp.topMargin = Tema.dp(a, 84);
        pista.setLayoutParams(pistaLp);
        pista.setVisibility(View.GONE);

        final Handler handlerBarra = new Handler(Looper.getMainLooper());
        final Runnable ocultarBarra = new Runnable() {
            public void run() {
                if (completa[0]) barraCompleta.setVisibility(View.GONE);
            }
        };
        final Runnable mostrarBarra = new Runnable() {
            public void run() {
                if (!completa[0]) return;
                lengueta.setVisibility(View.VISIBLE);
                barraCompleta.setVisibility(View.VISIBLE);
                handlerBarra.removeCallbacks(ocultarBarra);
                handlerBarra.postDelayed(ocultarBarra, 3500);
            }
        };

        // Al cambiar el zoom: indicador y, si hace falta, más resolución
        // del frame (el servidor ya acepta quality/scale en screen.start,
        // sin romper el protocolo). Con zoom alto se pide escala 100% y
        // calidad 80; al volver a 1x se restaura lo elegido en los sliders.
        final boolean[] calidadAlta = {false};
        final Runnable[] pedirCalidad = new Runnable[1];
        vistaPantalla.alCambiarZoom = new Runnable() {
            public void run() {
                float z = vistaPantalla.transformacion.zoom();
                indicadorZoom.setText(String.format(Locale.US, "%.1f×", z));
                if (!corriendo[0]) return;
                boolean alta = z >= 1.8f;
                if (alta == calidadAlta[0]) return;
                calidadAlta[0] = alta;
                if (pedirCalidad[0] != null)
                    handlerBarra.removeCallbacks(pedirCalidad[0]);
                pedirCalidad[0] = new Runnable() {
                    public void run() {
                        if (corriendo[0]) arrancarPantalla(a, selector, calidad,
                                escala, vistaPantalla.transformacion.zoom());
                    }
                };
                handlerBarra.postDelayed(pedirCalidad[0], 600);
            }
        };

        lengueta.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { mostrarBarra.run(); }
        });
vistaPantalla.alTocarBordeSuperior = mostrarBarra;

        final Runnable salirDeCompleta = new Runnable() {
            public void run() {
                if (!completa[0]) return;
                completa[0] = false;
                handlerBarra.removeCallbacks(ocultarBarra);
                barraCompleta.setVisibility(View.GONE);
                lengueta.setVisibility(View.GONE);
                pista.setVisibility(View.GONE);
                // Al salir, el zoom se restablece a 1x (predecible).
                vistaPantalla.transformacion.ajustar();
                vistaPantalla.invalidate();
                a.salirCompleta();
                vistaPantalla.setBackground(Tema.redondo(0xFF05070A, 16, a));
                hueco.addView(vistaPantalla, new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                a.setRequestedOrientation(
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                a.alAtras = null;
            }
        };

        vistaPantalla.alCerrarCortina = salirDeCompleta;
        View.OnClickListener entrarCompleta = new View.OnClickListener() {
            public void onClick(View v) {
                if (completa[0]) return;
                completa[0] = true;
                Tema.vibrar(a);
                // Solo la PC en vivo llenando el teléfono: sin header,
                // sin barra inferior, sin tarjeta ni márgenes.
                vistaPantalla.setBackgroundColor(0xFF000000);
                a.entrarCompleta(vistaPantalla, lengueta, pista, barraCompleta);
                lengueta.setVisibility(View.VISIBLE);
                a.setRequestedOrientation(
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                a.alAtras = salirDeCompleta;
                // La transmisión arranca sola, sin otro toque.
                if (!corriendo[0]) {
                    corriendo[0] = true;
                    boton.setText("Detener");
                    cargarMonitores(a, monitores, selector, new Runnable() {
                        public void run() {
                            arrancarPantalla(a, selector, calidad, escala,
                                    vistaPantalla.transformacion.zoom());
                        }
                    });
                }
                mostrarBarra.run();
                if (!a.prefs().ayudaPantallaVista()) {
                    a.prefs().marcarAyudaPantallaVista();
                    pista.setVisibility(View.VISIBLE);
                    pista.announceForAccessibility(
                            "Pantalla completa. Desliza desde arriba o toca "
                                    + "la lengüeta para salir.");
                    handlerBarra.postDelayed(new Runnable() {
                        public void run() { pista.setVisibility(View.GONE); }
                    }, 4500);
                }
            }
        };
        botonCompleta.setOnClickListener(entrarCompleta);
        salirCompleta.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { salirDeCompleta.run(); }
        });
        View.OnClickListener ajustarClick = new View.OnClickListener() {
            public void onClick(View v) {
                vistaPantalla.transformacion.ajustar();
                vistaPantalla.invalidate();
                if (vistaPantalla.alCambiarZoom != null)
                    vistaPantalla.alCambiarZoom.run();
                mostrarBarra.run();
            }
        };
        botonAjustar.setOnClickListener(ajustarClick);
        ajustarCompleta.setOnClickListener(ajustarClick);

        raiz.addView(col, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        a.setReceptorFrames(new MainActivity.ReceptorFrames() {
            public void frame(Map<String, Object> mensaje) {
                String jpeg = Json.texto(mensaje, "jpeg", "");
                if (jpeg.isEmpty()) return;
                try {
                    byte[] datos = Base64.decode(jpeg, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(datos, 0, datos.length);
                    if (bmp != null) vistaPantalla.ponerBitmap(bmp);
                } catch (Exception ignorado) {}
            }
        });

        boton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (corriendo[0]) {
                    corriendo[0] = false;
                    boton.setText("Ver pantalla");
                    boton.setContentDescription("Ver la pantalla de la PC en vivo");
                    a.cliente().accion("screen.stop", null, null);
                } else {
                    corriendo[0] = true;
                    boton.setText("Detener");
                    boton.setContentDescription("Detener la pantalla en vivo");
                    cargarMonitores(a, monitores, selector, new Runnable() {
                        public void run() {
                            arrancarPantalla(a, selector, calidad, escala,
                                    vistaPantalla.transformacion.zoom());
                        }
                    });
                }
            }
        });
        // La transmisión arranca sola al entrar en Pantalla: nada de
        // esperar otro toque en «Ver pantalla».
        corriendo[0] = true;
        boton.setText("Detener");
        boton.setContentDescription("Detener la pantalla en vivo");
        cargarMonitores(a, monitores, selector, new Runnable() {
            public void run() {
                if (corriendo[0]) arrancarPantalla(a, selector, calidad,
                        escala, vistaPantalla.transformacion.zoom());
            }
        });

        resultado.vista = raiz;
        resultado.alSalir = new Runnable() {
            public void run() {
                salirDeCompleta.run();
                a.setReceptorFrames(null);
                if (corriendo[0]) a.cliente().accion("screen.stop", null, null);
            }
        };
        return resultado;
    }

    private static void cargarMonitores(final MainActivity a,
                                        final List<Map<String, Object>> monitores,
                                        final Spinner selector, final Runnable despues) {
        a.cliente().accion("screen.list", null, new Cliente.Resultado() {
            public void ok(Map<String, Object> datos) {
                monitores.clear();
                for (Object o : Json.lista(datos, "monitors")) {
                    Map<String, Object> m = Json.comoMapa(o);
                    if (m != null) monitores.add(m);
                }
                if (monitores.isEmpty()) {
                    monitores.add(Json.mapa("index", 0, "name", "Pantalla principal",
                            "x", 0, "y", 0, "w", 1920, "h", 1080, "primary", true));
                }
                List<String> nombres = new ArrayList<String>();
                int principal = 0;
                for (int i = 0; i < monitores.size(); i++) {
                    Map<String, Object> m = monitores.get(i);
                    nombres.add(Json.texto(m, "name", "Monitor " + (i + 1))
                            + " (" + (int) Json.numero(m, "w", 0) + "×"
                            + (int) Json.numero(m, "h", 0) + ")");
                    if (Json.bool(m, "primary", false)) principal = i;
                }
                selector.setAdapter(adaptadorMonitores(a, nombres));
                selector.setSelection(principal);
                if (despues != null) despues.run();
            }

            public void error(String mensaje) {
                if (monitores.isEmpty()) {
                    monitores.add(Json.mapa("index", 0, "name", "Pantalla principal",
                            "x", 0, "y", 0, "w", 1920, "h", 1080, "primary", true));
                    selector.setAdapter(adaptadorMonitores(a,
                            java.util.Collections.singletonList("Pantalla principal")));
                }
                if (despues != null) despues.run();
            }
        });
    }

    private static ArrayAdapter<String> adaptadorMonitores(final MainActivity a,
                                                           List<String> nombres) {
        return new ArrayAdapter<String>(a,
                android.R.layout.simple_spinner_dropdown_item, nombres) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convertView, parent);
                t.setTextColor(Tema.texto());
                t.setTextSize(14.5f);
                return t;
            }

            @Override
            public View getDropDownView(int pos, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(pos, convertView, parent);
                t.setTextColor(Tema.texto());
                t.setBackgroundColor(Tema.tarjeta());
                t.setPadding(Tema.dp(a, 16), Tema.dp(a, 12), Tema.dp(a, 16), Tema.dp(a, 12));
                return t;
            }
        };
    }

    private static void arrancarPantalla(MainActivity a, Spinner selector,
                                         SeekBar calidad, SeekBar escala, float zoom) {
        int monitor = Math.max(0, selector.getSelectedItemPosition());
        // Con zoom alto, frame a resolución completa para que se lea el
        // texto agrandado; el protocolo ya lo permite (quality/scale).
        boolean alta = zoom >= 1.8f;
        a.cliente().accion("screen.start", Json.mapa(
                "monitor", monitor,
                "quality", alta ? 80 : 10 + calidad.getProgress(),
                "scale", alta ? 1.0 : (10 + escala.getProgress()) / 100.0,
                "fps", 10), new Cliente.Resultado() {
            public void ok(Map<String, Object> d) {}
            public void error(String m) { a.toastLargo(m); }
        });
    }

    static final class VistaPantalla extends View {
        private final MainActivity a;
        private final List<Map<String, Object>> monitores;
        private final Spinner selector;
        final TransformacionPantalla transformacion = new TransformacionPantalla();
        Runnable alCambiarZoom;
        Runnable alTocarBordeSuperior;
        Runnable alCerrarCortina;
        private Bitmap bitmap;
        private final android.view.ScaleGestureDetector pellizco;

        private float inicioX, inicioY, ultimoX, ultimoY;
        private long inicioMs;
        private boolean movio;
        private boolean arrastrando;      // mouse.down enviado (arrastre PC)
        private boolean pulsacionLarga;   // ya disparó la pulsación larga
        private int maxPunteros;
        private float centroDosX, centroDosY;
        private boolean pellizcando;
        private long ultimoToqueMs;
        private float ultimoToqueX, ultimoToqueY;
        private Runnable clicPendiente;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Runnable tareaPulsacionLarga;
        private long ultimoMoveTo;

        VistaPantalla(final MainActivity a, List<Map<String, Object>> monitores,
                      Spinner selector) {
            super(a);
            this.a = a;
            this.monitores = monitores;
            this.selector = selector;
            setBackground(Tema.redondo(0xFF05070A, 16, a));
            setContentDescription("Pantalla de la PC en vivo. Pellizca para "
                    + "agrandar, arrastra para moverte, toca para hacer clic.");
            pellizco = new android.view.ScaleGestureDetector(a,
                    new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScaleBegin(
                                android.view.ScaleGestureDetector d) {
                            pellizcando = true;
                            cancelarPulsacionLarga();
                            cancelarClicPendiente();
                            return true;
                        }

                        @Override
                        public boolean onScale(android.view.ScaleGestureDetector d) {
                            transformacion.aplicarZoom(d.getScaleFactor(),
                                    d.getFocusX(), d.getFocusY());
                            invalidate();
                            if (alCambiarZoom != null) alCambiarZoom.run();
                            return true;
                        }

                        @Override
                        public void onScaleEnd(android.view.ScaleGestureDetector d) {
                            pellizcando = false;
                        }
                    });
        }

        void ponerBitmap(Bitmap bmp) {
            Bitmap viejo = bitmap;
            bitmap = bmp;
            transformacion.fijarImagen(bmp.getWidth(), bmp.getHeight());
            if (viejo != null && viejo != bmp) viejo.recycle();
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int viejoW, int viejoH) {
            super.onSizeChanged(w, h, viejoW, viejoH);
            transformacion.fijarVista(w, h);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (bitmap == null) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Tema.humo());
                p.setTextSize(Tema.dp(getContext(), 15));
                p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Conectando con tu PC…",
                        getWidth() / 2f, getHeight() / 2f, p);
                return;
            }
            transformacion.fijarVista(getWidth(), getHeight());
            float[] r = transformacion.rectDibujado();
            RectF destino = new RectF(r[0], r[1], r[0] + r[2], r[1] + r[3]);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setFilterBitmap(true);
            canvas.drawBitmap(bitmap, null, destino, p);
        }

        /** Convierte el toque a coordenadas 0..1 de la pantalla virtual. */
        private float[] normalizado(float x, float y) {
            if (bitmap == null) return null;
            transformacion.fijarVista(getWidth(), getHeight());
            float[] f = transformacion.aImagen(x, y);
            float fx = f[0], fy = f[1];
            int sel = Math.max(0, selector.getSelectedItemPosition());
            if (sel < monitores.size() && monitores.size() > 1) {
                Map<String, Object> m = monitores.get(sel);
                double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
                double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
                for (Map<String, Object> mon : monitores) {
                    minX = Math.min(minX, Json.numero(mon, "x", 0));
                    minY = Math.min(minY, Json.numero(mon, "y", 0));
                    maxX = Math.max(maxX, Json.numero(mon, "x", 0) + Json.numero(mon, "w", 0));
                    maxY = Math.max(maxY, Json.numero(mon, "y", 0) + Json.numero(mon, "h", 0));
                }
                double absX = Json.numero(m, "x", 0) + fx * Json.numero(m, "w", 0);
                double absY = Json.numero(m, "y", 0) + fy * Json.numero(m, "h", 0);
                fx = (float) ((absX - minX) / Math.max(1, maxX - minX));
                fy = (float) ((absY - minY) / Math.max(1, maxY - minY));
            }
            return new float[]{fx, fy};
        }

        private void moverA(float x, float y) {
            float[] n = normalizado(x, y);
            if (n == null) return;
            a.cliente().accion("mouse.moveTo", Json.mapa("x", (double) n[0], "y", (double) n[1]), null);
        }

        private void cancelarPulsacionLarga() {
            if (tareaPulsacionLarga != null) {
                handler.removeCallbacks(tareaPulsacionLarga);
                tareaPulsacionLarga = null;
            }
        }

        private void cancelarClicPendiente() {
            if (clicPendiente != null) {
                handler.removeCallbacks(clicPendiente);
                clicPendiente = null;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            pellizco.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    inicioX = ultimoX = e.getX();
                    inicioY = ultimoY = e.getY();
                    inicioMs = System.currentTimeMillis();
                    movio = false;
                    arrastrando = false;
                    pulsacionLarga = false;
                    maxPunteros = 1;
                    // Toque en el borde superior: mostrar controles.
                    if (e.getY() < Tema.dp(getContext(), 40)
                            && alTocarBordeSuperior != null) {
                        alTocarBordeSuperior.run();
                    }
                    final float x = e.getX(), y = e.getY();
                    tareaPulsacionLarga = new Runnable() {
                        public void run() {
                            if (!movio && maxPunteros == 1 && !pellizcando) {
                                pulsacionLarga = true;
                                arrastrando = true;
                                Tema.vibrar(getContext());
                                moverA(x, y);
                                a.cliente().accion("mouse.down",
                                        Json.mapa("button", "left"), null);
                            }
                        }
                    };
                    handler.postDelayed(tareaPulsacionLarga, 450);
                    return true;
                }
                case MotionEvent.ACTION_POINTER_DOWN: {
                    maxPunteros = Math.max(maxPunteros, e.getPointerCount());
                    cancelarPulsacionLarga();
                    cancelarClicPendiente();
                    if (e.getPointerCount() >= 2) {
                        centroDosX = (e.getX(0) + e.getX(1)) / 2f;
                        centroDosY = (e.getY(0) + e.getY(1)) / 2f;
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (e.getPointerCount() >= 2) {
                        // Dos dedos: si no es pellizco, el centro deslizando
                        // es la rueda del ratón en la PC.
                        float cx = (e.getX(0) + e.getX(1)) / 2f;
                        float cy = (e.getY(0) + e.getY(1)) / 2f;
                        float dy = cy - centroDosY;
                        float dx = cx - centroDosX;
                        centroDosX = cx;
                        centroDosY = cy;
                        if (!pellizcando && Math.abs(dy) > 2f) {
                            moverA(cx, cy);
                            a.cliente().accion("mouse.scroll", Json.mapa(
                                    "dy", (double) (-dy / Tema.dp(getContext(), 40)),
                                    "dx", (double) (dx / Tema.dp(getContext(), 40)),
                                    "zoom", false), null);
                        }
                        return true;
                    }
                    float dx = e.getX() - ultimoX;
                    float dy = e.getY() - ultimoY;
                    ultimoX = e.getX();
                    ultimoY = e.getY();
                    if (Math.hypot(e.getX() - inicioX, e.getY() - inicioY)
                            > Tema.dp(getContext(), 10)) {
                        if (!movio) {
                            movio = true;
                            if (!pulsacionLarga) cancelarPulsacionLarga();
                        }
                    }
                    if (alCerrarCortina != null && !arrastrando
                            && GestosPantalla.esCierreDesdeArriba(
                                    inicioY, e.getX() - inicioX,
                                    e.getY() - inicioY, maxPunteros,
                                    Tema.dp(getContext(), 24),
                                    Tema.dp(getContext(), 90))) {
                        cancelarPulsacionLarga();
                        cancelarClicPendiente();
                        alCerrarCortina.run();
                        return true;
                    }
                    if (!movio) return true;
                    long ahora = System.currentTimeMillis();
                    if (arrastrando) {
                        // Arrastre en la PC (ventana, selección) con zoom.
                        if (ahora - ultimoMoveTo > 40) {
                            ultimoMoveTo = ahora;
                            moverA(e.getX(), e.getY());
                        }
                    } else if (transformacion.conZoom()) {
                        // Con zoom, un dedo desplaza la imagen (pan).
                        transformacion.desplazar(dx, dy);
                        invalidate();
                    } else if (ahora - ultimoMoveTo > 40) {
                        ultimoMoveTo = ahora;
                        moverA(e.getX(), e.getY());
                    }
                    return true;
                }
                case MotionEvent.ACTION_POINTER_UP:
                    // Al soltar un dedo del pellizco no debe salir un clic.
                    movio = true;
                    return true;
                case MotionEvent.ACTION_UP: {
                    cancelarPulsacionLarga();
                    long duracion = System.currentTimeMillis() - inicioMs;
                    if (arrastrando) {
                        moverA(e.getX(), e.getY());
                        a.cliente().accion("mouse.up", Json.mapa("button", "left"), null);
                        arrastrando = false;
                        if (!movio) {
                            // Pulsación larga sin mover = clic derecho.
                            a.cliente().accion("mouse.click", Json.mapa(
                                    "button", "right", "count", 1), null);
                        }
                    } else if (!movio && duracion < 400 && maxPunteros >= 2) {
                        // Dos dedos toque = clic derecho.
                        Tema.vibrar(getContext());
                        moverA(e.getX(), e.getY());
                        a.cliente().accion("mouse.click", Json.mapa(
                                "button", "right", "count", 1), null);
                    } else if (!movio && duracion < 400) {
                        long ahora = System.currentTimeMillis();
                        boolean doble = ahora - ultimoToqueMs < 320
                                && Math.hypot(e.getX() - ultimoToqueX,
                                        e.getY() - ultimoToqueY)
                                        < Tema.dp(getContext(), 48);
                        if (doble) {
                            // Doble toque: zoom, sin disparar clic.
                            cancelarClicPendiente();
                            ultimoToqueMs = 0;
                            transformacion.dobleToque(e.getX(), e.getY());
                            invalidate();
                            Tema.vibrar(getContext());
                            if (alCambiarZoom != null) alCambiarZoom.run();
                        } else {
                            ultimoToqueMs = ahora;
                            ultimoToqueX = e.getX();
                            ultimoToqueY = e.getY();
                            final float x = e.getX(), y = e.getY();
                            cancelarClicPendiente();
                            clicPendiente = new Runnable() {
                                public void run() {
                                    clicPendiente = null;
                                    Tema.vibrar(getContext());
                                    moverA(x, y);
                                    a.cliente().accion("mouse.click", Json.mapa(
                                            "button", "left", "count", 1), null);
                                }
                            };
                            handler.postDelayed(clicPendiente, 300);
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    cancelarPulsacionLarga();
                    cancelarClicPendiente();
                    if (arrastrando) {
                        a.cliente().accion("mouse.up", Json.mapa("button", "left"), null);
                        arrastrando = false;
                    }
                    return true;
                default:
                    return true;
            }
        }
    }


    // ================= Archivos =================

    public static View archivos(final MainActivity a) {
        LinearLayout col = a.columna();
        final TextView ruta = Tema.texto(a, "Raíces permitidas", 14, Tema.AMBAR, true);
        col.addView(ruta);
        col.addView(Tema.espacio(a, 10));
        final LinearLayout lista = a.columna();
        final String[] actual = {null};
        final List<String> historial = new ArrayList<String>();

        final Runnable[] cargar = new Runnable[1];
        cargar[0] = new Runnable() {
            public void run() {
                lista.removeAllViews();
                lista.addView(Tema.texto(a, "Cargando…", 14, Tema.humo(), false));
                if (actual[0] == null) {
                    ruta.setText("Raíces permitidas");
                    a.cliente().accion("files.roots", null, new Cliente.Resultado() {
                        public void ok(Map<String, Object> datos) {
                            lista.removeAllViews();
                            List<Object> raices = Json.lista(datos, "roots");
                            if (raices.isEmpty() && datos.get("data") instanceof List)
                                raices = (List<Object>) datos.get("data");
                            if (raices.isEmpty()) {
                                lista.addView(Tema.texto(a,
                                        "La PC no comparte ninguna carpeta todavía. Activa las raíces de archivos en el servidor.",
                                        14.5f, Tema.humo(), false));
                                return;
                            }
                            for (Object o : raices) {
                                Map<String, Object> m = Json.comoMapa(o);
                                final String path = m != null
                                        ? Json.texto(m, "path", Json.texto(m, "name", ""))
                                        : String.valueOf(o);
                                String nombre = m != null
                                        ? Json.texto(m, "name", path) : path;
                                lista.addView(filaArchivo(a, nombre, path, true, null,
                                        new View.OnClickListener() {
                                            public void onClick(View v) {
                                                historial.add(null);
                                                actual[0] = path;
                                                cargar[0].run();
                                            }
                                        }, null));
                            }
                        }
                        public void error(String mensaje) {
                            lista.removeAllViews();
                            lista.addView(Tema.texto(a, mensaje, 14.5f, Tema.humo(), false));
                        }
                    });
                } else {
                    ruta.setText(actual[0]);
                    a.cliente().accion("files.list", Json.mapa("path", actual[0]),
                            new Cliente.Resultado() {
                                public void ok(Map<String, Object> datos) {
                                    lista.removeAllViews();
                                    List<Object> entradas = Json.lista(datos, "entries");
                                    if (entradas.isEmpty()) entradas = Json.lista(datos, "items");
                                    if (entradas.isEmpty()) entradas = Json.lista(datos, "files");
                                    if (entradas.isEmpty() && datos.get("data") instanceof List)
                                        entradas = (List<Object>) datos.get("data");
                                    if (entradas.isEmpty()) {
                                        lista.addView(Tema.texto(a, "Carpeta vacía.",
                                                14.5f, Tema.humo(), false));
                                        return;
                                    }
                                    for (Object o : entradas) {
                                        final Map<String, Object> m = Json.comoMapa(o);
                                        if (m == null) continue;
                                        final String nombre = Json.texto(m, "name", "?");
                                        final String path = Json.texto(m, "path",
                                                unir(actual[0], nombre));
                                        final boolean esDir = Json.bool(m, "dir",
                                                Json.bool(m, "isDir",
                                                        Json.bool(m, "directory",
                                                                "dir".equals(Json.texto(m, "type", "")))));
                                        double tam = Json.numero(m, "size", -1);
                                        String detalle = esDir ? "Carpeta"
                                                : (tam >= 0 ? tamanoLegible(tam) : "Archivo");
                                        lista.addView(filaArchivo(a, nombre, detalle, esDir,
                                                esDir ? null : new View.OnClickListener() {
                                                    public void onClick(View v) {
                                                        opcionesArchivo(a, nombre, path, cargar[0]);
                                                    }
                                                },
                                                new View.OnClickListener() {
                                                    public void onClick(View v) {
                                                        if (esDir) {
                                                            historial.add(actual[0]);
                                                            actual[0] = path;
                                                            cargar[0].run();
                                                        } else {
                                                            opcionesArchivo(a, nombre, path, cargar[0]);
                                                        }
                                                    }
                                                },
                                                new View.OnClickListener() {
                                                    public void onClick(View v) {
                                                        opcionesArchivo(a, nombre, path, cargar[0],
                                                                esDir);
                                                    }
                                                }));
                                    }
                                }
                                public void error(String mensaje) {
                                    lista.removeAllViews();
                                    lista.addView(Tema.texto(a, mensaje, 14.5f, Tema.humo(), false));
                                }
                            });
                }
            }
        };

        LinearLayout barra = Tema.fila(a);
        barra.addView(celda(a, "back", "Atrás", new View.OnClickListener() {
            public void onClick(View v) {
                if (!historial.isEmpty()) {
                    actual[0] = historial.remove(historial.size() - 1);
                    cargar[0].run();
                } else {
                    a.toast("Ya estás en las raíces");
                }
            }
        }));
        barra.addView(celda(a, "refresh", "Actualizar", new View.OnClickListener() {
            public void onClick(View v) { cargar[0].run(); }
        }));
        barra.addView(celda(a, "upload", "Subir", new View.OnClickListener() {
            public void onClick(View v) {
                if (actual[0] == null) {
                    a.toast("Entra primero en una carpeta");
                    return;
                }
                a.pedirArchivo(new MainActivity.ReceptorArchivo() {
                    public void elegido(Uri uri) { subirArchivo(a, uri, actual[0], cargar[0]); }
                });
            }
        }));
        barra.addView(celda(a, "plus", "Carpeta", new View.OnClickListener() {
            public void onClick(View v) {
                if (actual[0] == null) {
                    a.toast("Entra primero en una carpeta");
                    return;
                }
                a.pedirTexto("Nombre de la carpeta nueva", "", new MainActivity.ReceptorTexto() {
                    public void texto(String nombre) {
                        if (nombre.isEmpty()) return;
                        a.cliente().accion("files.mkdir",
                                Json.mapa("path", unir(actual[0], nombre)),
                                resultadoSimple(a, "Carpeta creada", cargar[0]));
                    }
                });
            }
        }));
        col.addView(barra);
        col.addView(Tema.espacio(a, 12));
        col.addView(lista);
        cargar[0].run();
        return a.scroll(col);
    }

    private static String unir(String carpeta, String nombre) {
        if (carpeta.endsWith("\\") || carpeta.endsWith("/")) return carpeta + nombre;
        return carpeta + "\\" + nombre;
    }

    private static String tamanoLegible(double bytes) {
        if (bytes < 1024) return (long) bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024);
        if (bytes < 1024.0 * 1024 * 1024)
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024 * 1024));
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private static View filaArchivo(MainActivity a, String nombre, String detalle, boolean esDir,
                                    View.OnClickListener alTocarDescarga,
                                    View.OnClickListener alTocar,
                                    View.OnClickListener alTocarOpciones) {
        LinearLayout fila = Tema.fila(a);
        fila.setBackground(Tema.tarjetaFondo(a, false));
        fila.setPadding(Tema.dp(a, 14), Tema.dp(a, 10), Tema.dp(a, 8), Tema.dp(a, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Tema.dp(a, 8);
        fila.setLayoutParams(lp);
        fila.setClickable(true);
        fila.setOnClickListener(alTocar);

        LinearLayout caja = new LinearLayout(a);
        caja.setGravity(Gravity.CENTER);
        caja.setBackground(Tema.redondo(Tema.tarjeta2(), 12, a));
        int tamCaja = Tema.dp(a, 46);
        caja.setLayoutParams(new LinearLayout.LayoutParams(tamCaja, tamCaja));
        Iconos.Vista iv = new Iconos.Vista(a, esDir ? "folder" : "text", Tema.AMBAR);
        int tam = Tema.dp(a, 26);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        caja.addView(iv);
        fila.addView(caja);

        LinearLayout textos = a.columna();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(a, 12);
        textos.setLayoutParams(tlp);
        TextView nombreVista = Tema.texto(a, nombre, 15.5f, Tema.texto(), true);
        nombreVista.setMaxLines(2);
        textos.addView(nombreVista);
        textos.addView(Tema.texto(a, detalle, 12.5f, Tema.humo(), false));
        fila.addView(textos);

        if (alTocarOpciones != null) {
            LinearLayout opciones = Tema.botonIcono(a, "sliders", null, false, alTocarOpciones);
            opciones.setContentDescription("Opciones de " + nombre);
            fila.addView(opciones);
        }
        return fila;
    }

    private static Cliente.Resultado resultadoSimple(final MainActivity a, final String ok,
                                                     final Runnable despues) {
        return new Cliente.Resultado() {
            public void ok(Map<String, Object> d) {
                a.toast(ok);
                if (despues != null) despues.run();
            }
            public void error(String m) { a.toastLargo(m); }
        };
    }

    private static void opcionesArchivo(final MainActivity a, final String nombre,
                                        final String path, final Runnable recargar) {
        opcionesArchivo(a, nombre, path, recargar, false);
    }

    private static void opcionesArchivo(final MainActivity a, final String nombre,
                                        final String path, final Runnable recargar,
                                        final boolean esDir) {
        List<String> opciones = new ArrayList<String>();
        if (!esDir) opciones.add("Descargar al teléfono");
        opciones.add("Abrir en la PC");
        opciones.add("Renombrar");
        opciones.add("Borrar");
        final String[] arr = opciones.toArray(new String[0]);
        a.crearDialogo()
                .setTitle(nombre)
                .setItems(arr, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int cual) {
                        String opcion = arr[cual];
                        if (opcion.startsWith("Descargar")) {
                            descargarArchivo(a, nombre, path);
                        } else if (opcion.startsWith("Abrir")) {
                            a.cliente().accion("files.open", Json.mapa("path", path),
                                    resultadoSimple(a, "Abierto en la PC", null));
                        } else if (opcion.equals("Renombrar")) {
                            a.pedirTexto("Nuevo nombre", nombre, new MainActivity.ReceptorTexto() {
                                public void texto(String nuevo) {
                                    if (nuevo.isEmpty() || nuevo.equals(nombre)) return;
                                    a.cliente().accion("files.rename",
                                            Json.mapa("path", path, "newName", nuevo),
                                            resultadoSimple(a, "Renombrado", recargar));
                                }
                            });
                        } else if (opcion.equals("Borrar")) {
                            a.confirmar("Borrar en la PC",
                                    "Se borrará «" + nombre + "» de la computadora. No se puede deshacer desde aquí.",
                                    new Runnable() {
                                        public void run() {
                                            a.cliente().accion("files.delete",
                                                    Json.mapa("path", path),
                                                    resultadoSimple(a, "Borrado", recargar));
                                        }
                                    });
                        }
                    }
                })
                .show();
    }

    private static void descargarArchivo(final MainActivity a, final String nombre, String path) {
        a.toast("Descargando " + nombre + "…");
        a.cliente().accion("files.download", Json.mapa("path", path), new Cliente.Resultado() {
            public void ok(final Map<String, Object> datos) {
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            String b64 = Json.texto(datos, "base64", "");
                            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                            String nombreFinal = Json.texto(datos, "name", nombre);
                            guardarEnDescargas(a, nombreFinal, bytes);
                            a.runOnUiThread(new Runnable() {
                                public void run() {
                                    a.toastLargo("Guardado en Descargas: " + nombreFinal);
                                }
                            });
                        } catch (final Exception e) {
                            a.runOnUiThread(new Runnable() {
                                public void run() {
                                    a.toastLargo("No se pudo guardar: " + e.getMessage());
                                }
                            });
                        }
                    }
                }).start();
            }
            public void error(String mensaje) { a.toastLargo(mensaje); }
        });
    }

    private static void guardarEnDescargas(Context ctx, String nombre, byte[] bytes)
            throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues valores = new ContentValues();
            valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
            valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = ctx.getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
            if (uri == null) throw new Exception("MediaStore rechazó el archivo");
            OutputStream out = ctx.getContentResolver().openOutputStream(uri);
            if (out == null) throw new Exception("No se pudo abrir el destino");
            out.write(bytes);
            out.close();
        } else {
            File carpeta = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            if (!carpeta.exists()) carpeta.mkdirs();
            File destino = new File(carpeta, nombre);
            FileOutputStream out = new FileOutputStream(destino);
            out.write(bytes);
            out.close();
        }
    }

    private static void subirArchivo(final MainActivity a, final Uri uri, final String carpeta,
                                     final Runnable recargar) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String nombre = "archivo";
                    Cursor cursor = a.getContentResolver().query(uri,
                            new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                    if (cursor != null) {
                        if (cursor.moveToFirst()) nombre = cursor.getString(0);
                        cursor.close();
                    }
                    InputStream in = a.getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("No se pudo leer el archivo elegido");
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] bufer = new byte[65536];
                    int leidos;
                    while ((leidos = in.read(bufer)) > 0) {
                        bos.write(bufer, 0, leidos);
                        if (bos.size() > 25 * 1024 * 1024)
                            throw new Exception("El archivo pasa de 25 MB, el tope del protocolo");
                    }
                    in.close();
                    final String nombreFinal = nombre;
                    String b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                    a.runOnUiThread(new Runnable() {
                        public void run() { a.toast("Subiendo " + nombreFinal + "…"); }
                    });
                    a.cliente().accion("files.upload",
                            Json.mapa("path", carpeta, "name", nombreFinal, "base64", b64),
                            resultadoSimple(a, "Subido: " + nombreFinal, recargar));
                } catch (final Exception e) {
                    a.runOnUiThread(new Runnable() {
                        public void run() { a.toastLargo(e.getMessage()); }
                    });
                }
            }
        }).start();
    }

    // ================= Sistema =================

    public static View sistema(final MainActivity a, String seccionInicial) {
        LinearLayout col = a.columna();
        final String[] secciones = {"Procesos", "Ventanas", "Rendimiento", "Portapapeles", "Comando"};
        final String[] activa = {seccionInicial};
        final LinearLayout contenido = a.columna();
        final Runnable[] reconstruir = new Runnable[1];
        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable[] autoRefresco = new Runnable[1];

        android.widget.HorizontalScrollView scrollChips = new android.widget.HorizontalScrollView(a);
        scrollChips.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = Tema.fila(a);
        scrollChips.addView(chips);
        col.addView(scrollChips);
        col.addView(Tema.espacio(a, 12));
        col.addView(contenido);

        reconstruir[0] = new Runnable() {
            public void run() {
                if (autoRefresco[0] != null) handler.removeCallbacks(autoRefresco[0]);
                chips.removeAllViews();
                for (final String s : secciones) {
                    boolean esActiva = s.equals(activa[0]);
                    TextView chip = Tema.texto(a, s, 13.5f,
                            esActiva ? Tema.SOBRE_AMBAR : Tema.texto(), esActiva);
                    chip.setPadding(Tema.dp(a, 14), Tema.dp(a, 8), Tema.dp(a, 14), Tema.dp(a, 8));
                    chip.setBackground(Tema.conRipple(a,
                            esActiva ? Tema.AMBAR : Tema.tarjeta(), 20));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.rightMargin = Tema.dp(a, 8);
                    chip.setLayoutParams(lp);
                    chip.setClickable(true);
                    chip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            activa[0] = s;
                            reconstruir[0].run();
                        }
                    });
                    chips.addView(chip);
                }
                contenido.removeAllViews();
                switch (activa[0]) {
                    case "Procesos": seccionProcesos(a, contenido); break;
                    case "Ventanas": seccionVentanas(a, contenido); break;
                    case "Rendimiento":
                        seccionRendimiento(a, contenido, handler, autoRefresco);
                        break;
                    case "Portapapeles": seccionPortapapeles(a, contenido); break;
                    default: seccionComando(a, contenido); break;
                }
            }
        };
        reconstruir[0].run();
        return a.scroll(col);
    }

    private static void cargando(MainActivity a, LinearLayout contenido) {
        contenido.addView(Tema.texto(a, "Cargando…", 14, Tema.humo(), false));
    }

    private static void errorEn(MainActivity a, LinearLayout contenido, String mensaje) {
        contenido.removeAllViews();
        contenido.addView(Tema.texto(a, mensaje, 14.5f, Tema.humo(), false));
    }

    private static void seccionProcesos(final MainActivity a, final LinearLayout contenido) {
        cargando(a, contenido);
        a.cliente().accion("process.list", null, new Cliente.Resultado() {
            public void ok(Map<String, Object> datos) {
                contenido.removeAllViews();
                List<Object> procesos = Json.lista(datos, "processes");
                if (procesos.isEmpty() && datos.get("data") instanceof List)
                    procesos = (List<Object>) datos.get("data");
                if (procesos.isEmpty()) {
                    contenido.addView(Tema.texto(a, "La PC no devolvió procesos.",
                            14.5f, Tema.humo(), false));
                }
                for (Object o : procesos) {
                    final Map<String, Object> p = Json.comoMapa(o);
                    if (p == null) continue;
                    final String nombre = Json.texto(p, "name", "?");
                    final int pid = (int) Json.numero(p, "pid", 0);
                    String detalle = "PID " + pid;
                    if (p.containsKey("cpuPercent"))
                        detalle += " · CPU " + String.format(Locale.ROOT, "%.1f%%",
                                Json.numero(p, "cpuPercent", 0));
                    if (p.containsKey("memoryMB"))
                        detalle += " · " + (long) Json.numero(p, "memoryMB", 0) + " MB";
                    LinearLayout fila = filaSimple(a, "task", nombre, detalle);
                    LinearLayout matar = Tema.botonIcono(a, "x", null, false,
                            new View.OnClickListener() {
                                public void onClick(View v) {
                                    a.confirmar("Terminar proceso",
                                            "Se terminará «" + nombre + "» (PID " + pid
                                                    + ") en la PC. Lo no guardado se puede perder.",
                                            new Runnable() {
                                                public void run() {
                                                    a.cliente().accion("process.kill",
                                                            Json.mapa("pid", pid),
                                                            resultadoSimple(a, "Proceso terminado",
                                                                    new Runnable() {
                                                                        public void run() {
                                                                            seccionProcesos(a, contenido);
                                                                        }
                                                                    }));
                                                }
                                            });
                                }
                            });
                    matar.setContentDescription("Terminar " + nombre);
                    fila.addView(matar);
                    contenido.addView(fila);
                }
                contenido.addView(botonActualizar(a, new View.OnClickListener() {
                    public void onClick(View v) { seccionProcesos(a, contenido); }
                }));
            }

            public void error(String mensaje) { errorEn(a, contenido, mensaje); }
        });
    }

    private static void seccionVentanas(final MainActivity a, final LinearLayout contenido) {
        cargando(a, contenido);
        a.cliente().accion("window.list", null, new Cliente.Resultado() {
            public void ok(Map<String, Object> datos) {
                contenido.removeAllViews();
                List<Object> ventanas = Json.lista(datos, "windows");
                if (ventanas.isEmpty() && datos.get("data") instanceof List)
                    ventanas = (List<Object>) datos.get("data");
                if (ventanas.isEmpty()) {
                    contenido.addView(Tema.texto(a, "No hay ventanas visibles en la PC.",
                            14.5f, Tema.humo(), false));
                }
                for (Object o : ventanas) {
                    final Map<String, Object> w = Json.comoMapa(o);
                    if (w == null) continue;
                    final String titulo = Json.texto(w, "title", Json.texto(w, "name", "?"));
                    final Object handle = w.get("handle");
                    LinearLayout tarjeta = Tema.tarjeta(a);
                    tarjeta.addView(Tema.texto(a, titulo, 15.5f, Tema.texto(), true));
                    tarjeta.addView(Tema.espacio(a, 10));
                    LinearLayout botones = Tema.fila(a);
                    botones.addView(celda(a, "check", "Enfocar", accionVentana(a, "window.focus", handle, contenido)));
                    botones.addView(celda(a, "scroll", "Minimizar", accionVentana(a, "window.minimize", handle, contenido)));
                    botones.addView(celda(a, "expand", "Maximizar", accionVentana(a, "window.maximize", handle, contenido)));
                    botones.addView(celda(a, "x", "Cerrar", new View.OnClickListener() {
                        public void onClick(View v) {
                            a.confirmar("Cerrar ventana",
                                    "Se cerrará «" + titulo + "» en la PC.",
                                    new Runnable() {
                                        public void run() {
                                            a.cliente().accion("window.close",
                                                    Json.mapa("handle", handle),
                                                    resultadoSimple(a, "Ventana cerrada",
                                                            new Runnable() {
                                                                public void run() {
                                                                    seccionVentanas(a, contenido);
                                                                }
                                                            }));
                                        }
                                    });
                        }
                    }));
                    tarjeta.addView(botones);
                    contenido.addView(tarjeta);
                }
                contenido.addView(botonActualizar(a, new View.OnClickListener() {
                    public void onClick(View v) { seccionVentanas(a, contenido); }
                }));
            }

            public void error(String mensaje) { errorEn(a, contenido, mensaje); }
        });
    }

    private static View.OnClickListener accionVentana(final MainActivity a, final String accion,
                                                      final Object handle,
                                                      final LinearLayout contenido) {
        return new View.OnClickListener() {
            public void onClick(View v) {
                Tema.vibrar(a);
                a.cliente().accion(accion, Json.mapa("handle", handle),
                        resultadoSimple(a, "Hecho", null));
            }
        };
    }

    private static void seccionRendimiento(final MainActivity a, final LinearLayout contenido,
                                           final Handler handler, final Runnable[] autoRefresco) {
        cargando(a, contenido);
        a.cliente().accion("system.performance", null, new Cliente.Resultado() {
            public void ok(Map<String, Object> d) {
                contenido.removeAllViews();
                double cpu = Json.numero(d, "cpuPercent", 0);
                double ramUsada = Json.numero(d, "ramUsedMB", 0);
                double ramTotal = Json.numero(d, "ramTotalMB", 0);
                contenido.addView(tarjetaBarra(a, "Procesador",
                        String.format(Locale.ROOT, "%.0f%%", cpu), cpu / 100.0));
                if (ramTotal > 0) {
                    contenido.addView(tarjetaBarra(a, "Memoria",
                            String.format(Locale.ROOT, "%.1f de %.1f GB",
                                    ramUsada / 1024, ramTotal / 1024),
                            ramUsada / ramTotal));
                }
                LinearLayout red = Tema.tarjeta(a);
                red.addView(Tema.texto(a, "Red y tiempo encendida", 15.5f, Tema.texto(), true));
                red.addView(Tema.espacio(a, 6));
                red.addView(Tema.texto(a, "Descarga: "
                        + String.format(Locale.ROOT, "%.0f KB/s", Json.numero(d, "netDownKBs", 0))
                        + " · Subida: "
                        + String.format(Locale.ROOT, "%.0f KB/s", Json.numero(d, "netUpKBs", 0)),
                        14, Tema.humo(), false));
                long uptime = (long) Json.numero(d, "uptimeSec", 0);
                if (uptime > 0) {
                    red.addView(Tema.texto(a, "Encendida desde hace "
                            + (uptime / 3600) + " h " + ((uptime % 3600) / 60) + " min",
                            14, Tema.humo(), false));
                }
                contenido.addView(red);
                for (Object o : Json.lista(d, "disks")) {
                    Map<String, Object> disco = Json.comoMapa(o);
                    if (disco == null) continue;
                    double libre = Json.numero(disco, "freeGB", 0);
                    double total = Json.numero(disco, "totalGB", 0);
                    if (total > 0) {
                        contenido.addView(tarjetaBarra(a,
                                "Disco " + Json.texto(disco, "name", ""),
                                String.format(Locale.ROOT, "%.0f GB libres de %.0f GB",
                                        libre, total),
                                1 - libre / total));
                    }
                }
                contenido.addView(botonActualizar(a, new View.OnClickListener() {
                    public void onClick(View v) {
                        seccionRendimiento(a, contenido, handler, autoRefresco);
                    }
                }));
                autoRefresco[0] = new Runnable() {
                    public void run() {
                        if (contenido.isAttachedToWindow())
                            seccionRendimiento(a, contenido, handler, autoRefresco);
                    }
                };
                handler.postDelayed(autoRefresco[0], 4000);
            }

            public void error(String mensaje) { errorEn(a, contenido, mensaje); }
        });
    }

    private static View tarjetaBarra(MainActivity a, String titulo, String valor, double fraccion) {
        LinearLayout tarjeta = Tema.tarjeta(a);
        LinearLayout fila = Tema.fila(a);
        TextView t = Tema.texto(a, titulo, 15.5f, Tema.texto(), true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fila.addView(t);
        fila.addView(Tema.texto(a, valor, 14, Tema.AMBAR, true));
        tarjeta.addView(fila);
        tarjeta.addView(Tema.espacio(a, 10));
        LinearLayout barraFondo = new LinearLayout(a);
        barraFondo.setBackground(Tema.redondo(Tema.tarjeta2(), 6, a));
        barraFondo.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tema.dp(a, 12)));
        View relleno = new View(a);
        double f = Math.max(0.02, Math.min(1, fraccion));
        relleno.setBackground(Tema.redondo(f > 0.9 ? Tema.ROJO : Tema.AMBAR, 6, a));
        relleno.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, (float) f));
        barraFondo.addView(relleno);
        View resto = new View(a);
        resto.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, (float) (1 - f)));
        barraFondo.addView(resto);
        tarjeta.addView(barraFondo);
        return tarjeta;
    }

    private static void seccionPortapapeles(final MainActivity a, final LinearLayout contenido) {
        LinearLayout tarjeta = Tema.tarjeta(a);
        tarjeta.addView(Tema.texto(a, "Portapapeles de la PC", 15.5f, Tema.texto(), true));
        tarjeta.addView(Tema.espacio(a, 8));
        final TextView textoPc = Tema.texto(a, "Toca «Leer de la PC»…", 14.5f, Tema.humo(), false);
        textoPc.setTextIsSelectable(true);
        tarjeta.addView(textoPc);
        tarjeta.addView(Tema.espacio(a, 12));
        LinearLayout botones = Tema.fila(a);
        botones.addView(celda(a, "download", "Leer de la PC", new View.OnClickListener() {
            public void onClick(View v) {
                a.cliente().accion("clipboard.get", null, new Cliente.Resultado() {
                    public void ok(Map<String, Object> d) {
                        String texto = Json.texto(d, "text", "");
                        textoPc.setText(texto.isEmpty() ? "(vacío)" : texto);
                        textoPc.setTextColor(Tema.texto());
                    }
                    public void error(String m) { a.toastLargo(m); }
                });
            }
        }));
        botones.addView(celda(a, "clipboard", "Copiar al teléfono", new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(
                        Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Piloto-PC",
                            textoPc.getText().toString()));
                    a.toast("Copiado al portapapeles del teléfono");
                }
            }
        }));
        tarjeta.addView(botones);
        contenido.addView(tarjeta);

        LinearLayout tarjetaEnviar = Tema.tarjeta(a);
        tarjetaEnviar.addView(Tema.texto(a, "Enviar texto al portapapeles de la PC",
                15.5f, Tema.texto(), true));
        tarjetaEnviar.addView(Tema.espacio(a, 10));
        final EditText campo = Tema.campo(a, "Texto…", false, false);
        campo.setSingleLine(false);
        campo.setMinLines(3);
        campo.setGravity(Gravity.TOP);
        tarjetaEnviar.addView(campo);
        tarjetaEnviar.addView(Tema.espacio(a, 10));
        LinearLayout botones2 = Tema.fila(a);
        botones2.addView(celda(a, "clipboard", "Pegar del teléfono", new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(
                        Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip()
                        && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence texto = cm.getPrimaryClip().getItemAt(0).coerceToText(a);
                    campo.setText(texto == null ? "" : texto.toString());
                } else {
                    a.toast("El portapapeles del teléfono está vacío");
                }
            }
        }));
        botones2.addView(celda(a, "upload", "Enviar a la PC", new View.OnClickListener() {
            public void onClick(View v) {
                a.cliente().accion("clipboard.set",
                        Json.mapa("text", campo.getText().toString()),
                        resultadoSimple(a, "Portapapeles de la PC actualizado", null));
            }
        }));
        tarjetaEnviar.addView(botones2);
        contenido.addView(tarjetaEnviar);
    }

    private static void seccionComando(final MainActivity a, final LinearLayout contenido) {
        contenido.addView(Tema.texto(a,
                "Solo funciona si en la PC está activada la ejecución de comandos en ajustes. "
                        + "Si no, el servidor lo rechaza y verás el aviso.",
                13.5f, Tema.humo(), false));
        contenido.addView(Tema.espacio(a, 12));
        final EditText campo = Tema.campo(a, "Comando, por ejemplo: ipconfig", false, false);
        contenido.addView(campo);
        contenido.addView(Tema.espacio(a, 10));
        final TextView salida = Tema.texto(a, "", 13.5f, Tema.texto(), false);
        salida.setTypeface(android.graphics.Typeface.MONOSPACE);
        salida.setTextIsSelectable(true);
        contenido.addView(Tema.boton(a, "Ejecutar en la PC", true, new View.OnClickListener() {
            public void onClick(View v) {
                String comando = campo.getText().toString().trim();
                if (comando.isEmpty()) { a.toast("Escribe un comando"); return; }
                salida.setText("Ejecutando…");
                a.cliente().accion("command.run", Json.mapa("command", comando),
                        new Cliente.Resultado() {
                            public void ok(Map<String, Object> d) {
                                String texto = Json.texto(d, "output",
                                        Json.texto(d, "stdout",
                                                Json.texto(d, "result",
                                                        Json.texto(d, "text", ""))));
                                salida.setText(texto.isEmpty()
                                        ? "(sin salida)" : texto);
                            }
                            public void error(String m) {
                                salida.setText("");
                                a.toastLargo(m);
                            }
                        });
            }
        }));
        contenido.addView(Tema.espacio(a, 14));
        LinearLayout tarjetaSalida = Tema.tarjeta(a);
        tarjetaSalida.addView(Tema.texto(a, "Salida", 13, Tema.AMBAR, true));
        tarjetaSalida.addView(Tema.espacio(a, 8));
        tarjetaSalida.addView(salida);
        contenido.addView(tarjetaSalida);
    }

    private static LinearLayout filaSimple(MainActivity a, String icono, String titulo,
                                           String detalle) {
        LinearLayout fila = Tema.fila(a);
        fila.setBackground(Tema.tarjetaFondo(a, false));
        fila.setPadding(Tema.dp(a, 14), Tema.dp(a, 10), Tema.dp(a, 8), Tema.dp(a, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Tema.dp(a, 8);
        fila.setLayoutParams(lp);
        Iconos.Vista iv = new Iconos.Vista(a, icono, Tema.AMBAR);
        int tam = Tema.dp(a, 26);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        fila.addView(iv);
        LinearLayout textos = a.columna();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(a, 12);
        textos.setLayoutParams(tlp);
        TextView t = Tema.texto(a, titulo, 15, Tema.texto(), true);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textos.addView(t);
        textos.addView(Tema.texto(a, detalle, 12.5f, Tema.humo(), false));
        fila.addView(textos);
        return fila;
    }

    private static View botonActualizar(MainActivity a, View.OnClickListener click) {
        View b = Tema.boton(a, "Actualizar", false, click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Tema.dp(a, 6);
        b.setLayoutParams(lp);
        return b;
    }

    // ================= Lanzador =================

    public static View lanzador(final MainActivity a) {
        LinearLayout col = a.columna();
        col.addView(Tema.texto(a,
                "Abre un programa por su nombre o ruta, o una dirección web, en la PC.",
                13.5f, Tema.humo(), false));
        col.addView(Tema.espacio(a, 12));
        final EditText campo = Tema.campo(a, "notepad, vlc, https://…", false, false);
        col.addView(campo);
        col.addView(Tema.espacio(a, 10));
        col.addView(Tema.boton(a, "Abrir en la PC", true, new View.OnClickListener() {
            public void onClick(View v) {
                String destino = campo.getText().toString().trim();
                if (destino.isEmpty()) { a.toast("Escribe qué quieres abrir"); return; }
                Tema.vibrar(a);
                a.cliente().accion("launch", Json.mapa("target", destino),
                        resultadoSimple(a, "Abriendo en la PC…", null));
            }
        }));
        col.addView(Tema.tituloSeccion(a, "Frecuentes"));
        String[][] frecuentes = {
                {"Bloc de notas", "notepad"}, {"Explorador", "explorer"},
                {"Calculadora", "calc"}, {"Paint", "mspaint"},
                {"Administrador de tareas", "taskmgr"}, {"YouTube", "https://www.youtube.com"},
        };
        for (int i = 0; i < frecuentes.length; i += 2) {
            LinearLayout fila = Tema.fila(a);
            for (int j = i; j < Math.min(i + 2, frecuentes.length); j++) {
                final String destino = frecuentes[j][1];
                fila.addView(celda(a, "launch", frecuentes[j][0], new View.OnClickListener() {
                    public void onClick(View v) {
                        Tema.vibrar(a);
                        a.cliente().accion("launch", Json.mapa("target", destino),
                                resultadoSimple(a, "Abriendo en la PC…", null));
                    }
                }));
            }
            col.addView(fila);
            col.addView(Tema.espacio(a, 10));
        }
        return a.scroll(col);
    }
}
