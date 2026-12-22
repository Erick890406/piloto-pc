package com.ericksproductions.nexaremote;

import java.util.ArrayList;
import java.util.List;

/**
 * Diff de captura del modo «Escribir en vivo»: convierte el cambio del
 * campo de captura en operaciones para la PC (borrar N, escribir texto,
 * Enter). Clase pura sin Android, probada con tests unitarios.
 *
 * El cursor de la PC está siempre al final de lo enviado, así que el
 * diff es de cursor final: se conserva el prefijo común, se borra todo
 * lo que sigue en el texto anterior y se escribe lo que sigue en el
 * nuevo. Así, cuando el corrector del teclado reescribe una palabra ya
 * enviada (autocorrección, sugerencia tocada, autocapitalización), la
 * PC recibe los borrados y el reemplazo exactos, sin duplicar ni
 * desordenar. El campo empieza vacío de verdad (sin centinela) para
 * que el corrector trabaje con contexto natural; el borrado con el
 * campo vacío lo intercepta CampoCaptura.
 */
public final class CapturaEnVivo {

    public static final class Op {
        public final String tipo;   // "borrar" | "texto" | "enter"
        public final String texto;  // para tipo texto
        public final int veces;     // para tipo borrar

        private Op(String tipo, String texto, int veces) {
            this.tipo = tipo;
            this.texto = texto;
            this.veces = veces;
        }

        static Op borrar(int veces) { return new Op("borrar", "", veces); }
        static Op texto(String t) { return new Op("texto", t, 0); }
        static Op enter() { return new Op("enter", "", 0); }

        @Override
        public String toString() {
            if ("borrar".equals(tipo)) return "borrar:" + veces;
            if ("enter".equals(tipo)) return "enter";
            return "texto:" + texto;
        }
    }

    private CapturaEnVivo() {}

    /**
     * Operaciones para pasar de {@code antes} a {@code ahora} con el
     * cursor de la PC al final: borrar hasta el prefijo común y
     * escribir el resto nuevo. Los borrados cuentan puntos de código
     * (un emoji es un Backspace, no dos).
     */
    public static List<Op> diff(String antes, String ahora) {
        List<Op> ops = new ArrayList<Op>();
        if (antes == null) antes = "";
        if (ahora == null) ahora = "";
        if (antes.equals(ahora)) return ops;

        int prefijo = 0;
        int maxPrefijo = Math.min(antes.length(), ahora.length());
        while (prefijo < maxPrefijo
                && antes.charAt(prefijo) == ahora.charAt(prefijo)) prefijo++;
        // No partir un par subrogado en el prefijo común.
        if (prefijo > 0 && prefijo < antes.length()
                && Character.isHighSurrogate(antes.charAt(prefijo - 1))
                && Character.isLowSurrogate(antes.charAt(prefijo))) prefijo--;

        int borrados = antes.codePointCount(prefijo, antes.length());
        String insertado = ahora.substring(prefijo);

        if (borrados > 0) ops.add(Op.borrar(borrados));
        agregarTexto(ops, insertado);
        return ops;
    }

    /** Aplica las operaciones sobre el texto de la PC (para tests). */
    public static String aplicar(String pc, List<Op> ops) {
        StringBuilder sb = new StringBuilder(pc == null ? "" : pc);
        for (Op op : ops) {
            if ("borrar".equals(op.tipo)) {
                for (int i = 0; i < op.veces && sb.length() > 0; i++) {
                    int ultimo = sb.codePointBefore(sb.length());
                    sb.delete(sb.length() - Character.charCount(ultimo),
                            sb.length());
                }
            } else if ("enter".equals(op.tipo)) {
                sb.append('\n');
            } else {
                sb.append(op.texto);
            }
        }
        return sb.toString();
    }

    private static void agregarTexto(List<Op> ops, String texto) {
        if (texto == null || texto.isEmpty()) return;
        StringBuilder actual = new StringBuilder();
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '\n' || c == '\r') {
                if (actual.length() > 0) {
                    ops.add(Op.texto(actual.toString()));
                    actual.setLength(0);
                }
                if (c == '\n') ops.add(Op.enter());
            } else {
                actual.append(c);
            }
        }
        if (actual.length() > 0) ops.add(Op.texto(actual.toString()));
    }
}
