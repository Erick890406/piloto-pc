package com.ericksproductions.nexaremote;

/** Tests de gestos del modo combinado ratón + teclado. */
public final class PruebaGestosRaton {
    private static int fallos = 0;
    private static int total = 0;

    private static void cierto(String nombre, boolean condicion) {
        total++;
        if (!condicion) { fallos++; System.out.println("FALLO " + nombre); }
        else System.out.println("ok    " + nombre);
    }

    public static void main(String[] args) {
        cierto("toque un dedo = clic izquierdo",
                GestosRaton.alSoltar(1, false, 120, false)
                        == GestosRaton.AlSoltar.CLIC_IZQUIERDO);
        cierto("toque dos dedos = clic derecho",
                GestosRaton.alSoltar(2, false, 120, false)
                        == GestosRaton.AlSoltar.CLIC_DERECHO);
        cierto("mover no hace clic",
                GestosRaton.alSoltar(1, true, 120, false)
                        == GestosRaton.AlSoltar.NADA);
        cierto("toque largo sin arrastrar no hace clic",
                GestosRaton.alSoltar(1, false, 600, false)
                        == GestosRaton.AlSoltar.NADA);
        cierto("soltar tras arrastrar suelta el boton",
                GestosRaton.alSoltar(1, true, 900, true)
                        == GestosRaton.AlSoltar.SOLTAR_ARRASTRE);
        cierto("pellizco es zoom", GestosRaton.esPellizco(40f, 5f));
        cierto("dos dedos deslizando es rueda",
                !GestosRaton.esPellizco(5f, 40f));
        System.out.println(fallos == 0
                ? "GESTOS RATON: " + total + "/" + total + " en verde"
                : "GESTOS RATON: " + fallos + " fallos de " + total);
        if (fallos > 0) System.exit(1);
    }
}
