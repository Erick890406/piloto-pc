package com.ericksproductions.nexaremote;

/**
 * Transformación de la vista Pantalla: ajuste (fit) + zoom con pellizco
 * (1x–5x, centrado en el punto del pellizco) + desplazamiento (pan) con
 * límites. Clase pura sin Android para poder probarla con tests unitarios
 * de coordenadas (esquinas, centro, zoom máximo, pan en límites).
 *
 * Modelo: la imagen ajustada a la vista ocupa el rectángulo base
 * (baseX, baseY, baseW, baseH). Con zoom z y pan (panX, panY) en píxeles
 * de vista, un punto de imagen (fx, fy) en 0..1 se dibuja en:
 *   x = centroX + (baseX + fx*baseW - centroX) * z + panX
 * y la inversa convierte un toque a (fx, fy) para mapearlo a la PC.
 */
public final class TransformacionPantalla {
    public static final float ZOOM_MIN = 1f;
    public static final float ZOOM_MAX = 5f;
    public static final float ZOOM_DOBLE_TOQUE = 2.5f;

    private float vistaW, vistaH;
    private float imagenW, imagenH;
    private float zoom = 1f;
    private float panX, panY;

    public void fijarVista(float w, float h) {
        vistaW = Math.max(1f, w);
        vistaH = Math.max(1f, h);
        limitarPan();
    }

    public void fijarImagen(float w, float h) {
        imagenW = Math.max(1f, w);
        imagenH = Math.max(1f, h);
        limitarPan();
    }

    public float zoom() { return zoom; }
    public float panX() { return panX; }
    public float panY() { return panY; }
    public boolean conZoom() { return zoom > 1.05f; }

    /** Rectángulo base (ajuste) como {x, y, ancho, alto} en píxeles de vista. */
    public float[] rectBase() {
        float escala = Math.min(vistaW / imagenW, vistaH / imagenH);
        float w = imagenW * escala;
        float h = imagenH * escala;
        return new float[]{(vistaW - w) / 2f, (vistaH - h) / 2f, w, h};
    }

    /** Rectángulo dibujado con zoom y pan, mismo formato que rectBase(). */
    public float[] rectDibujado() {
        float[] b = rectBase();
        float cx = vistaW / 2f, cy = vistaH / 2f;
        float x = cx + (b[0] - cx) * zoom + panX;
        float y = cy + (b[1] - cy) * zoom + panY;
        return new float[]{x, y, b[2] * zoom, b[3] * zoom};
    }

    /** Punto de imagen 0..1 -> píxeles de vista. */
    public float[] aVista(float fx, float fy) {
        float[] r = rectDibujado();
        return new float[]{r[0] + fx * r[2], r[1] + fy * r[3]};
    }

    /**
     * Toque en píxeles de vista -> punto de imagen 0..1 (recortado).
     * Es la transformación inversa que mapea clic/arrastre/rueda a la PC
     * con cualquier zoom y pan.
     */
    public float[] aImagen(float x, float y) {
        float[] r = rectDibujado();
        float fx = r[2] == 0 ? 0f : (x - r[0]) / r[2];
        float fy = r[3] == 0 ? 0f : (y - r[1]) / r[3];
        return new float[]{recortar(fx), recortar(fy)};
    }

    private static float recortar(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /**
     * Aplica un factor de pellizco manteniendo fijo el punto de imagen que
     * está bajo el foco (centro del pellizco).
     */
    public void aplicarZoom(float factor, float focoX, float focoY) {
        float nuevo = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, zoom * factor));
        if (nuevo == zoom) { limitarPan(); return; }
        float[] antes = aImagenSinRecortar(focoX, focoY);
        zoom = nuevo;
        float[] despues = aVista(antes[0], antes[1]);
        panX += focoX - despues[0];
        panY += focoY - despues[1];
        limitarPan();
    }

    private float[] aImagenSinRecortar(float x, float y) {
        float[] r = rectDibujado();
        return new float[]{(x - r[0]) / r[2], (y - r[1]) / r[3]};
    }

    /** Desplaza la imagen (pan) con límites para no perderla. */
    public void desplazar(float dx, float dy) {
        panX += dx;
        panY += dy;
        limitarPan();
    }

    /** Doble toque: alterna entre ajuste (1x) y zoom en el punto tocado. */
    public void dobleToque(float x, float y) {
        if (conZoom()) {
            ajustar();
        } else {
            aplicarZoom(ZOOM_DOBLE_TOQUE, x, y);
        }
    }

    /** Vuelve a ver toda la pantalla (1x, sin pan). */
    public void ajustar() {
        zoom = 1f;
        panX = 0f;
        panY = 0f;
    }

    /**
     * Límites del pan: si la imagen ampliada es mayor que la vista, sus
     * bordes no pueden entrar en la vista (no se pierde); si es menor en
     * un eje, queda centrada en ese eje.
     */
    private void limitarPan() {
        if (vistaW <= 0 || imagenW <= 0) return;
        float[] b = rectBase();
        float cx = vistaW / 2f, cy = vistaH / 2f;
        float xSinPan = cx + (b[0] - cx) * zoom;
        float ySinPan = cy + (b[1] - cy) * zoom;
        float w = b[2] * zoom, h = b[3] * zoom;
        panX = limitarEje(panX, xSinPan, w, vistaW);
        panY = limitarEje(panY, ySinPan, h, vistaH);
    }

    private static float limitarEje(float pan, float inicioSinPan, float tam, float vista) {
        if (tam <= vista) {
            // Centrado en este eje.
            return (vista - tam) / 2f - inicioSinPan;
        }
        float min = vista - tam - inicioSinPan; // borde derecho pegado
        float max = -inicioSinPan;              // borde izquierdo pegado
        return Math.max(min, Math.min(max, pan));
    }
}
