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

/** Escribe una URI nexaremote:// en una etiqueta NFC (NDEF). */
public class NfcEscribirActivity extends Activity {
    private NfcAdapter adaptador;
    private String uri;
    private TextView estado;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.claro = new Prefs(this).temaClaro();
        uri = getIntent().getStringExtra("uri");
        String etiqueta = getIntent().getStringExtra("etiqueta");
        adaptador = NfcAdapter.getDefaultAdapter(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(Tema.fondo());
        col.setPadding(Tema.dp(this, 28), Tema.dp(this, 28), Tema.dp(this, 28), Tema.dp(this, 28));
        Iconos.Vista icono = new Iconos.Vista(this, "nfc", Tema.AMBAR);
        int tam = Tema.dp(this, 84);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(tam, tam);
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        icono.setLayoutParams(ilp);
        col.addView(icono);
        col.addView(Tema.espacio(this, 18));
        TextView titulo = Tema.texto(this, "Escribir etiqueta NFC", 22, Tema.texto(), true);
        titulo.setGravity(Gravity.CENTER);
        col.addView(titulo);
        col.addView(Tema.espacio(this, 8));
        estado = Tema.texto(this, "", 15, Tema.humo(), false);
        estado.setGravity(Gravity.CENTER);
        col.addView(estado);
        col.addView(Tema.espacio(this, 20));
        col.addView(Tema.boton(this, "Cancelar", false, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        }));

        if (adaptador == null) {
            estado.setText("Este teléfono no tiene NFC, así que no se pueden escribir etiquetas.");
        } else if (!adaptador.isEnabled()) {
            estado.setText("El NFC está apagado. Actívalo en los ajustes del teléfono y vuelve.");
        } else {
            estado.setText("Acerca una etiqueta NFC para guardar «"
                    + (etiqueta == null ? uri : etiqueta) + "».\n" + uri);
        }
        setContentView(col);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adaptador != null && adaptador.isEnabled()) {
            Intent i = new Intent(this, getClass())
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            adaptador.enableForegroundDispatch(this, pi, null, null);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (adaptador != null) {
            try { adaptador.disableForegroundDispatch(this); } catch (Exception ignorado) {}
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Tag etiqueta = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (etiqueta == null || uri == null) return;
        NdefMessage mensaje = new NdefMessage(
                new NdefRecord[]{NdefRecord.createUri(uri)});
        String error = escribir(etiqueta, mensaje);
        if (error == null) {
            estado.setText("Etiqueta escrita. Al acercar el teléfono se ejecutará la acción.");
            Tema.vibrar(this);
            Toast.makeText(this, "Etiqueta NFC escrita", Toast.LENGTH_SHORT).show();
        } else {
            estado.setText(error);
        }
    }

    private String escribir(Tag etiqueta, NdefMessage mensaje) {
        byte[] bytes = mensaje.toByteArray();
        try {
            Ndef ndef = Ndef.get(etiqueta);
            if (ndef != null) {
                ndef.connect();
                if (!ndef.isWritable()) {
                    ndef.close();
                    return "Esa etiqueta es de solo lectura.";
                }
                if (ndef.getMaxSize() < bytes.length) {
                    ndef.close();
                    return "La etiqueta es demasiado pequeña para esta acción.";
                }
                ndef.writeNdefMessage(mensaje);
                ndef.close();
                return null;
            }
            NdefFormatable formateable = NdefFormatable.get(etiqueta);
            if (formateable != null) {
                formateable.connect();
                formateable.format(mensaje);
                formateable.close();
                return null;
            }
            return "Esa etiqueta no admite NDEF.";
        } catch (Exception e) {
            return "No se pudo escribir: " + e.getMessage()
                    + ". Mantén la etiqueta pegada al teléfono y prueba otra vez.";
        }
    }
}
