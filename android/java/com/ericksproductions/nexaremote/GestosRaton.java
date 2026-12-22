package com.ericksproductions.nexaremote;

/**
 * Decisión pura de gestos del trackpad (también en el modo combinado
 * ratón + teclado): qué pasa al soltar según dedos, recorrido y tiempo.
 * Probada con tests sin Android.
 */
public final class GestosRaton {
    private GestosRaton() {}

    public enum AlSoltar { NADA, CLIC_IZQUIERDO, CLIC_DERECHO, SOLTAR_ARRASTRE }

    public static AlSoltar alSoltar(int maxPunteros, boolean movio,
                                    long duracionMs, boolean arrastrando) {
        if (arrastrando) return AlSoltar.SOLTAR_ARRASTRE;
        if (!movio && duracionMs < 350)
            return maxPunteros >= 2 ? AlSoltar.CLIC_DERECHO
                    : AlSoltar.CLIC_IZQUIERDO;
        return AlSoltar.NADA;
    }

    /** Dos dedos: ¿pellizco (zoom) o desplazamiento (rueda)? */
    public static boolean esPellizco(float cambioDistancia, float cambioCentro) {
        return Math.abs(cambioDistancia) > Math.abs(cambioCentro) * 1.6f;
    }
}
