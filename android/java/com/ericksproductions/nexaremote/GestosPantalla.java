package com.ericksproductions.nexaremote;

/**
 * Clasificación pura de gestos de cierre de pantalla completa, para no
 * confundirlos con pellizco, pan, clic ni arrastre en la PC.
 * Probado con tests unitarios.
 */
public final class GestosPantalla {
    private GestosPantalla() {}

    /**
     * Deslizar desde el borde superior hacia abajo (como bajar la
     * cortina) cierra la pantalla completa. Solo con un dedo, empezando
     * en el borde, bajando claro y sin desviarse de lado: un pan con
     * zoom empieza en cualquier parte y un arrastre de ventana exige
     * pulsación larga previa, así que no se confunden.
     */
    public static boolean esCierreDesdeArriba(float inicioY, float dx, float dy,
                                              int punteros, float bordePx,
                                              float minimoPx) {
        if (punteros != 1) return false;
        if (inicioY > bordePx) return false;
        if (dy < minimoPx) return false;
        return Math.abs(dx) < dy * 0.6f;
    }

    /** Toque en la lengüeta del borde superior: despliega controles. */
    public static boolean esToqueLengueta(float x, float y, float vistaW,
                                          float lenguetaAnchoPx,
                                          float lenguetaAltoPx) {
        float centro = vistaW / 2f;
        return y <= lenguetaAltoPx
                && Math.abs(x - centro) <= lenguetaAnchoPx / 2f;
    }
}
