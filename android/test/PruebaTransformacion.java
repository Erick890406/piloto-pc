package com.ericksproductions.nexaremote;

/**
 * Tests unitarios de coordenadas de la vista Pantalla (zoom/pan):
 * esquinas, centro, zoom máximo, pan en límites y foco del pellizco.
 * Sin Android: se compila y corre en la VM con javac/java.
 */
public final class PruebaTransformacion {
    private static int fallos = 0;
    private static int total = 0;

    private static void cerca(String nombre, float esperado, float real, float tol) {
        total++;
        if (Math.abs(esperado - real) > tol) {
            fallos++;
            System.out.println("FALLO " + nombre + ": esperado " + esperado
                    + " real " + real);
        } else {
            System.out.println("ok    " + nombre);
        }
    }

    private static void cierto(String nombre, boolean condicion) {
        total++;
        if (!condicion) {
            fallos++;
            System.out.println("FALLO " + nombre);
        } else {
            System.out.println("ok    " + nombre);
        }
    }

    public static void main(String[] args) {
        // Vista apaisada 2400x1080, imagen 1920x1080 (PC de Erick).
        TransformacionPantalla t = new TransformacionPantalla();
        t.fijarVista(2400, 1080);
        t.fijarImagen(1920, 1080);

        // Ajuste 1x: esquinas y centro.
        float[] e = t.aImagen(240, 0);
        cerca("1x esquina sup-izq x", 0f, e[0], 0.001f);
        cerca("1x esquina sup-izq y", 0f, e[1], 0.001f);
        e = t.aImagen(2160, 1080);
        cerca("1x esquina inf-der x", 1f, e[0], 0.001f);
        cerca("1x esquina inf-der y", 1f, e[1], 0.001f);
        e = t.aImagen(1200, 540);
        cerca("1x centro x", 0.5f, e[0], 0.001f);
        cerca("1x centro y", 0.5f, e[1], 0.001f);

        // Ida y vuelta en varios puntos con zoom 2.5 centrado en un foco.
        t.aplicarZoom(2.5f, 900, 400);
        cerca("zoom tras pellizco", 2.5f, t.zoom(), 0.001f);
        float[][] puntos = {{0f, 0f}, {1f, 1f}, {0.5f, 0.5f}, {0.25f, 0.75f}, {1f, 0f}};
        for (float[] p : puntos) {
            float[] v = t.aVista(p[0], p[1]);
            float[] vuelta = t.aImagen(v[0], v[1]);
            cerca("ida-vuelta zoom x " + p[0] + "," + p[1], p[0], vuelta[0], 0.001f);
            cerca("ida-vuelta zoom y " + p[0] + "," + p[1], p[1], vuelta[1], 0.001f);
        }

        // El punto bajo el foco no se mueve al pellizcar.
        TransformacionPantalla t2 = new TransformacionPantalla();
        t2.fijarVista(2400, 1080);
        t2.fijarImagen(1920, 1080);
        float[] bajoFoco = t2.aImagen(1500, 300);
        t2.aplicarZoom(3f, 1500, 300);
        float[] trasZoom = t2.aImagen(1500, 300);
        cerca("foco fijo x", bajoFoco[0], trasZoom[0], 0.002f);
        cerca("foco fijo y", bajoFoco[1], trasZoom[1], 0.002f);

        // Zoom máximo 5x y mínimo 1x.
        t2.aplicarZoom(100f, 1200, 540);
        cerca("zoom maximo", 5f, t2.zoom(), 0.001f);
        t2.aplicarZoom(0.0001f, 1200, 540);
        cerca("zoom minimo", 1f, t2.zoom(), 0.001f);
        cierto("sin zoom tras minimo", !t2.conZoom());

        // Pan en límites: no se puede perder la imagen.
        TransformacionPantalla t3 = new TransformacionPantalla();
        t3.fijarVista(2400, 1080);
        t3.fijarImagen(1920, 1080);
        t3.aplicarZoom(2f, 1200, 540);
        t3.desplazar(100000, 100000);
        float[] r = t3.rectDibujado();
        cierto("pan limite: borde izq no entra", r[0] <= 0.5f);
        cierto("pan limite: borde sup no entra", r[1] <= 0.5f);
        t3.desplazar(-200000, -200000);
        r = t3.rectDibujado();
        cierto("pan limite: borde der no entra", r[0] + r[2] >= 2399.5f);
        cierto("pan limite: borde inf no entra", r[1] + r[3] >= 1079.5f);
        // Con pan al límite, la esquina visible mapea dentro de la imagen.
        float[] esquina = t3.aImagen(0, 0);
        cierto("pan limite: esquina en imagen",
                esquina[0] >= 0f && esquina[0] <= 1f && esquina[1] >= 0f && esquina[1] <= 1f);

        // Doble toque alterna ajuste/zoom y el punto tocado queda centrado-ish.
        TransformacionPantalla t4 = new TransformacionPantalla();
        t4.fijarVista(1080, 2400); // vertical
        t4.fijarImagen(1920, 1080);
        t4.dobleToque(540, 1200);
        cerca("doble toque zoom", 2.5f, t4.zoom(), 0.001f);
        cierto("doble toque conZoom", t4.conZoom());
        t4.dobleToque(540, 1200);
        cerca("doble toque vuelve a 1x", 1f, t4.zoom(), 0.001f);
        cerca("doble toque pan cero", 0f, t4.panX() + t4.panY(), 0.001f);

        // Ajustar tras zoom+pan.
        t4.aplicarZoom(4f, 200, 200);
        t4.desplazar(300, -200);
        t4.ajustar();
        cerca("ajustar zoom", 1f, t4.zoom(), 0.001f);
        float[] c = t4.aImagen(540, 1200);
        cerca("ajustar centro x", 0.5f, c[0], 0.001f);
        cerca("ajustar centro y", 0.5f, c[1], 0.001f);

        // Clic con zoom máximo en esquina visible mapea al punto correcto:
        // zoom 5 en el centro, el centro de la vista sigue siendo 0.5,0.5.
        TransformacionPantalla t5 = new TransformacionPantalla();
        t5.fijarVista(2400, 1080);
        t5.fijarImagen(1920, 1080);
        t5.aplicarZoom(5f, 1200, 540);
        float[] centro = t5.aImagen(1200, 540);
        cerca("zoom5 centro x", 0.5f, centro[0], 0.001f);
        cerca("zoom5 centro y", 0.5f, centro[1], 0.001f);
        // Un cuarto de vista a la derecha = 0.5 + (600/(1920*5)) en fx.
        float[] cuarto = t5.aImagen(1800, 540);
        cerca("zoom5 cuarto x", 0.5625f, cuarto[0], 0.002f);

        System.out.println(fallos == 0
                ? "TRANSFORMACION: " + total + "/" + total + " en verde"
                : "TRANSFORMACION: " + fallos + " fallos de " + total);
        if (fallos > 0) System.exit(1);
    }
}
