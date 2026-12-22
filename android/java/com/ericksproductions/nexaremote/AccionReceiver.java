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

/** Receptor de acciones rápidas: widget, notificación y tile. */
public class AccionReceiver extends BroadcastReceiver {
    public static final String ACCION = "com.ericksproductions.nexaremote.ACCION_RAPIDA";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String clave = intent.getStringExtra("clave");
        if (clave != null) Acciones.rapida(ctx, clave);
    }

    static PendingIntent pendingIntent(Context ctx, String clave, int codigo) {
        Intent i = new Intent(ctx, AccionReceiver.class);
        i.setAction(ACCION);
        i.putExtra("clave", clave);
        return PendingIntent.getBroadcast(ctx, codigo, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
