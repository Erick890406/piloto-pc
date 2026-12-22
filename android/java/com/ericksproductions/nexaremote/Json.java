package com.ericksproductions.nexaremote;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON propio, sin dependencias: parseo y escritura completos
 * (objetos, listas, textos con escapes Unicode, números, booleanos, null).
 * Los objetos son LinkedHashMap, las listas ArrayList, los números Double
 * (o Long si son enteros sin punto ni exponente y caben en un long).
 */
public final class Json {
    private Json() {}

    public static Object parse(String texto) {
        if (texto == null) throw new IllegalArgumentException("JSON nulo");
        Parser p = new Parser(texto);
        p.espacios();
        Object v = p.valor();
        p.espacios();
        if (p.pos != texto.length()) throw new IllegalArgumentException("Sobra texto tras el JSON en " + p.pos);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> objeto(String texto) {
        Object v = parse(texto);
        if (v instanceof Map) return (Map<String, Object>) v;
        throw new IllegalArgumentException("Se esperaba un objeto JSON");
    }

    public static String escribir(Object valor) {
        StringBuilder sb = new StringBuilder();
        escribirEn(sb, valor);
        return sb.toString();
    }

    private static void escribirEn(StringBuilder sb, Object v) {
        if (v == null) { sb.append("null"); return; }
        if (v instanceof String) { escribirTexto(sb, (String) v); return; }
        if (v instanceof Boolean) { sb.append(v.toString()); return; }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (v instanceof Double || v instanceof Float) {
                if (Double.isNaN(d) || Double.isInfinite(d)) { sb.append("null"); return; }
                if (d == Math.rint(d) && Math.abs(d) < 1e15) { sb.append(Long.toString((long) d)); return; }
            }
            sb.append(v.toString());
            return;
        }
        if (v instanceof Map) {
            sb.append('{');
            boolean primero = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!primero) sb.append(',');
                primero = false;
                escribirTexto(sb, String.valueOf(e.getKey()));
                sb.append(':');
                escribirEn(sb, e.getValue());
            }
            sb.append('}');
            return;
        }
        if (v instanceof Iterable) {
            sb.append('[');
            boolean primero = true;
            for (Object o : (Iterable<?>) v) {
                if (!primero) sb.append(',');
                primero = false;
                escribirEn(sb, o);
            }
            sb.append(']');
            return;
        }
        if (v instanceof Object[]) {
            sb.append('[');
            Object[] arr = (Object[]) v;
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(',');
                escribirEn(sb, arr[i]);
            }
            sb.append(']');
            return;
        }
        escribirTexto(sb, String.valueOf(v));
    }

    private static void escribirTexto(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    // ---- Accesos cómodos sobre mapas ya parseados ----

    public static Map<String, Object> mapa(Object... pares) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < pares.length; i += 2) m.put(String.valueOf(pares[i]), pares[i + 1]);
        return m;
    }

    public static String texto(Map<String, Object> m, String clave) { return texto(m, clave, null); }

    public static String texto(Map<String, Object> m, String clave, String defecto) {
        if (m == null) return defecto;
        Object v = m.get(clave);
        return v == null ? defecto : String.valueOf(v);
    }

    public static double numero(Map<String, Object> m, String clave, double defecto) {
        if (m == null) return defecto;
        Object v = m.get(clave);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) {
            try { return Double.parseDouble((String) v); } catch (NumberFormatException e) { return defecto; }
        }
        return defecto;
    }

    public static boolean bool(Map<String, Object> m, String clave, boolean defecto) {
        if (m == null) return defecto;
        Object v = m.get(clave);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        return defecto;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> sub(Map<String, Object> m, String clave) {
        if (m == null) return null;
        Object v = m.get(clave);
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> lista(Map<String, Object> m, String clave) {
        if (m == null) return new ArrayList<Object>();
        Object v = m.get(clave);
        return v instanceof List ? (List<Object>) v : new ArrayList<Object>();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> comoMapa(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    private static final class Parser {
        final String s;
        int pos;
        Parser(String s) { this.s = s; }

        void espacios() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        Object valor() {
            if (pos >= s.length()) throw new IllegalArgumentException("JSON incompleto");
            char c = s.charAt(pos);
            switch (c) {
                case '{': return objeto();
                case '[': return lista();
                case '"': return texto();
                case 't': literal("true"); return Boolean.TRUE;
                case 'f': literal("false"); return Boolean.FALSE;
                case 'n': literal("null"); return null;
                default: return numero();
            }
        }

        void literal(String lit) {
            if (!s.regionMatches(pos, lit, 0, lit.length()))
                throw new IllegalArgumentException("Literal inválido en " + pos);
            pos += lit.length();
        }

        Map<String, Object> objeto() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            pos++; // {
            espacios();
            if (pos < s.length() && s.charAt(pos) == '}') { pos++; return m; }
            while (true) {
                espacios();
                if (pos >= s.length() || s.charAt(pos) != '"')
                    throw new IllegalArgumentException("Se esperaba una clave en " + pos);
                String clave = texto();
                espacios();
                if (pos >= s.length() || s.charAt(pos) != ':')
                    throw new IllegalArgumentException("Se esperaba ':' en " + pos);
                pos++;
                espacios();
                m.put(clave, valor());
                espacios();
                if (pos >= s.length()) throw new IllegalArgumentException("Objeto sin cerrar");
                char c = s.charAt(pos++);
                if (c == '}') return m;
                if (c != ',') throw new IllegalArgumentException("Se esperaba ',' en " + (pos - 1));
            }
        }

        List<Object> lista() {
            List<Object> l = new ArrayList<Object>();
            pos++; // [
            espacios();
            if (pos < s.length() && s.charAt(pos) == ']') { pos++; return l; }
            while (true) {
                espacios();
                l.add(valor());
                espacios();
                if (pos >= s.length()) throw new IllegalArgumentException("Lista sin cerrar");
                char c = s.charAt(pos++);
                if (c == ']') return l;
                if (c != ',') throw new IllegalArgumentException("Se esperaba ',' en " + (pos - 1));
            }
        }

        String texto() {
            StringBuilder sb = new StringBuilder();
            pos++; // comilla inicial
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) break;
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("Escape \\u incompleto");
                            int codigo = Integer.parseInt(s.substring(pos, pos + 4), 16);
                            pos += 4;
                            // Par sustituto: si sigue \uDC00-\uDFFF se combina solo al añadir ambos char.
                            sb.append((char) codigo);
                            break;
                        default: throw new IllegalArgumentException("Escape inválido: \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Texto sin cerrar");
        }

        Object numero() {
            int inicio = pos;
            if (pos < s.length() && s.charAt(pos) == '-') pos++;
            boolean decimal = false;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c >= '0' && c <= '9') pos++;
                else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    if (c == '.' || c == 'e' || c == 'E') decimal = true;
                    pos++;
                } else break;
            }
            if (inicio == pos) throw new IllegalArgumentException("Valor inválido en " + pos);
            String num = s.substring(inicio, pos);
            try {
                if (!decimal) {
                    try { return Long.parseLong(num); }
                    catch (NumberFormatException grande) { return Double.parseDouble(num); }
                }
                return Double.parseDouble(num);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Número inválido: " + num);
            }
        }
    }
}
