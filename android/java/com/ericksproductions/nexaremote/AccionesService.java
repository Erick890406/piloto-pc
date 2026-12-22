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

/**
 * Servicio en primer plano ligero con la notificación de acciones rápidas
 * (anterior / reproducir-pausa / siguiente). También mantiene viva la
 * pausa en llamada si está activada.
 */
public class AccionesService extends Service {
    private static final int ID_NOTIFICACION = 19512;
    private static final String CANAL = "acciones_rapidas";

    static void arrancar(Context ctx) {
        // Desde segundo plano Android puede rechazar el arranque; no es
        // fatal: la conexión sigue y al abrir la app se reintenta.
        try {
            Intent i = new Intent(ctx, AccionesService.class);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Exception ignorado) {}
    }

    static void detener(Context ctx) {
        ctx.stopService(new Intent(ctx, AccionesService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel canal = new NotificationChannel(CANAL,
                    "Acciones rápidas", NotificationManager.IMPORTANCE_LOW);
            canal.setDescription("Controles de Piloto-PC en la barra de notificaciones");
            canal.setShowBadge(false);
            nm.createNotificationChannel(canal);
        }
        Intent abrir = new Intent(this, MainActivity.class);
        abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent abrirPi = PendingIntent.getActivity(this, 1, abrir,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle("Piloto-PC")
                .setContentText("Conexión con tu PC activa · acciones rápidas")
                .setContentIntent(abrirPi)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_anterior, "Anterior",
                        AccionReceiver.pendingIntent(this, "prev", 11))
                .addAction(R.drawable.ic_reproducir, "Play/Pausa",
                        AccionReceiver.pendingIntent(this, "playpause", 12))
                .addAction(R.drawable.ic_siguiente, "Siguiente",
                        AccionReceiver.pendingIntent(this, "next", 13));
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID_NOTIFICACION, b.build(),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID_NOTIFICACION, b.build());
        }
        PausaLlamada.registrar(this);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
