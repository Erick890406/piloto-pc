package com.ericksproductions.nexaremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Iconos vectoriales propios, dibujados con Canvas/Path sobre rejilla 24,
 * trazo grueso consistente (2.8/24), extremos redondeados. Nunca glifos de
 * fuente ni emoji. La vista es cuadrada y el dibujo se centra por
 * construcción; play y chevrones llevan el desplazamiento óptico declarado.
 */
public final class Iconos {
    private Iconos() {}

    public static final class Vista extends View {
        private String nombre;
        private int color;

        public Vista(Context ctx, String nombre, int color) {
            super(ctx);
            this.nombre = nombre == null ? "dot" : nombre;
            this.color = color;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        public void setIcono(String nombre, int color) {
            this.nombre = nombre;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            int tam = Math.min(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
            if (tam == 0) tam = Tema.dp(getContext(), 28);
            setMeasuredDimension(tam, tam);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            dibujar(canvas, nombre, color, getWidth(), getHeight());
        }
    }

    public static void dibujar(Canvas c, String nombre, int color, float ancho, float alto) {
        float lado = Math.min(ancho, alto);
        float u = lado / 24f;                 // unidad de la rejilla 24
        float ox = (ancho - lado) / 2f;       // centrado por construcción
        float oy = (alto - lado) / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.8f * u);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Paint relleno = new Paint(p);
        relleno.setStyle(Paint.Style.FILL);

        // Atajos de coordenadas en rejilla 24
        class G {
            float x(float v) { return ox + v * u; }
            float y(float v) { return oy + v * u; }
            void linea(float x1, float y1, float x2, float y2) {
                c.drawLine(x(x1), y(y1), x(x2), y(y2), p);
            }
            void circulo(float cx, float cy, float r) { c.drawCircle(x(cx), y(cy), r * u, p); }
            void punto(float cx, float cy, float r) { c.drawCircle(x(cx), y(cy), r * u, relleno); }
            void rect(float x1, float y1, float x2, float y2, float radio) {
                c.drawRoundRect(new RectF(x(x1), y(y1), x(x2), y(y2)), radio * u, radio * u, p);
            }
            void camino(float[][] pts, boolean cerrar, boolean rellenar) {
                Path path = new Path();
                path.moveTo(x(pts[0][0]), y(pts[0][1]));
                for (int i = 1; i < pts.length; i++) path.lineTo(x(pts[i][0]), y(pts[i][1]));
                if (cerrar) path.close();
                c.drawPath(path, rellenar ? relleno : p);
            }
            void arco(float x1, float y1, float x2, float y2, float inicio, float barrido) {
                c.drawArc(new RectF(x(x1), y(y1), x(x2), y(y2)), inicio, barrido, false, p);
            }
        }
        G g = new G();
        String n = nombre == null ? "dot" : nombre.toLowerCase();

        switch (n) {
            case "play":
                // Desplazamiento óptico +1 hacia el peso visual (punta a la derecha).
                g.camino(new float[][]{{8, 5}, {19, 12}, {8, 19}}, true, true);
                break;
            case "pause":
                g.linea(8, 5, 8, 19); g.linea(16, 5, 16, 19);
                break;
            case "next":
                g.camino(new float[][]{{5, 5}, {14, 12}, {5, 19}}, true, true);
                g.linea(18, 5, 18, 19);
                break;
            case "prev":
                g.camino(new float[][]{{19, 5}, {10, 12}, {19, 19}}, true, true);
                g.linea(6, 5, 6, 19);
                break;
            case "stop":
                g.rect(6, 6, 18, 18, 2);
                break;
            case "volup": case "volume":
                g.camino(new float[][]{{4, 10}, {8, 10}, {13, 5}, {13, 19}, {8, 14}, {4, 14}}, true, false);
                g.arco(14.5f, 8, 21, 16, -55, 110);
                break;
            case "voldown":
                g.camino(new float[][]{{4, 10}, {8, 10}, {13, 5}, {13, 19}, {8, 14}, {4, 14}}, true, false);
                g.linea(16.5f, 12, 20.5f, 12);
                break;
            case "mute":
                g.camino(new float[][]{{4, 10}, {8, 10}, {13, 5}, {13, 19}, {8, 14}, {4, 14}}, true, false);
                g.linea(16, 9.5f, 21, 14.5f); g.linea(21, 9.5f, 16, 14.5f);
                break;
            case "expand": case "fullscreen":
                g.camino(new float[][]{{4, 9}, {4, 4}, {9, 4}}, false, false);
                g.camino(new float[][]{{15, 4}, {20, 4}, {20, 9}}, false, false);
                g.camino(new float[][]{{20, 15}, {20, 20}, {15, 20}}, false, false);
                g.camino(new float[][]{{9, 20}, {4, 20}, {4, 15}}, false, false);
                break;
            case "mouse": case "trackpad":
                g.rect(7, 3, 17, 21, 5);
                g.linea(12, 7, 12, 10.5f);
                break;
            case "keyboard":
                g.rect(2.5f, 6, 21.5f, 18, 2.5f);
                g.punto(6.5f, 10, 1.1f); g.punto(10.5f, 10, 1.1f);
                g.punto(14.5f, 10, 1.1f); g.punto(18, 10, 1.1f);
                g.linea(7, 14.5f, 17, 14.5f);
                break;
            case "screen": case "monitor":
                g.rect(3, 4.5f, 21, 16.5f, 2);
                g.linea(12, 16.5f, 12, 20);
                g.linea(8, 20.5f, 16, 20.5f);
                break;
            case "folder": case "files":
                g.camino(new float[][]{{3, 18}, {3, 7}, {9, 7}, {11.5f, 9.5f}, {21, 9.5f}, {21, 18}}, true, false);
                break;
            case "power":
                g.arco(6, 5.5f, 18, 19, -55, 290);
                g.linea(12, 3, 12, 11);
                break;
            case "star": case "favorite":
                g.camino(new float[][]{{12, 3.5f}, {14.6f, 9.2f}, {20.8f, 9.8f}, {16.1f, 14},
                        {17.5f, 20.2f}, {12, 16.8f}, {6.5f, 20.2f}, {7.9f, 14},
                        {3.2f, 9.8f}, {9.4f, 9.2f}}, true, false);
                break;
            case "search":
                g.circulo(10.5f, 10.5f, 6);
                g.linea(15.2f, 15.2f, 20.5f, 20.5f);
                break;
            case "back":
                g.camino(new float[][]{{14.5f, 5}, {7.5f, 12}, {14.5f, 19}}, false, false);
                break;
            case "chevron":
                g.camino(new float[][]{{9.5f, 5}, {16.5f, 12}, {9.5f, 19}}, false, false);
                break;
            case "home":
                g.camino(new float[][]{{4, 11}, {12, 4}, {20, 11}}, false, false);
                g.camino(new float[][]{{6.5f, 9.5f}, {6.5f, 20}, {17.5f, 20}, {17.5f, 9.5f}}, false, false);
                break;
            case "grid": case "apps": case "catalog":
                g.rect(4, 4, 10.5f, 10.5f, 2); g.rect(13.5f, 4, 20, 10.5f, 2);
                g.rect(4, 13.5f, 10.5f, 20, 2); g.rect(13.5f, 13.5f, 20, 20, 2);
                break;
            case "sliders": case "settings":
                g.linea(4, 8, 20, 8); g.punto(15, 8, 2.2f);
                g.linea(4, 16, 20, 16); g.punto(9, 16, 2.2f);
                break;
            case "mic": case "voice":
                g.rect(9, 3, 15, 14, 3);
                g.arco(6, 9, 18, 19, 0, 180);
                g.linea(12, 19, 12, 21.5f);
                break;
            case "nfc":
                g.arco(7, 6, 17, 18, -60, 120);
                g.arco(4.5f, 3.5f, 19.5f, 20.5f, -60, 120);
                g.punto(8.5f, 12, 1.6f);
                break;
            case "ir":
                g.punto(6, 12, 2);
                g.arco(7, 6, 17, 18, -55, 110);
                g.arco(10, 3.5f, 21, 20.5f, -55, 110);
                break;
            case "wifi":
                g.arco(3.5f, 4, 20.5f, 19, 215, 110);
                g.arco(7, 8, 17, 17.5f, 215, 110);
                g.punto(12, 18, 1.8f);
                break;
            case "bolt": case "wol":
                g.camino(new float[][]{{13, 2.5f}, {5.5f, 13.5f}, {11, 13.5f}, {10, 21.5f},
                        {18.5f, 10}, {12.8f, 10}}, true, false);
                break;
            case "lock":
                g.rect(5.5f, 10.5f, 18.5f, 20.5f, 2);
                g.arco(8, 4, 16, 13, 180, 180);
                g.punto(12, 15.5f, 1.7f);
                break;
            case "sleep":
                g.arco(5, 4, 20, 20, 110, 300);
                break;
            case "restart":
                g.arco(5, 5, 19, 19, -30, 300);
                g.camino(new float[][]{{19.5f, 3.5f}, {19, 9}, {13.8f, 7.6f}}, false, false);
                break;
            case "shutdown":
                g.arco(6, 5.5f, 18, 19, -55, 290);
                g.linea(12, 3, 12, 11);
                break;
            case "clipboard":
                g.rect(6, 4.5f, 18, 20.5f, 2);
                g.rect(9, 2.5f, 15, 7, 1.5f);
                g.linea(9.5f, 12, 14.5f, 12); g.linea(9.5f, 16, 14.5f, 16);
                break;
            case "command": case "terminal":
                g.rect(3, 4.5f, 21, 19.5f, 2.5f);
                g.camino(new float[][]{{7, 9}, {11, 12}, {7, 15}}, false, false);
                g.linea(13, 15.5f, 17.5f, 15.5f);
                break;
            case "gauge": case "performance":
                g.arco(4, 5, 20, 21, 180, 180);
                g.linea(12, 15, 16.5f, 9.5f);
                g.punto(12, 15, 1.8f);
                break;
            case "window": case "windows":
                g.rect(3.5f, 4.5f, 20.5f, 19.5f, 2);
                g.linea(3.5f, 9, 20.5f, 9);
                g.punto(6.5f, 6.7f, 1f);
                break;
            case "task": case "process":
                g.linea(9, 6.5f, 20, 6.5f); g.punto(5, 6.5f, 1.4f);
                g.linea(9, 12, 20, 12); g.punto(5, 12, 1.4f);
                g.linea(9, 17.5f, 20, 17.5f); g.punto(5, 17.5f, 1.4f);
                break;
            case "launch":
                g.camino(new float[][]{{12, 3}, {17, 8}, {15, 15}, {9, 15}, {7, 8}}, true, false);
                g.circulo(12, 9, 2);
                g.camino(new float[][]{{9, 15}, {6.5f, 19.5f}, {10, 18.5f}}, false, false);
                g.camino(new float[][]{{15, 15}, {17.5f, 19.5f}, {14, 18.5f}}, false, false);
                break;
            case "magnifier":
                g.circulo(10.5f, 10.5f, 6.5f);
                g.linea(15.5f, 15.5f, 21, 21);
                g.linea(10.5f, 7.5f, 10.5f, 13.5f);
                g.linea(7.5f, 10.5f, 13.5f, 10.5f);
                break;
            case "cd":
                g.circulo(12, 12, 8.5f);
                g.circulo(12, 12, 2.6f);
                break;
            case "scroll":
                g.linea(12, 4, 12, 20);
                g.camino(new float[][]{{7, 8.5f}, {12, 3.5f}, {17, 8.5f}}, false, false);
                g.camino(new float[][]{{7, 15.5f}, {12, 20.5f}, {17, 15.5f}}, false, false);
                break;
            case "text":
                g.linea(5, 6, 19, 6);
                g.linea(12, 6, 12, 19);
                g.linea(9, 19, 15, 19);
                break;
            case "numpad":
                g.rect(5, 3.5f, 19, 20.5f, 2.5f);
                g.punto(9, 8, 1.2f); g.punto(12, 8, 1.2f); g.punto(15, 8, 1.2f);
                g.punto(9, 12, 1.2f); g.punto(12, 12, 1.2f); g.punto(15, 12, 1.2f);
                g.punto(9, 16, 1.2f); g.punto(12, 16, 1.2f); g.punto(15, 16, 1.2f);
                break;
            case "media":
                g.circulo(12, 12, 9);
                g.camino(new float[][]{{10, 8}, {16.5f, 12}, {10, 16}}, true, true);
                break;
            case "check":
                g.camino(new float[][]{{4.5f, 12.5f}, {10, 18}, {19.5f, 6}}, false, false);
                break;
            case "x": case "close":
                g.linea(6, 6, 18, 18); g.linea(18, 6, 6, 18);
                break;
            case "plus":
                g.linea(12, 5, 12, 19); g.linea(5, 12, 19, 12);
                break;
            case "trash":
                g.linea(4, 6.5f, 20, 6.5f);
                g.camino(new float[][]{{6.5f, 6.5f}, {7.5f, 20}, {16.5f, 20}, {17.5f, 6.5f}}, false, false);
                g.linea(9.5f, 6.5f, 9.5f, 4); g.linea(14.5f, 6.5f, 14.5f, 4);
                break;
            case "edit":
                g.camino(new float[][]{{4, 20}, {5, 15.5f}, {16.5f, 4}, {20, 7.5f}, {8.5f, 19}}, true, false);
                break;
            case "download":
                g.linea(12, 4, 12, 15);
                g.camino(new float[][]{{6.5f, 10.5f}, {12, 16}, {17.5f, 10.5f}}, false, false);
                g.linea(4.5f, 20, 19.5f, 20);
                break;
            case "upload":
                g.linea(12, 15, 12, 4);
                g.camino(new float[][]{{6.5f, 9.5f}, {12, 4}, {17.5f, 9.5f}}, false, false);
                g.linea(4.5f, 20, 19.5f, 20);
                break;
            case "refresh":
                g.arco(5, 5, 19, 19, -30, 300);
                g.camino(new float[][]{{19.5f, 3.5f}, {19, 9}, {13.8f, 7.6f}}, false, false);
                break;
            case "sun": case "theme":
                g.circulo(12, 12, 4.2f);
                g.linea(12, 3, 12, 5.5f); g.linea(12, 18.5f, 12, 21);
                g.linea(3, 12, 5.5f, 12); g.linea(18.5f, 12, 21, 12);
                g.linea(5.6f, 5.6f, 7.4f, 7.4f); g.linea(16.6f, 16.6f, 18.4f, 18.4f);
                g.linea(18.4f, 5.6f, 16.6f, 7.4f); g.linea(7.4f, 16.6f, 5.6f, 18.4f);
                break;
            case "link":
                g.arco(4, 9, 13, 20, 90, 180);
                g.arco(11, 4, 20, 15, -90, 180);
                g.linea(9, 15, 15, 9);
                break;
            case "pin": case "shortcut":
                g.camino(new float[][]{{9, 3.5f}, {15, 3.5f}, {14, 10}, {18, 13.5f}, {6, 13.5f}, {10, 10}}, true, false);
                g.linea(12, 13.5f, 12, 20.5f);
                break;
            case "float": case "overlay":
                g.rect(3.5f, 6.5f, 15, 20.5f, 2.5f);
                g.rect(10.5f, 3.5f, 20.5f, 13.5f, 2.5f);
                break;
            case "widget":
                g.rect(3.5f, 5, 20.5f, 19, 3);
                g.linea(3.5f, 10, 20.5f, 10);
                g.punto(7, 14.5f, 1.3f); g.punto(12, 14.5f, 1.3f); g.punto(17, 14.5f, 1.3f);
                break;
            case "bell": case "notification":
                g.arco(6.5f, 4, 17.5f, 16, 180, 180);
                g.camino(new float[][]{{6.5f, 10}, {5, 17}, {19, 17}, {17.5f, 10}}, false, false);
                g.punto(12, 20, 1.6f);
                break;
            case "tile":
                g.rect(4, 4, 20, 20, 5);
                g.camino(new float[][]{{10, 8.5f}, {16, 12}, {10, 15.5f}}, true, true);
                break;
            case "core": case "logo":
                // El Núcleo: anillo fino + núcleo ámbar (símbolo propio de Nexa).
                Paint fino = new Paint(p);
                fino.setStrokeWidth(1.6f * u);
                c.drawCircle(g.x(12), g.y(12), 8.6f * u, fino);
                c.drawCircle(g.x(12), g.y(12), 5.4f * u, fino);
                g.punto(12, 12, 2.7f);
                break;
            case "number":
                g.linea(9.5f, 4, 8, 20); g.linea(16.5f, 4, 15, 20);
                g.linea(4.5f, 9.5f, 20, 9.5f); g.linea(4, 15, 19.5f, 15);
                break;
            case "volume-down":
                g.camino(new float[][]{{4, 10}, {8, 10}, {13, 5}, {13, 19}, {8, 14}, {4, 14}}, true, false);
                g.linea(16.5f, 12, 20.5f, 12);
                break;
            case "moon":
                g.arco(5, 4, 20, 20, 110, 300);
                break;
            case "logout":
                g.camino(new float[][]{{14, 4}, {6, 4}, {6, 20}, {14, 20}}, false, false);
                g.linea(10, 12, 20, 12);
                g.camino(new float[][]{{16, 7.5f}, {20.5f, 12}, {16, 16.5f}}, false, false);
                break;
            case "arrow-up":
                g.linea(12, 20, 12, 5);
                g.camino(new float[][]{{5.5f, 11}, {12, 4.5f}, {18.5f, 11}}, false, false);
                break;
            case "arrow-down":
                g.linea(12, 4, 12, 19);
                g.camino(new float[][]{{5.5f, 13}, {12, 19.5f}, {18.5f, 13}}, false, false);
                break;
            case "arrow-left":
                g.linea(20, 12, 5, 12);
                g.camino(new float[][]{{11, 5.5f}, {4.5f, 12}, {11, 18.5f}}, false, false);
                break;
            case "arrow-right": case "forward":
                g.linea(4, 12, 19, 12);
                g.camino(new float[][]{{13, 5.5f}, {19.5f, 12}, {13, 18.5f}}, false, false);
                break;
            case "enter":
                g.camino(new float[][]{{20, 5}, {20, 14}, {6, 14}}, false, false);
                g.camino(new float[][]{{10.5f, 9.5f}, {5.5f, 14}, {10.5f, 18.5f}}, false, false);
                break;
            case "open":
                g.rect(5, 5, 19, 19, 2);
                g.camino(new float[][]{{10, 14}, {19, 5}}, false, false);
                g.camino(new float[][]{{13, 5}, {19, 5}, {19, 11}}, false, false);
                break;
            case "chart":
                g.linea(4, 4, 4, 20); g.linea(4, 20, 20.5f, 20);
                g.linea(8.5f, 16, 8.5f, 11); g.linea(13, 16, 13, 7.5f);
                g.linea(17.5f, 16, 17.5f, 13);
                break;
            case "browser":
                g.circulo(12, 12, 8.5f);
                g.linea(3.5f, 12, 20.5f, 12);
                g.arco(8, 3.5f, 16, 20.5f, 90, 180);
                g.arco(8, 3.5f, 16, 20.5f, -90, 180);
                break;
            case "image":
                g.rect(3.5f, 5, 20.5f, 19, 2);
                g.punto(8.5f, 10, 1.6f);
                g.camino(new float[][]{{4, 17.5f}, {10, 12}, {14, 15.5f}, {17, 13}, {20, 16}}, false, false);
                break;
            case "cast":
                g.rect(3.5f, 5, 20.5f, 17, 2);
                g.arco(4.5f, 13, 11, 19.5f, 180, 90);
                g.punto(6.8f, 17.2f, 1.4f);
                break;
            case "zoom-in":
                g.circulo(10.5f, 10.5f, 6.5f);
                g.linea(15.5f, 15.5f, 21, 21);
                g.linea(10.5f, 7.5f, 10.5f, 13.5f); g.linea(7.5f, 10.5f, 13.5f, 10.5f);
                break;
            case "zoom-out":
                g.circulo(10.5f, 10.5f, 6.5f);
                g.linea(15.5f, 15.5f, 21, 21);
                g.linea(7.5f, 10.5f, 13.5f, 10.5f);
                break;
            case "contrast":
                g.circulo(12, 12, 8.5f);
                g.arco(5.5f, 5.5f, 18.5f, 18.5f, 90, 180);
                g.linea(12, 3.5f, 12, 20.5f);
                break;
            case "disc":
                g.circulo(12, 12, 8.5f);
                g.circulo(12, 12, 2.6f);
                break;
            case "copy":
                g.rect(9, 9, 20, 20, 2);
                g.camino(new float[][]{{15, 9}, {15, 4.5f}, {4.5f, 4.5f}, {4.5f, 15}, {9, 15}}, false, false);
                break;
            case "paste":
                g.rect(6, 4.5f, 18, 20.5f, 2);
                g.rect(9, 2.5f, 15, 7, 1.5f);
                g.linea(9.5f, 12, 14.5f, 12); g.linea(9.5f, 16, 14.5f, 16);
                break;
            case "cut":
                g.circulo(6.5f, 6.5f, 2.8f); g.circulo(6.5f, 17.5f, 2.8f);
                g.linea(8.8f, 8.2f, 20, 19); g.linea(8.8f, 15.8f, 20, 5);
                break;
            case "history":
                g.arco(4.5f, 4.5f, 19.5f, 19.5f, -40, 300);
                g.camino(new float[][]{{4.5f, 4}, {4.8f, 9.5f}, {10, 8.4f}}, false, false);
                g.linea(12, 8, 12, 12.5f); g.linea(12, 12.5f, 15.5f, 14);
                break;
            case "video": case "film":
                g.rect(3.5f, 6, 20.5f, 18, 2);
                g.linea(8, 6, 8, 18); g.linea(16, 6, 16, 18);
                g.linea(3.5f, 10, 8, 10); g.linea(3.5f, 14, 8, 14);
                g.linea(16, 10, 20.5f, 10); g.linea(16, 14, 20.5f, 14);
                break;
            case "subtitle":
                g.rect(3, 6, 21, 18, 2.5f);
                g.linea(6.5f, 11, 13, 11); g.linea(15, 11, 17.5f, 11);
                g.linea(6.5f, 14.5f, 10, 14.5f); g.linea(12, 14.5f, 17.5f, 14.5f);
                break;
            case "audio": case "music":
                g.camino(new float[][]{{9, 18.5f}, {9, 6}, {19, 4}, {19, 16}}, false, false);
                g.circulo(6.5f, 18.5f, 2.7f); g.circulo(16.5f, 16, 2.7f);
                break;
            case "speed":
                g.arco(4, 5, 20, 21, 180, 180);
                g.linea(12, 15, 16.5f, 9.5f);
                g.punto(12, 15, 1.8f);
                break;
            case "list":
                g.linea(9, 6.5f, 20, 6.5f); g.punto(5, 6.5f, 1.4f);
                g.linea(9, 12, 20, 12); g.punto(5, 12, 1.4f);
                g.linea(9, 17.5f, 20, 17.5f); g.punto(5, 17.5f, 1.4f);
                break;
            case "camera":
                g.rect(3, 8, 21, 19, 2.5f);
                g.camino(new float[][]{{8.5f, 8}, {10, 5}, {14, 5}, {15.5f, 8}}, false, false);
                g.circulo(12, 13.5f, 3.4f);
                break;
            case "aspect":
                g.rect(3, 7, 21, 17, 2);
                g.camino(new float[][]{{7, 14.5f}, {7, 10}, {11.5f, 10}}, false, false);
                g.camino(new float[][]{{17, 9.5f}, {17, 14}, {12.5f, 14}}, false, false);
                break;
            case "crop":
                g.camino(new float[][]{{7, 3.5f}, {7, 17}, {20.5f, 17}}, false, false);
                g.camino(new float[][]{{3.5f, 7}, {17, 7}, {17, 20.5f}}, false, false);
                break;
            case "info":
                g.circulo(12, 12, 8.5f);
                g.punto(12, 8, 1.6f);
                g.linea(12, 11.5f, 12, 16.5f);
                break;
            case "chapter":
                g.rect(5, 4, 19, 20, 2);
                g.linea(9.5f, 4, 9.5f, 20);
                g.linea(12.5f, 9, 16.5f, 9); g.linea(12.5f, 13, 16.5f, 13);
                break;
            case "clock":
                g.circulo(12, 12, 8.5f);
                g.linea(12, 7.5f, 12, 12.5f); g.linea(12, 12.5f, 15.8f, 14.2f);
                break;
            case "shuffle":
                g.camino(new float[][]{{4, 7}, {9, 7}, {15, 17}, {20, 17}}, false, false);
                g.camino(new float[][]{{4, 17}, {9, 17}, {15, 7}, {20, 7}}, false, false);
                g.camino(new float[][]{{16.5f, 13.8f}, {20.5f, 17}, {16.5f, 20.2f}}, false, false);
                g.camino(new float[][]{{16.5f, 3.8f}, {20.5f, 7}, {16.5f, 10.2f}}, false, false);
                break;
            case "repeat":
                g.arco(5, 5, 19, 19, -30, 300);
                g.camino(new float[][]{{19.5f, 3.5f}, {19, 9}, {13.8f, 7.6f}}, false, false);
                g.punto(12, 12, 1.8f);
                break;
            case "heart":
                g.arco(4, 5, 12.5f, 13.5f, 180, 180);
                g.arco(11.5f, 5, 20, 13.5f, 180, 180);
                g.camino(new float[][]{{4.3f, 11.5f}, {12, 20}, {19.7f, 11.5f}}, false, false);
                break;
            case "tv":
                g.rect(3, 6.5f, 21, 17.5f, 2);
                g.linea(9, 21, 15, 21);
                g.camino(new float[][]{{10, 9.5f}, {15, 12}, {10, 14.5f}}, true, true);
                break;
            case "dots":
                g.punto(5.5f, 12, 1.7f); g.punto(12, 12, 1.7f); g.punto(18.5f, 12, 1.7f);
                break;
            case "presentation": case "slide":
                g.rect(3.5f, 4.5f, 20.5f, 15.5f, 2);
                g.linea(12, 15.5f, 12, 19);
                g.linea(7, 20.5f, 17, 20.5f);
                g.linea(7.5f, 12, 11, 8.5f); g.linea(11, 8.5f, 13.5f, 10.5f);
                g.linea(13.5f, 10.5f, 16.5f, 7.5f);
                break;
            case "tab":
                g.rect(3.5f, 7, 20.5f, 17, 2.5f);
                g.linea(7, 12, 14, 12);
                g.camino(new float[][]{{11.5f, 8.8f}, {14.8f, 12}, {11.5f, 15.2f}}, false, false);
                break;
            case "bookmark":
                g.camino(new float[][]{{7, 3.5f}, {17, 3.5f}, {17, 20.5f}, {12, 16}, {7, 20.5f}}, true, false);
                break;
            case "fullscreen-exit":
                g.camino(new float[][]{{9, 4}, {9, 9}, {4, 9}}, false, false);
                g.camino(new float[][]{{15, 4}, {15, 9}, {20, 9}}, false, false);
                g.camino(new float[][]{{20, 15}, {15, 15}, {15, 20}}, false, false);
                g.camino(new float[][]{{4, 15}, {9, 15}, {9, 20}}, false, false);
                break;
            case "pip":
                g.rect(3.5f, 5.5f, 20.5f, 18.5f, 2);
                g.rect(12, 11.5f, 18.5f, 16.5f, 1.5f);
                break;
            case "video-cam":
                g.rect(3, 7.5f, 15.5f, 16.5f, 2.5f);
                g.camino(new float[][]{{15.5f, 11}, {21, 7.5f}, {21, 16.5f}, {15.5f, 13}}, true, false);
                break;
            case "share":
                g.circulo(6, 12, 2.8f); g.circulo(17.5f, 5.5f, 2.8f);
                g.circulo(17.5f, 18.5f, 2.8f);
                g.linea(8.5f, 10.8f, 15, 6.8f); g.linea(8.5f, 13.2f, 15, 17.2f);
                break;
            case "user":
                g.circulo(12, 8.5f, 3.8f);
                g.arco(5, 13.5f, 19, 24, 180, 180);
                break;
            case "hand":
                g.camino(new float[][]{{8, 20.5f}, {8, 11}, {8, 5.5f}}, false, false);
                g.linea(11.5f, 11, 11.5f, 4.5f);
                g.linea(15, 11, 15, 5.5f);
                g.camino(new float[][]{{18.5f, 12}, {18.5f, 15}, {16, 20.5f}, {8, 20.5f}}, false, false);
                break;
            case "cube":
                g.camino(new float[][]{{12, 3.5f}, {20, 7.5f}, {20, 16.5f}, {12, 20.5f},
                        {4, 16.5f}, {4, 7.5f}}, true, false);
                g.camino(new float[][]{{4, 7.5f}, {12, 11.5f}, {20, 7.5f}}, false, false);
                g.linea(12, 11.5f, 12, 20.5f);
                break;
            case "rotate":
                g.arco(5, 5, 19, 19, 60, 300);
                g.camino(new float[][]{{4.5f, 3.5f}, {5, 9}, {10.2f, 7.6f}}, false, false);
                break;
            case "save":
                g.camino(new float[][]{{5, 4}, {16, 4}, {19.5f, 7.5f}, {19.5f, 20}, {5, 20}}, true, false);
                g.rect(8.5f, 4, 15.5f, 9.5f, 1);
                g.rect(8, 14, 16.5f, 20, 1);
                break;
            case "game":
                g.camino(new float[][]{{7, 8}, {17, 8}, {20.5f, 16}, {17.5f, 18.5f},
                        {14.5f, 15.5f}, {9.5f, 15.5f}, {6.5f, 18.5f}, {3.5f, 16}}, true, false);
                g.linea(8, 11.5f, 8, 14.5f); g.linea(6.5f, 13, 9.5f, 13);
                g.punto(15.5f, 11.8f, 1.3f); g.punto(17.8f, 14, 1.3f);
                break;
            case "print":
                g.rect(7, 3.5f, 17, 8.5f, 1);
                g.rect(4, 8.5f, 20, 16, 2);
                g.rect(7, 13.5f, 17, 20.5f, 1);
                break;
            default:
                g.circulo(12, 12, 7);
                g.punto(12, 12, 2);
                break;
        }
    }
}
