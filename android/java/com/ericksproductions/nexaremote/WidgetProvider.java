package com.ericksproductions.nexaremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.Ndef;
import android.nfc.tech.NdefFormatable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Widget configurable: 4 botones con acciones elegibles. */
public class WidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        for (int id : ids) actualizar(ctx, manager, id);
    }

    @Override
    public void onDeleted(Context ctx, int[] ids) {
        Prefs prefs = new Prefs(ctx);
        for (int id : ids) prefs.borrarWidget(id);
    }

    static void actualizar(Context ctx, AppWidgetManager manager, int widgetId) {
        Prefs prefs = new Prefs(ctx);
        RemoteViews vistas = new RemoteViews(ctx.getPackageName(), R.layout.widget_nexa);
        int[] botones = {R.id.widget_b0, R.id.widget_b1, R.id.widget_b2, R.id.widget_b3};
        for (int i = 0; i < 4; i++) {
            String clave = prefs.accionWidget(widgetId, i);
            vistas.setTextViewText(botones[i], Acciones.etiquetaRapida(clave));
            vistas.setOnClickPendingIntent(botones[i],
                    AccionReceiver.pendingIntent(ctx, clave, 1000 + widgetId * 10 + i));
        }
        Intent abrir = new Intent(ctx, MainActivity.class);
        abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        vistas.setOnClickPendingIntent(R.id.widget_titulo,
                PendingIntent.getActivity(ctx, 2000 + widgetId, abrir,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(widgetId, vistas);
    }
}
