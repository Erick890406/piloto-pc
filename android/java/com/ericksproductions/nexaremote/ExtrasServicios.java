package com.ericksproductions.nexaremote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.ConsumerIrManager;
import android.os.Build;
import android.os.IBinder;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Pausa automática en llamada (opcional, con permiso READ_PHONE_STATE). */
final class PausaLlamada {
    private static boolean registrado;
    private static boolean yaPausadoEnEstaLlamada;

    private PausaLlamada() {}

    static synchronized void registrar(final Context ctx) {
        if (registrado) return;
        if (!new Prefs(ctx).pausaLlamada()) return;
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        final TelephonyManager tm = (TelephonyManager) ctx.getSystemService(
                Context.TELEPHONY_SERVICE);
        if (tm == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                tm.registerTelephonyCallback(ctx.getMainExecutor(),
                        new OyenteLlamada(ctx.getApplicationContext()));
            } else {
                tm.listen(new PhoneStateListener() {
                    @Override
                    public void onCallStateChanged(int estado, String numero) {
                        alCambiarEstado(ctx, estado);
                    }
                }, PhoneStateListener.LISTEN_CALL_STATE);
            }
            registrado = true;
        } catch (Exception ignorado) {}
    }

    static final class OyenteLlamada extends TelephonyCallback
            implements TelephonyCallback.CallStateListener {
        private final Context ctx;
        OyenteLlamada(Context ctx) { this.ctx = ctx; }
        public void onCallStateChanged(int estado) { alCambiarEstado(ctx, estado); }
    }

    private static void alCambiarEstado(Context ctx, int estado) {
        if (!new Prefs(ctx).pausaLlamada()) return;
        if (estado == TelephonyManager.CALL_STATE_RINGING
                || estado == TelephonyManager.CALL_STATE_OFFHOOK) {
            if (!yaPausadoEnEstaLlamada && Cliente.get(ctx).conectado()) {
                yaPausadoEnEstaLlamada = true;
                // El protocolo trae playpause; se manda una sola vez por llamada.
                Cliente.get(ctx).accion("keyboard.key",
                        Json.mapa("key", "playpause"), null);
            }
        } else if (estado == TelephonyManager.CALL_STATE_IDLE) {
            yaPausadoEnEstaLlamada = false;
        }
    }
}

/** Infrarrojos: parseo de código Pronto (hex) y envío con ConsumerIrManager. */
final class Infrarrojos {
    private Infrarrojos() {}

    static boolean tieneEmisor(Context ctx) {
        ConsumerIrManager ir = (ConsumerIrManager) ctx.getSystemService(
                Context.CONSUMER_IR_SERVICE);
        return ir != null && ir.hasIrEmitter();
    }

    /**
     * Parsea Pronto hex aprendido (0000 …). Devuelve null si salió bien
     * o el mensaje de error en español.
     */
    static String enviarPronto(Context ctx, String texto) {
        ConsumerIrManager ir = (ConsumerIrManager) ctx.getSystemService(
                Context.CONSUMER_IR_SERVICE);
        if (ir == null || !ir.hasIrEmitter())
            return "Este teléfono no tiene emisor infrarrojo.";
        int[] palabras;
        try {
            palabras = parsear(texto);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        if (palabras.length < 4) return "El código Pronto está incompleto.";
        if (palabras[0] != 0)
            return "Solo se admiten códigos Pronto aprendidos (empiezan por 0000).";
        double periodoUs = palabras[1] * 0.241246;
        if (periodoUs <= 0) return "La frecuencia del código no es válida.";
        int frecuencia = (int) Math.round(1000000.0 / periodoUs);
        int paresIntro = palabras[2];
        int paresRepeticion = palabras[3];
        int totalPares = paresIntro + paresRepeticion;
        if (palabras.length < 4 + totalPares * 2)
            return "El código Pronto declara más datos de los que trae.";
        // Se envía la secuencia de introducción; si no hay, la de repetición.
        int inicio = paresIntro > 0 ? 4 : 4 + paresIntro * 2;
        int pares = paresIntro > 0 ? paresIntro : paresRepeticion;
        if (pares == 0) return "El código Pronto no trae pulsos.";
        int[] patron = new int[pares * 2];
        for (int i = 0; i < patron.length; i++) {
            patron[i] = (int) Math.round(palabras[inicio + i] * periodoUs);
            if (patron[i] <= 0) patron[i] = 1;
        }
        ConsumerIrManager.CarrierFrequencyRange[] rangos = ir.getCarrierFrequencies();
        boolean enRango = rangos == null || rangos.length == 0;
        if (rangos != null) {
            for (ConsumerIrManager.CarrierFrequencyRange r : rangos) {
                if (frecuencia >= r.getMinFrequency() && frecuencia <= r.getMaxFrequency())
                    enRango = true;
            }
        }
        if (!enRango)
            return "La frecuencia " + frecuencia + " Hz queda fuera de lo que emite este teléfono.";
        try {
            ir.transmit(frecuencia, patron);
            return null;
        } catch (Exception e) {
            return "No se pudo enviar: " + e.getMessage();
        }
    }

    static int[] parsear(String texto) {
        if (texto == null) throw new IllegalArgumentException("Pega primero el código Pronto.");
        String limpio = texto.trim().replaceAll("[,;]", " ");
        if (limpio.isEmpty()) throw new IllegalArgumentException("Pega primero el código Pronto.");
        String[] partes = limpio.split("\\s+");
        List<Integer> valores = new ArrayList<Integer>();
        for (String parte : partes) {
            String p = parte.startsWith("0x") || parte.startsWith("0X")
                    ? parte.substring(2) : parte;
            try {
                valores.add(Integer.parseInt(p, 16));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        "«" + parte + "» no es un valor hexadecimal Pronto.");
            }
        }
        int[] salida = new int[valores.size()];
        for (int i = 0; i < valores.size(); i++) salida[i] = valores.get(i);
        return salida;
    }
}
