package com.ericksproductions.nexaremote;

import java.util.List;

/**
 * Tests unitarios del diff de «Escribir en vivo» con el corrector del
 * teclado: autocorrección de palabra completa, sugerencia tocada,
 * autocapitalización, acentos/ñ, borrado tras corrección, pegar y
 * dictado. Cada secuencia se simula sobre el texto de la PC y debe
 * terminar exacta, sin duplicar ni perder caracteres.
 */
public final class PruebaCapturaEnVivo {
    private static int fallos = 0;
    private static int total = 0;
    private static final String C = "";

    private static void ops(String nombre, String antes, String ahora,
                            String esperado) {
        total++;
        List<CapturaEnVivo.Op> ops = CapturaEnVivo.diff(antes, ahora);
        StringBuilder sb = new StringBuilder();
        for (CapturaEnVivo.Op op : ops) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(op.toString());
        }
        String real = sb.toString();
        if (!esperado.equals(real)) {
            fallos++;
            System.out.println("FALLO " + nombre + ": esperado [" + esperado
                    + "] real [" + real + "]");
        } else {
            System.out.println("ok    " + nombre);
        }
    }


    private static void secuencia(String nombre, String[] campo,
                                  String esperadoPc) {
        total++;
        String pc = "";
        for (int i = 1; i < campo.length; i++)
            pc = CapturaEnVivo.aplicar(pc,
                    CapturaEnVivo.diff(campo[i - 1], campo[i]));
        if (!esperadoPc.equals(pc)) {
            fallos++;
            System.out.println("FALLO " + nombre + ": esperado [" + esperadoPc
                    + "] real [" + pc + "]");
        } else {
            System.out.println("ok    " + nombre);
        }
    }

    public static void main(String[] args) {
        ops("sin cambio", C, C, "");
        ops("una letra", C, C + "a", "texto:a");
        ops("palabra", C, C + "hola", "texto:hola");
        ops("acentos y enie", C, C + "camión ñandú", "texto:camión ñandú");
        ops("mayusculas y numeros", C, C + "OK 123", "texto:OK 123");
        ops("simbolos", C, C + "¿qué? ¡sí!", "texto:¿qué? ¡sí!");
        ops("borrar una letra", C + "hola", C + "hol", "borrar:1");
        ops("borrar varias", C + "hola", C, "borrar:4");
        ops("pegar texto largo", C, C + "texto pegado completo",
                "texto:texto pegado completo");
        ops("enter", C, C + "\n", "enter");
        ops("texto con enter", C, C + "línea1\nlínea2",
                "texto:línea1 | enter | texto:línea2");
        ops("autocorrector sustituye", C + "casa", C + "caza",
                "borrar:2 | texto:za");
        ops("autocorrector acentua", C + "camion", C + "camión",
                "borrar:2 | texto:ón");
        ops("reescritura con sufijo", C + "hola mundo", C + "ola mundo",
                "borrar:10 | texto:ola mundo");
        ops("sustituir todo", C + "abc", C + "xyz",
                "borrar:3 | texto:xyz");


        // Secuencias completas con composición del corrector (Gboard):
        // el campo evoluciona y la PC debe terminar con el texto final.
        secuencia("autocorreccion al espacio",
                new String[]{"", "h", "ho", "holaa", "hola "},
                "hola ");
        secuencia("sugerencia tocada sustituye palabra",
                new String[]{"", "camion", "camión"},
                "camión");
        secuencia("autocapitalizacion inicio de frase",
                new String[]{"", "hola. ", "hola. q", "hola. Que tal"},
                "hola. Que tal");
        secuencia("mayuscula inicial corregida",
                new String[]{"", "h", "Hola"},
                "Hola");
        secuencia("acentos y enie con corrector",
                new String[]{"", "el nino", "el niño", "el niño comio",
                        "el niño comió"},
                "el niño comió");
        secuencia("borrado tras correccion",
                new String[]{"", "casa", "caza", "caz", "ca"},
                "ca");
        secuencia("pegar texto con saltos",
                new String[]{"", "uno\ndos\ntres"},
                "uno\ndos\ntres");
        secuencia("dictado por voz por trozos",
                new String[]{"", "esto es", "esto es una prueba",
                        "esto es una prueba."},
                "esto es una prueba.");
        secuencia("emoji un solo borrado",
                new String[]{"", "ok \uD83D\uDE00", "ok "},
                "ok ");

        System.out.println(fallos == 0
                ? "CAPTURA EN VIVO: " + total + "/" + total + " en verde"
                : "CAPTURA EN VIVO: " + fallos + " fallos de " + total);
        if (fallos > 0) System.exit(1);
    }
}
