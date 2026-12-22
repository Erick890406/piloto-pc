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

/** Traducción entre claves rápidas y URI pilotopc:// */
final class UriAcciones {
    private UriAcciones() {}

    static String uriParaClave(String clave) {
        if (clave.startsWith("abrir:"))
            return "pilotopc://abrir?mando=" + Uri.encode(clave.substring(6));
        if (clave.equals("wol")) return "pilotopc://accion?tipo=wol";
        if (clave.equals("lock") || clave.equals("sleep") || clave.equals("monitorOff"))
            return "pilotopc://accion?tipo=energia&key=" + clave;
        return "pilotopc://accion?tipo=media&key=" + clave;
    }

    /** Ejecuta una URI pilotopc://. Devuelve true si se entendió. */
    static boolean ejecutar(Context ctx, Uri uri) {
        if (uri == null || !"nexaremote".equals(uri.getScheme())) return false;
        String host = uri.getHost() == null ? "" : uri.getHost();
        if (host.equals("abrir")) {
            String mando = uri.getQueryParameter("mando");
            if (mando == null || mando.isEmpty()) return false;
            Intent i = new Intent(ctx, MainActivity.class);
            i.setAction(MainActivity.ACCION_ABRIR_MANDO);
            i.putExtra("mando", mando);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(i);
            return true;
        }
        if (host.equals("accion")) {
            String tipo = uri.getQueryParameter("tipo");
            String key = uri.getQueryParameter("key");
            return ejecutarTipo(ctx, tipo, key, uri.getQueryParameter("mando"));
        }
        return false;
    }

    static boolean ejecutarTipo(Context ctx, String tipo, String key, String mando) {
        if (tipo == null) return false;
        switch (tipo) {
            case "media":
            case "energia":
                return key != null && Acciones.rapida(ctx, key);
            case "wol":
                return Acciones.rapida(ctx, "wol");
            case "mando":
                return mando != null && Acciones.rapida(ctx, "abrir:" + mando);
            default:
                return false;
        }
    }
}

