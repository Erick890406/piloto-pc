package com.ericksproductions.nexaremote;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Distribución de teclado de PC y máquina de modificadores del teclado
 * extendido. Clase pura sin Android, probada con tests: filas completas,
 * modificadores combinables de un solo uso que se liberan tras la tecla,
 * bloqueo solo deliberado y red de seguridad al salir.
 */
public final class TecladoPc {
    private TecladoPc() {}

    public static final class Tecla {
        public final String etiqueta;
        public final String codigo;
        public final float ancho; // en unidades de tecla
        public final boolean modificador;

        Tecla(String etiqueta, String codigo, float ancho, boolean modificador) {
            this.etiqueta = etiqueta;
            this.codigo = codigo;
            this.ancho = ancho;
            this.modificador = modificador;
        }
    }

    private static Tecla t(String etiqueta, String codigo) {
        return new Tecla(etiqueta, codigo, 1f, false);
    }

    private static Tecla t(String etiqueta, String codigo, float ancho) {
        return new Tecla(etiqueta, codigo, ancho, false);
    }

    private static Tecla mod(String etiqueta, String codigo, float ancho) {
        return new Tecla(etiqueta, codigo, ancho, true);
    }

    private static List<Tecla> fila(Tecla... teclas) {
        List<Tecla> f = new ArrayList<Tecla>();
        for (Tecla tecla : teclas) f.add(tecla);
        return f;
    }

    private static List<Tecla> letras(String letras) {
        List<Tecla> f = new ArrayList<Tecla>();
        for (int i = 0; i < letras.length(); i++) {
            String c = letras.substring(i, i + 1);
            f.add(t(c, c.toLowerCase(java.util.Locale.US)));
        }
        return f;
    }

    /**
     * Filas del teclado de PC. Con {@code numerico} incluye bloque de
     * navegación y numérico a la derecha (apaisado); sin él, solo el
     * bloque principal con navegación integrada en las filas.
     */
    public static List<List<Tecla>> filas(boolean numerico) {
        List<List<Tecla>> filas = new ArrayList<List<Tecla>>();

        List<Tecla> f = fila(t("Esc", "esc", 1.5f));
        for (int i = 1; i <= 12; i++) f.add(t("F" + i, "f" + i));
        f.add(t("Imp Pant", "printscreen", 1.5f));
        f.add(t("Bloq Despl", "scrolllock", 1.5f));
        f.add(t("Pausa", "pause", 1.5f));
        filas.add(f);

        List<Tecla> numeros = fila(t("`", "grave"));
        String digitos = "1234567890";
        for (int i = 0; i < digitos.length(); i++)
            numeros.add(t(digitos.substring(i, i + 1), digitos.substring(i, i + 1)));
        numeros.add(t("-", "minus"));
        numeros.add(t("=", "plus"));
        numeros.add(t("Borrar", "backspace", 2f));
        numeros.add(t("Insert", "insert"));
        numeros.add(t("Inicio", "home"));
        numeros.add(t("Re Pág", "pageup"));
        if (numerico) {
            numeros.add(t("Bloq Num", "numlock", 1.5f));
            numeros.add(t("/", "divide"));
            numeros.add(t("*", "multiply"));
            numeros.add(t("-", "subtract"));
        }
        filas.add(numeros);

        List<Tecla> q = fila(t("Tab", "tab", 1.5f));
        q.addAll(letras("QWERTYUIOP"));
        q.add(t("[", "bracketleft"));
        q.add(t("]", "bracketright"));
        q.add(t("\\", "backslash", 1.5f));
        q.add(t("Supr", "delete"));
        q.add(t("Fin", "end"));
        q.add(t("Av Pág", "pagedown"));
        if (numerico) {
            q.add(t("7", "numpad7"));
            q.add(t("8", "numpad8"));
            q.add(t("9", "numpad9"));
            q.add(t("+", "add"));
        }
        filas.add(q);

        List<Tecla> a = fila(t("Bloq Mayús", "capslock", 1.75f));
        a.addAll(letras("ASDFGHJKL"));
        a.add(t("Ñ", "ñ"));
        a.add(t(";", "semicolon"));
        a.add(t("'", "quote"));
        a.add(t("Enter", "enter", 2.25f));
        if (numerico) {
            a.add(t("", "vacio", 3f));
            a.add(t("4", "numpad4"));
            a.add(t("5", "numpad5"));
            a.add(t("6", "numpad6"));
            a.add(t("", "vacio"));
        }
        filas.add(a);

        List<Tecla> z = fila(mod("Shift", "shift", 2.25f));
        z.addAll(letras("ZXCVBNM"));
        z.add(t(",", "comma"));
        z.add(t(".", "period"));
        z.add(t("/", "slash"));
        z.add(mod("Shift", "shift", 2.75f));
        if (numerico) {
            z.add(t("", "vacio"));
            z.add(t("↑", "up"));
            z.add(t("", "vacio"));
            z.add(t("1", "numpad1"));
            z.add(t("2", "numpad2"));
            z.add(t("3", "numpad3"));
            z.add(t("Enter", "enter"));
        } else {
            z.add(t("↑", "up"));
        }
        filas.add(z);

        List<Tecla> inferior = fila(
                mod("Ctrl", "ctrl", 1.25f),
                mod("Win", "win", 1.25f),
                mod("Alt", "alt", 1.25f),
                t("Espacio", "space", 6.25f),
                mod("AltGr", "altgr", 1.25f),
                t("Menú", "menu", 1.25f),
                mod("Ctrl", "ctrl", 1.25f));
        if (numerico) {
            inferior.add(t("←", "left"));
            inferior.add(t("↓", "down"));
            inferior.add(t("→", "right"));
            inferior.add(t("0", "numpad0", 2f));
            inferior.add(t(".", "decimal"));
            inferior.add(t("", "vacio"));
        } else {
            inferior.add(t("←", "left"));
            inferior.add(t("↓", "down"));
            inferior.add(t("→", "right"));
        }
        filas.add(inferior);
        // Todas las filas miden lo mismo en unidades: sin esto, la fila
        // de función (más corta) estiraba sus teclas y el teclado no
        // llenaba el ancho como uno de PC de verdad.
        float total = 0;
        for (List<Tecla> fila : filas) total = Math.max(total, unidades(fila));
        for (List<Tecla> fila : filas) {
            float falta = total - unidades(fila);
            if (falta > 0.01f) fila.add(t("", "vacio", falta));
        }
        return filas;
    }

    /** Ancho total de una fila en unidades de tecla. */
    public static float unidades(List<Tecla> fila) {
        float u = 0;
        for (Tecla t : fila) u += t.ancho;
        return u;
    }

    /** Unidades totales del teclado (todas las filas miden igual). */
    public static float totalUnidades(boolean numerico) {
        return unidades(filas(numerico).get(0));
    }

    /**
     * Tamaño de letra (sp) para que la etiqueta quepa completa en una
     * tecla de {@code anchoTeclaDp}, sin partirse ni cortarse. Estimación
     * conservadora del ancho de glifo en negrita: 0,55 × tamaño.
     */
    public static float tamanoEtiqueta(String etiqueta, float anchoTeclaDp) {
        if (etiqueta == null || etiqueta.isEmpty()) return 14f;
        float util = Math.max(10f, anchoTeclaDp - 6f);
        float porCaracter = util / (etiqueta.length() * 0.55f);
        float tam = Math.min(15f, porCaracter);
        return Math.max(8f, Math.min(tam, etiqueta.length() <= 2 ? 15f : 13f));
    }

    /** ¿La etiqueta cabe completa con ese tamaño en esa tecla? */
    public static boolean etiquetaCabe(String etiqueta, float anchoTeclaDp,
                                       float tamSp) {
        return etiqueta.length() * tamSp * 0.55f <= anchoTeclaDp - 4f;
    }

    /** Alto de cada fila para llenar el alto útil con 6 filas. */
    public static float altoFila(float altoUtilDp) {
        return Math.max(40f, altoUtilDp / 6f);
    }

    /**
     * Capa Fn del modo combinado: con Fn armado, la fila de números da
     * F1–F12 y las flechas dan navegación, como en un portátil.
     * Devuelve null si la tecla no tiene función Fn.
     */
    public static String teclaFn(String codigo) {
        if (codigo == null) return null;
        switch (codigo) {
            case "1": return "f1"; case "2": return "f2";
            case "3": return "f3"; case "4": return "f4";
            case "5": return "f5"; case "6": return "f6";
            case "7": return "f7"; case "8": return "f8";
            case "9": return "f9"; case "0": return "f10";
            case "minus": return "f11"; case "plus": return "f12";
            case "up": return "pageup"; case "down": return "pagedown";
            case "left": return "home"; case "right": return "end";
            case "backspace": return "delete";
            default: return null;
        }
    }

    /**
     * Modificadores pegajosos de un solo uso: se combinan con la
     * siguiente tecla y se liberan solos. Ninguno queda pegado sin
     * pedirlo; al salir se limpia todo (red de seguridad).
     */
    public static final class Modificadores {
        private final Set<String> activos = new LinkedHashSet<String>();

        /** Toca un modificador: lo activa o lo desactiva. */
        public boolean alternar(String codigo) {
            if (activos.contains(codigo)) {
                activos.remove(codigo);
                return false;
            }
            activos.add(codigo);
            return true;
        }

        public boolean activo(String codigo) { return activos.contains(codigo); }
        public boolean hayActivos() { return !activos.isEmpty(); }

        /**
         * Combo a enviar para una tecla normal; libera los modificadores
         * tras usarlos (Shift de un solo uso no se queda pegado).
         */
        public List<String> comboPara(String codigo) {
            List<String> combo = new ArrayList<String>(activos);
            combo.add(codigo);
            activos.clear();
            return combo;
        }

        /** Al salir/desconectar: nada queda abajo. */
        public void limpiar() { activos.clear(); }
    }
}
