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

/** Pantalla de configuración del widget al añadirlo. */
public class WidgetConfigActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private final String[] elegidas = new String[4];
    private LinearLayout lista;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            widgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        Tema.claro = new Prefs(this).temaClaro();
        Prefs prefs = new Prefs(this);
        for (int i = 0; i < 4; i++) elegidas[i] = prefs.accionWidget(widgetId, i);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Tema.fondo());
        col.setPadding(Tema.dp(this, 20), Tema.dp(this, 24), Tema.dp(this, 20), Tema.dp(this, 20));
        col.addView(Tema.texto(this, "Widget de Piloto-PC", 22, Tema.texto(), true));
        col.addView(Tema.espacio(this, 6));
        col.addView(Tema.texto(this, "Elige qué hace cada botón del widget.",
                14, Tema.humo(), false));
        col.addView(Tema.espacio(this, 16));
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        col.addView(lista);
        pintar();
        col.addView(Tema.espacio(this, 16));
        col.addView(Tema.boton(this, "Guardar widget", true, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs p = new Prefs(WidgetConfigActivity.this);
                for (int i = 0; i < 4; i++) p.accionWidget(widgetId, i, elegidas[i]);
                AppWidgetManager manager = AppWidgetManager.getInstance(WidgetConfigActivity.this);
                WidgetProvider.actualizar(WidgetConfigActivity.this, manager, widgetId);
                Intent resultado = new Intent();
                resultado.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                setResult(RESULT_OK, resultado);
                finish();
            }
        }));
        setContentView(col);
    }

    private void pintar() {
        lista.removeAllViews();
        for (int i = 0; i < 4; i++) {
            final int hueco = i;
            LinearLayout fila = Tema.fila(this);
            fila.setBackground(Tema.tarjetaFondo(this, false));
            fila.setPadding(Tema.dp(this, 16), Tema.dp(this, 14), Tema.dp(this, 16), Tema.dp(this, 14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Tema.dp(this, 10);
            fila.setLayoutParams(lp);
            LinearLayout textos = new LinearLayout(this);
            textos.setOrientation(LinearLayout.VERTICAL);
            textos.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            textos.addView(Tema.texto(this, "Botón " + (i + 1), 12.5f, Tema.AMBAR, true));
            textos.addView(Tema.texto(this, Acciones.etiquetaRapida(elegidas[i]),
                    16, Tema.texto(), true));
            fila.addView(textos);
            Iconos.Vista chevron = new Iconos.Vista(this, "chevron", Tema.humo());
            int tam = Tema.dp(this, 24);
            chevron.setLayoutParams(new LinearLayout.LayoutParams(tam, tam));
            fila.addView(chevron);
            fila.setClickable(true);
            fila.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    final List<String> claves = Acciones.clavesRapidas();
                    String[] etiquetas = new String[claves.size()];
                    for (int j = 0; j < claves.size(); j++)
                        etiquetas[j] = Acciones.etiquetaRapida(claves.get(j));
                    new AlertDialog.Builder(WidgetConfigActivity.this)
                            .setTitle("Botón " + (hueco + 1))
                            .setItems(etiquetas, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int cual) {
                                    elegidas[hueco] = claves.get(cual);
                                    pintar();
                                }
                            })
                            .show();
                }
            });
            lista.addView(fila);
        }
    }
}
