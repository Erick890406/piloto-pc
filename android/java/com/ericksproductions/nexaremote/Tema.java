package com.ericksproductions.nexaremote;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Paleta Nexa: negro profundo + ámbar (oscuro por defecto) y tema claro
 * alternativo. Ayudas para construir la interfaz por código con tarjetas
 * redondeadas y profundidad, sin layouts XML salvo widget/notificación.
 */
public final class Tema {
    public static boolean claro = false;

    public static int fondo()      { return claro ? 0xFFF4F1EA : 0xFF0B0D10; }
    public static int superficie() { return claro ? 0xFFFFFFFF : 0xFF12151A; }
    public static int tarjeta()    { return claro ? 0xFFFFFFFF : 0xFF1A1E25; }
    public static int tarjeta2()   { return claro ? 0xFFEDE8DC : 0xFF222833; }
    public static int texto()      { return claro ? 0xFF191C20 : 0xFFECE9E2; }
    public static int humo()       { return claro ? 0xFF5C646E : 0xFF9AA3AD; }
    public static int borde()      { return claro ? 0xFFDDD5C4 : 0xFF2A3038; }
    public static final int AMBAR = 0xFFFFB224;
    public static final int AMBAR_BRILLO = 0xFFFFCF5C;
    public static final int SOBRE_AMBAR = 0xFF1A1206;
    public static final int VERDE = 0xFF3ECF6E;
    public static final int ROJO = 0xFFE5534B;

    private Tema() {}

    public static int dp(Context ctx, float valor) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, valor, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable redondo(int color, float radioDp, Context ctx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(ctx, radioDp));
        return g;
    }

    public static GradientDrawable tarjetaFondo(Context ctx, boolean acento) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                claro ? new int[]{0xFFFFFFFF, 0xFFF7F3EA}
                      : new int[]{0xFF1E242E, 0xFF14181F});
        g.setCornerRadius(dp(ctx, 18));
        g.setStroke(dp(ctx, 1), acento ? AMBAR : borde());
        return g;
    }

    public static android.graphics.drawable.Drawable conRipple(Context ctx, int colorFondo, float radioDp) {
        GradientDrawable base = redondo(colorFondo, radioDp, ctx);
        GradientDrawable mascara = redondo(Color.WHITE, radioDp, ctx);
        return new RippleDrawable(ColorStateList.valueOf(
                Color.argb(70, Color.red(AMBAR), Color.green(AMBAR), Color.blue(AMBAR))), base, mascara);
    }

    public static TextView texto(Context ctx, String s, float sp, int color, boolean negrita) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (negrita) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.12f);
        return t;
    }

    public static TextView tituloSeccion(Context ctx, String s) {
        TextView t = texto(ctx, s, 13, AMBAR, true);
        t.setAllCaps(true);
        t.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 20);
        lp.bottomMargin = dp(ctx, 8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Botón premium con icono vectorial propio centrado por construcción. */
    public static LinearLayout botonIcono(Context ctx, String icono, String etiqueta,
                                          boolean acento, View.OnClickListener click) {
        LinearLayout b = new LinearLayout(ctx);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(ctx, 4), dp(ctx, 12), dp(ctx, 4), dp(ctx, 12));
        b.setBackground(conRipple(ctx, acento ? AMBAR : tarjeta(), 16));
        b.setClickable(true);
        b.setFocusable(true);
        Iconos.Vista iv = new Iconos.Vista(ctx, icono, acento ? SOBRE_AMBAR : AMBAR);
        int tam = dp(ctx, 30);
        iv.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
        b.addView(iv);
        if (etiqueta != null && !etiqueta.isEmpty()) {
            TextView t = texto(ctx, etiqueta, 12.5f, acento ? SOBRE_AMBAR : texto(), false);
            t.setGravity(Gravity.CENTER);
            // Nunca partir la palabra («Multimedi/a» en captura real):
            // una línea y tamaño que se ajusta a la celda.
            t.setSingleLine(true);
            t.setMaxLines(1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setAutoSizeTextTypeUniformWithConfiguration(
                    9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(ctx, 6);
            t.setLayoutParams(lp);
            b.addView(t);
        }
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    public static Button boton(Context ctx, String s, boolean acento, View.OnClickListener click) {
        Button b = new Button(ctx);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(acento ? SOBRE_AMBAR : texto());
        b.setBackground(conRipple(ctx, acento ? AMBAR : tarjeta2(), 14));
        b.setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 12));
        b.setMinHeight(dp(ctx, 48));
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    public static EditText campo(Context ctx, String pista, boolean numerico, boolean clave) {
        EditText e = new EditText(ctx);
        e.setHint(pista);
        e.setHintTextColor(humo());
        e.setTextColor(texto());
        e.setTextSize(16);
        e.setBackground(redondo(superficie(), 14, ctx));
        e.setPadding(dp(ctx, 16), dp(ctx, 13), dp(ctx, 16), dp(ctx, 13));
        e.setSingleLine(true);
        int tipo = android.text.InputType.TYPE_CLASS_TEXT;
        if (numerico) tipo = android.text.InputType.TYPE_CLASS_NUMBER;
        if (clave) tipo = android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;
        e.setInputType(tipo);
        return e;
    }

    public static LinearLayout tarjeta(Context ctx) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(tarjetaFondo(ctx, false));
        c.setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16));
        c.setElevation(dp(ctx, 3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 12);
        c.setLayoutParams(lp);
        return c;
    }

    public static LinearLayout fila(Context ctx) {
        LinearLayout f = new LinearLayout(ctx);
        f.setOrientation(LinearLayout.HORIZONTAL);
        f.setGravity(Gravity.CENTER_VERTICAL);
        return f;
    }

    public static View espacio(Context ctx, int altoDp) {
        View v = new View(ctx);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(ctx, altoDp)));
        return v;
    }

    public static void vibrar(Context ctx) {
        try {
            if (!new Prefs(ctx).haptica()) return;
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(14, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignorado) {}
    }
}
