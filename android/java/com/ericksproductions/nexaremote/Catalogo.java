package com.ericksproductions.nexaremote;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catálogo de mandos: esenciales propios integrados + assets/catalogo.json
 * (el del proyecto, copiado en la compilación) + catalog.list del servidor.
 * Mezcla por id: el servidor manda sobre el asset y el asset sobre el
 * integrado, salvo los mandos nativos (trackpad, teclado, pantalla…),
 * que siempre abren su pantalla propia.
 */
public final class Catalogo {
    private Catalogo() {}

    /** Ids que abren pantalla nativa en vez de layout declarativo. */
    public static boolean esNativo(String id) {
        if (id == null) return false;
        String n = id.toLowerCase();
        return n.equals("entrada-basica") || n.equals("trackpad") || n.equals("basic-input")
                || n.equals("teclado") || n.equals("keyboard")
                || n.equals("teclado-extendido") || n.equals("extended-keyboard")
                || n.equals("raton-teclado") || n.equals("mouse-keyboard")
                || n.equals("enviar-texto") || n.equals("send-text")
                || n.equals("pantalla") || n.equals("screen")
                || n.equals("archivos") || n.equals("files") || n.equals("file-manager")
                || n.equals("administrador-tareas") || n.equals("task-manager") || n.equals("procesos")
                || n.equals("ventanas") || n.equals("windows")
                || n.equals("rendimiento") || n.equals("performance")
                || n.equals("portapapeles") || n.equals("clipboard")
                || n.equals("comando") || n.equals("command")
                || n.equals("lanzador") || n.equals("launcher");
    }

    private static final String INTEGRADOS =
            "{\"remotes\":["
            + "{\"id\":\"entrada-basica\",\"name\":\"Entrada básica\",\"category\":\"Esenciales\",\"icon\":\"trackpad\",\"description\":\"Trackpad multitouch y botones de ratón\"},"
            + "{\"id\":\"teclado\",\"name\":\"Teclado\",\"category\":\"Esenciales\",\"icon\":\"keyboard\",\"description\":\"Escribe en la PC desde tu teléfono\"},"
            + "{\"id\":\"raton-teclado\",\"name\":\"Ratón + teclado\",\"category\":\"Esenciales\",\"icon\":\"mouse\",\"description\":\"Escribe y controla el ratón a la vez en la misma pantalla\"},"
            + "{\"id\":\"teclado-extendido\",\"name\":\"Teclado extendido\",\"category\":\"Esenciales\",\"icon\":\"keyboard\",\"description\":\"Ctrl, Alt, Shift, Win, F1-F12 y navegación\"},"
            + "{\"id\":\"enviar-texto\",\"name\":\"Enviar texto\",\"category\":\"Esenciales\",\"icon\":\"text\",\"description\":\"Pega un texto largo en la PC\"},"
            + "{\"id\":\"multimedia\",\"name\":\"Multimedia\",\"category\":\"Esenciales\",\"icon\":\"media\",\"description\":\"Reproducir, pausar, siguiente y volumen\",\"layout\":["
            + "{\"row\":[{\"label\":\"Anterior\",\"icon\":\"prev\",\"action\":{\"type\":\"media\",\"key\":\"prev\"}},"
            + "{\"label\":\"Reproducir/Pausa\",\"icon\":\"play\",\"span\":2,\"action\":{\"type\":\"media\",\"key\":\"playpause\"}},"
            + "{\"label\":\"Siguiente\",\"icon\":\"next\",\"action\":{\"type\":\"media\",\"key\":\"next\"}}]},"
            + "{\"row\":[{\"label\":\"Bajar volumen\",\"icon\":\"voldown\",\"action\":{\"type\":\"media\",\"key\":\"voldown\"}},"
            + "{\"label\":\"Silencio\",\"icon\":\"mute\",\"action\":{\"type\":\"media\",\"key\":\"mute\"}},"
            + "{\"label\":\"Detener\",\"icon\":\"stop\",\"action\":{\"type\":\"media\",\"key\":\"stop\"}},"
            + "{\"label\":\"Subir volumen\",\"icon\":\"volup\",\"action\":{\"type\":\"media\",\"key\":\"volup\"}}]}]},"
            + "{\"id\":\"volumen\",\"name\":\"Volumen\",\"category\":\"Esenciales\",\"icon\":\"volup\",\"description\":\"Control de volumen de la PC\",\"layout\":["
            + "{\"row\":[{\"label\":\"Volumen\",\"slider\":{\"min\":0,\"max\":100,\"action\":{\"type\":\"media\",\"key\":\"volup\"}}}]},"
            + "{\"row\":[{\"label\":\"Bajar\",\"icon\":\"voldown\",\"action\":{\"type\":\"media\",\"key\":\"voldown\"}},"
            + "{\"label\":\"Silencio\",\"icon\":\"mute\",\"action\":{\"type\":\"media\",\"key\":\"mute\"}},"
            + "{\"label\":\"Subir\",\"icon\":\"volup\",\"action\":{\"type\":\"media\",\"key\":\"volup\"}}]}]},"
            + "{\"id\":\"rueda-scroll\",\"name\":\"Rueda de scroll\",\"category\":\"Esenciales\",\"icon\":\"scroll\",\"description\":\"Desplaza la página de la PC\",\"layout\":["
            + "{\"row\":[{\"label\":\"Subir\",\"icon\":\"scroll\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"mouse.scroll\",\"params\":{\"dy\":-6}}}]},"
            + "{\"row\":[{\"label\":\"Izquierda\",\"icon\":\"back\",\"action\":{\"type\":\"server\",\"action\":\"mouse.scroll\",\"params\":{\"dx\":-6}}},"
            + "{\"label\":\"Derecha\",\"icon\":\"chevron\",\"action\":{\"type\":\"server\",\"action\":\"mouse.scroll\",\"params\":{\"dx\":6}}}]},"
            + "{\"row\":[{\"label\":\"Bajar\",\"icon\":\"scroll\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"mouse.scroll\",\"params\":{\"dy\":6}}}]}]},"
            + "{\"id\":\"teclado-numerico\",\"name\":\"Teclado numérico\",\"category\":\"Esenciales\",\"icon\":\"numpad\",\"description\":\"Números y operaciones\",\"layout\":["
            + "{\"row\":[{\"label\":\"7\",\"action\":{\"type\":\"key\",\"key\":\"7\"}},{\"label\":\"8\",\"action\":{\"type\":\"key\",\"key\":\"8\"}},{\"label\":\"9\",\"action\":{\"type\":\"key\",\"key\":\"9\"}},{\"label\":\"/\",\"action\":{\"type\":\"key\",\"key\":\"/\"}}]},"
            + "{\"row\":[{\"label\":\"4\",\"action\":{\"type\":\"key\",\"key\":\"4\"}},{\"label\":\"5\",\"action\":{\"type\":\"key\",\"key\":\"5\"}},{\"label\":\"6\",\"action\":{\"type\":\"key\",\"key\":\"6\"}},{\"label\":\"*\",\"action\":{\"type\":\"key\",\"key\":\"*\"}}]},"
            + "{\"row\":[{\"label\":\"1\",\"action\":{\"type\":\"key\",\"key\":\"1\"}},{\"label\":\"2\",\"action\":{\"type\":\"key\",\"key\":\"2\"}},{\"label\":\"3\",\"action\":{\"type\":\"key\",\"key\":\"3\"}},{\"label\":\"-\",\"action\":{\"type\":\"key\",\"key\":\"-\"}}]},"
            + "{\"row\":[{\"label\":\"0\",\"span\":2,\"action\":{\"type\":\"key\",\"key\":\"0\"}},{\"label\":\".\",\"action\":{\"type\":\"key\",\"key\":\".\"}},{\"label\":\"+\",\"action\":{\"type\":\"key\",\"key\":\"+\"}}]},"
            + "{\"row\":[{\"label\":\"Borrar\",\"icon\":\"back\",\"action\":{\"type\":\"key\",\"key\":\"backspace\"}},{\"label\":\"Intro\",\"span\":3,\"action\":{\"type\":\"key\",\"key\":\"enter\"}}]}]},"
            + "{\"id\":\"energia\",\"name\":\"Energía\",\"category\":\"Esenciales\",\"icon\":\"power\",\"description\":\"Bloquear, dormir, apagar y despertar la PC\",\"layout\":["
            + "{\"row\":[{\"label\":\"Bloquear\",\"icon\":\"lock\",\"action\":{\"type\":\"server\",\"action\":\"power.lock\"}},"
            + "{\"label\":\"Dormir\",\"icon\":\"sleep\",\"action\":{\"type\":\"server\",\"action\":\"power.sleep\"}}]},"
            + "{\"row\":[{\"label\":\"Apagar monitor\",\"icon\":\"monitor\",\"action\":{\"type\":\"server\",\"action\":\"power.monitorOff\"}},"
            + "{\"label\":\"Hibernar\",\"icon\":\"sleep\",\"action\":{\"type\":\"server\",\"action\":\"power.hibernate\"}}]},"
            + "{\"row\":[{\"label\":\"Cerrar sesión\",\"icon\":\"x\",\"action\":{\"type\":\"server\",\"action\":\"power.logoff\",\"params\":{\"confirm\":true}}},"
            + "{\"label\":\"Reiniciar\",\"icon\":\"restart\",\"action\":{\"type\":\"server\",\"action\":\"power.restart\",\"params\":{\"confirm\":true}}}]},"
            + "{\"row\":[{\"label\":\"Apagar la PC\",\"icon\":\"shutdown\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"power.shutdown\",\"params\":{\"confirm\":true}}}]}]},"
            + "{\"id\":\"pantalla\",\"name\":\"Pantalla\",\"category\":\"Esenciales\",\"icon\":\"screen\",\"description\":\"Ve y toca la pantalla de la PC en vivo\"},"
            + "{\"id\":\"archivos\",\"name\":\"Archivos\",\"category\":\"Esenciales\",\"icon\":\"folder\",\"description\":\"Explora, descarga y sube archivos\"},"
            + "{\"id\":\"administrador-tareas\",\"name\":\"Administrador de tareas\",\"category\":\"Esenciales\",\"icon\":\"task\",\"description\":\"Procesos de la PC\"},"
            + "{\"id\":\"ventanas\",\"name\":\"Ventanas\",\"category\":\"Esenciales\",\"icon\":\"window\",\"description\":\"Enfoca, minimiza o cierra ventanas\"},"
            + "{\"id\":\"rendimiento\",\"name\":\"Rendimiento\",\"category\":\"Esenciales\",\"icon\":\"gauge\",\"description\":\"CPU, memoria, discos y red\"},"
            + "{\"id\":\"portapapeles\",\"name\":\"Portapapeles\",\"category\":\"Esenciales\",\"icon\":\"clipboard\",\"description\":\"Lee y escribe el portapapeles de la PC\"},"
            + "{\"id\":\"comando\",\"name\":\"Comando\",\"category\":\"Esenciales\",\"icon\":\"command\",\"description\":\"Ejecuta un comando si la PC lo permite\"},"
            + "{\"id\":\"lanzador\",\"name\":\"Lanzador\",\"category\":\"Esenciales\",\"icon\":\"launch\",\"description\":\"Abre un programa o una dirección en la PC\"},"
            + "{\"id\":\"monitor\",\"name\":\"Monitor\",\"category\":\"Esenciales\",\"icon\":\"monitor\",\"description\":\"Apaga o despierta el monitor\",\"layout\":["
            + "{\"row\":[{\"label\":\"Apagar monitor\",\"icon\":\"monitor\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"power.monitorOff\"}}]},"
            + "{\"row\":[{\"label\":\"Mover el ratón para despertar\",\"icon\":\"mouse\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"mouse.move\",\"params\":{\"dx\":1,\"dy\":0}}}]}]},"
            + "{\"id\":\"lupa\",\"name\":\"Lupa\",\"category\":\"Esenciales\",\"icon\":\"magnifier\",\"description\":\"Lupa de Windows\",\"layout\":["
            + "{\"row\":[{\"label\":\"Lupa sí/no\",\"icon\":\"magnifier\",\"span\":2,\"action\":{\"type\":\"server\",\"action\":\"magnifier.toggle\"}}]},"
            + "{\"row\":[{\"label\":\"Acercar\",\"icon\":\"plus\",\"action\":{\"type\":\"combo\",\"keys\":[\"win\",\"+\"]}},"
            + "{\"label\":\"Alejar\",\"icon\":\"x\",\"action\":{\"type\":\"combo\",\"keys\":[\"win\",\"-\"]}}]}]},"
            + "{\"id\":\"bandeja-cd\",\"name\":\"Bandeja CD/DVD\",\"category\":\"Esenciales\",\"icon\":\"cd\",\"description\":\"Abre y cierra la bandeja\",\"layout\":["
            + "{\"row\":[{\"label\":\"Abrir bandeja\",\"icon\":\"cd\",\"action\":{\"type\":\"server\",\"action\":\"tray.cd\",\"params\":{\"open\":true}}},"
            + "{\"label\":\"Cerrar bandeja\",\"icon\":\"cd\",\"action\":{\"type\":\"server\",\"action\":\"tray.cd\",\"params\":{\"open\":false}}}]}]}"
            + "]}";

    public static List<Map<String, Object>> integrados() {
        return extraer(Json.objeto(INTEGRADOS));
    }

    /** Acepta {"remotes":[...]}, {"mandos":[...]}, {"catalogo":[...]} o una lista suelta. */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> extraer(Object raiz) {
        List<Object> lista = null;
        if (raiz instanceof List) lista = (List<Object>) raiz;
        else if (raiz instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) raiz;
            for (String clave : new String[]{"remotes", "mandos", "catalogo", "catalog", "items"}) {
                if (m.get(clave) instanceof List) { lista = (List<Object>) m.get(clave); break; }
            }
        }
        List<Map<String, Object>> salida = new ArrayList<Map<String, Object>>();
        if (lista == null) return salida;
        for (Object o : lista) {
            Map<String, Object> mando = Json.comoMapa(o);
            if (mando != null && Json.texto(mando, "id") != null) salida.add(mando);
        }
        return salida;
    }

    public static List<Map<String, Object>> desdeAssets(Context ctx) {
        try {
            InputStream in = ctx.getAssets().open("catalogo.json");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] bufer = new byte[8192];
            int leidos;
            while ((leidos = in.read(bufer)) > 0) bos.write(bufer, 0, leidos);
            in.close();
            return extraer(Json.parse(new String(bos.toByteArray(), "UTF-8")));
        } catch (Exception e) {
            return new ArrayList<Map<String, Object>>();
        }
    }

    /** Mezcla por id conservando el orden de primera aparición. */
    public static List<Map<String, Object>> mezclar(List<Map<String, Object>>... fuentes) {
        Map<String, Map<String, Object>> porId = new LinkedHashMap<String, Map<String, Object>>();
        for (List<Map<String, Object>> fuente : fuentes) {
            if (fuente == null) continue;
            for (Map<String, Object> mando : fuente) {
                String id = Json.texto(mando, "id");
                if (id == null) continue;
                Map<String, Object> previo = porId.get(id);
                if (previo != null && esNativo(id)) {
                    // El nativo conserva su pantalla; solo se refrescan nombre/descripción.
                    Map<String, Object> copia = new LinkedHashMap<String, Object>(previo);
                    if (Json.texto(mando, "name") != null) copia.put("name", mando.get("name"));
                    if (Json.texto(mando, "description") != null)
                        copia.put("description", mando.get("description"));
                    porId.put(id, copia);
                } else {
                    porId.put(id, mando);
                }
            }
        }
        return new ArrayList<Map<String, Object>>(porId.values());
    }
}
