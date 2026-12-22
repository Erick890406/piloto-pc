package com.ericksproductions.nexaremote;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tile de ajustes rápidos: ejecuta la acción elegida en Extras. */
public class TileAccionService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        actualizar();
    }

    private void actualizar() {
        Tile tile = getQsTile();
        if (tile == null) return;
        String clave = new Prefs(this).accionTile();
        tile.setLabel("Nexa: " + Acciones.etiquetaRapida(clave));
        tile.setState(Cliente.get(this).conectado()
                ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(Cliente.get(this).conectado()
                    ? "Conectado a " + new Prefs(this).nombrePc() : "Sin conexión");
        }
        tile.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        String clave = new Prefs(this).accionTile();
        if (clave.startsWith("abrir:")) {
            Intent i = new Intent(this, MainActivity.class);
            i.setAction(MainActivity.ACCION_ABRIR_MANDO);
            i.putExtra("mando", clave.substring(6));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                android.app.PendingIntent pi = android.app.PendingIntent.getActivity(
                        this, 7, i, android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                | android.app.PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(i);
            }
        } else {
            Acciones.rapida(this, clave);
        }
        actualizar();
    }
}
