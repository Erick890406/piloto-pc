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

/**
 * Entrada por URI nexaremote://, etiqueta NFC (NDEF) e intent compatible
 * con Tasker (acción com.ericksproductions.nexaremote.ACCION con extras
 * tipo/key/mando). Sin interfaz: ejecuta y se cierra.
 */
public class UriActivity extends Activity {
    public static final String ACCION_TASKER = "com.ericksproductions.nexaremote.ACCION";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        manejar(getIntent());
        finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        manejar(intent);
        finish();
    }

    private void manejar(Intent intent) {
        if (intent == null) return;
        boolean hecho = false;
        if (ACCION_TASKER.equals(intent.getAction())) {
            hecho = UriAcciones.ejecutarTipo(this,
                    intent.getStringExtra("tipo"),
                    intent.getStringExtra("key"),
                    intent.getStringExtra("mando"));
            if (!hecho && intent.getStringExtra("clave") != null)
                hecho = Acciones.rapida(this, intent.getStringExtra("clave"));
        }
        if (!hecho && intent.getData() != null) {
            hecho = UriAcciones.ejecutar(this, intent.getData());
        }
        if (!hecho && NfcAdapter.ACTION_NDEF_DISCOVERED.equals(intent.getAction())) {
            android.os.Parcelable[] mensajes = intent.getParcelableArrayExtra(
                    NfcAdapter.EXTRA_NDEF_MESSAGES);
            if (mensajes != null) {
                for (android.os.Parcelable p : mensajes) {
                    NdefMessage mensaje = (NdefMessage) p;
                    for (NdefRecord registro : mensaje.getRecords()) {
                        Uri uri = registro.toUri();
                        if (uri != null && UriAcciones.ejecutar(this, uri)) {
                            hecho = true;
                            break;
                        }
                    }
                    if (hecho) break;
                }
            }
        }
        if (!hecho) {
            Toast.makeText(this, "Esa acción de Piloto-PC no se entendió",
                    Toast.LENGTH_LONG).show();
        }
    }
}
