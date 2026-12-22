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

/**
 * Mando flotante (overlay SYSTEM_ALERT_WINDOW): panel compacto arrastrable
 * con mini trackpad (mover + toque clic) y controles multimedia.
 */
public class OverlayService extends Service {
    private static boolean activo;
    private WindowManager wm;
    private View panel;
    private WindowManager.LayoutParams params;

    static boolean activo() { return activo; }

    public static final String ACCION_CERRAR =
            "com.ericksproductions.nexaremote.CERRAR_FLOTANTE";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACCION_CERRAR.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        mostrarNotificacion();
        if (panel != null) return START_STICKY;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) { stopSelf(); return START_NOT_STICKY; }
        Tema.claro = new Prefs(this).temaClaro();

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackground(Tema.tarjetaFondo(this, true));
        raiz.setPadding(Tema.dp(this, 10), Tema.dp(this, 8), Tema.dp(this, 10), Tema.dp(this, 10));
        raiz.setElevation(Tema.dp(this, 8));

        // Barra para arrastrar + cerrar
        LinearLayout barra = Tema.fila(this);
        Iconos.Vista logo = new Iconos.Vista(this, "core", Tema.AMBAR);
        int tamLogo = Tema.dp(this, 24);
        logo.setLayoutParams(new LinearLayout.LayoutParams(tamLogo, tamLogo));
        barra.addView(logo);
        TextView titulo = Tema.texto(this, "Piloto-PC", 14, Tema.texto(), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Tema.dp(this, 8);
        titulo.setLayoutParams(tlp);
        barra.addView(titulo);
        LinearLayout cerrar = Tema.botonIcono(this, "x", null, false, new View.OnClickListener() {
            public void onClick(View v) { stopSelf(); }
        });
        cerrar.setContentDescription("Cerrar mando flotante");
        barra.addView(cerrar);
        raiz.addView(barra);

        // Mini trackpad
        final View pad = new View(this) {
            private float ultimoX, ultimoY, inicioX, inicioY;
            private long inicioMs;
            private float acumDx, acumDy;
            private boolean movio;

            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                float lado = Tema.dp(getContext(), 54);
                canvas.save();
                canvas.translate(getWidth() / 2f - lado / 2f, getHeight() / 2f - lado / 2f);
                Iconos.dibujar(canvas, "core", Tema.AMBAR, lado, lado);
                canvas.restore();
            }

            @Override
            public boolean onTouchEvent(MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        inicioX = ultimoX = e.getX();
                        inicioY = ultimoY = e.getY();
                        inicioMs = System.currentTimeMillis();
                        movio = false;
                        acumDx = acumDy = 0;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getX() - ultimoX;
                        float dy = e.getY() - ultimoY;
                        ultimoX = e.getX();
                        ultimoY = e.getY();
                        if (Math.hypot(e.getX() - inicioX, e.getY() - inicioY)
                                > Tema.dp(getContext(), 8)) movio = true;
                        float sens = new Prefs(getContext()).sensibilidad();
                        acumDx += dx * sens;
                        acumDy += dy * sens;
                        int idx = Math.round(acumDx);
                        int idy = Math.round(acumDy);
                        if (idx != 0 || idy != 0) {
                            acumDx -= idx;
                            acumDy -= idy;
                            Cliente.get(getContext()).accion("mouse.move",
                                    Json.mapa("dx", idx, "dy", idy), null);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (!movio && System.currentTimeMillis() - inicioMs < 350) {
                            Tema.vibrar(getContext());
                            Cliente.get(getContext()).accion("mouse.click",
                                    Json.mapa("button", "left", "count", 1), null);
                        }
                        return true;
                    default:
                        return true;
                }
            }
        };
        pad.setBackground(Tema.redondo(Tema.superficie(), 16, this));
        LinearLayout.LayoutParams padLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Tema.dp(this, 150));
        padLp.topMargin = Tema.dp(this, 8);
        pad.setLayoutParams(padLp);
        pad.setContentDescription("Mini trackpad: desliza para mover, toca para hacer clic");
        raiz.addView(pad);

        // Multimedia
        LinearLayout media = Tema.fila(this);
        LinearLayout.LayoutParams mediaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mediaLp.topMargin = Tema.dp(this, 8);
        media.setLayoutParams(mediaLp);
        String[][] botones = {{"prev", "prev"}, {"play", "playpause"},
                {"next", "next"}, {"volup", "volup"}, {"voldown", "voldown"}};
        for (final String[] b : botones) {
            LinearLayout boton = Tema.botonIcono(this, b[0], null, false,
                    new View.OnClickListener() {
                        public void onClick(View v) { Acciones.rapida(OverlayService.this, b[1]); }
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Tema.dp(this, 3);
            lp.rightMargin = Tema.dp(this, 3);
            boton.setLayoutParams(lp);
            media.addView(boton);
        }
        raiz.addView(media);

        params = new WindowManager.LayoutParams(
                Tema.dp(this, 250), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = Tema.dp(this, 24);
        params.y = Tema.dp(this, 120);

        // Arrastrar por la barra superior
        barra.setOnTouchListener(new View.OnTouchListener() {
            private int xInicial, yInicial;
            private float toqueX, toqueY;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        xInicial = params.x;
                        yInicial = params.y;
                        toqueX = e.getRawX();
                        toqueY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = xInicial + Math.round(e.getRawX() - toqueX);
                        params.y = yInicial + Math.round(e.getRawY() - toqueY);
                        if (panel != null) wm.updateViewLayout(panel, params);
                        return true;
                    default:
                        return true;
                }
            }
        });

        panel = raiz;
        try {
            wm.addView(panel, params);
            activo = true;
        } catch (Exception e) {
            panel = null;
            stopSelf();
        }
        return START_STICKY;
    }

    private void mostrarNotificacion() {
        android.app.NotificationManager nm = (android.app.NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        String canal = "mando_flotante";
        if (nm != null && nm.getNotificationChannel(canal) == null) {
            android.app.NotificationChannel c = new android.app.NotificationChannel(
                    canal, "Mando flotante",
                    android.app.NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            nm.createNotificationChannel(c);
        }
        Intent cerrar = new Intent(this, OverlayService.class);
        cerrar.setAction(ACCION_CERRAR);
        android.app.PendingIntent cerrarPi = android.app.PendingIntent.getService(
                this, 21, cerrar, android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        | android.app.PendingIntent.FLAG_IMMUTABLE);
        Intent abrir = new Intent(this, MainActivity.class);
        abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        android.app.Notification n = new android.app.Notification.Builder(this, canal)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle("Mando flotante activo")
                .setContentText("Trackpad y multimedia sobre tus apps")
                .setContentIntent(android.app.PendingIntent.getActivity(this, 22, abrir,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                | android.app.PendingIntent.FLAG_IMMUTABLE))
                .addAction(R.drawable.ic_notificacion, "Cerrar", cerrarPi)
                .setOngoing(true)
                .build();
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            startForeground(19513, n,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(19513, n);
        }
    }

    @Override
    public void onDestroy() {
        activo = false;
        stopForeground(true);
        if (panel != null && wm != null) {
            try { wm.removeView(panel); } catch (Exception ignorado) {}
            panel = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
