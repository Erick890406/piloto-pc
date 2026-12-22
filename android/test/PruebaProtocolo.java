package com.ericksproductions.nexaremote;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Prueba de humo en JVM (sin Android): JSON propio + NucleoProtocolo
 * contra el servidor falso TLS (test/servidor_falso.py).
 * Uso: PruebaProtocolo <puerto> <huellaEsperada>
 */
public class PruebaProtocolo {
    static int fallos = 0;

    static void comprobar(String nombre, boolean condicion) {
        System.out.println((condicion ? "OK   " : "FALLO") + " " + nombre);
        if (!condicion) fallos++;
    }

    static NucleoProtocolo.FabricaSockets fabrica;

    static NucleoProtocolo nucleo(int puerto, String huella) {
        return new NucleoProtocolo("127.0.0.1", puerto, huella, fabrica);
    }

    public static void main(String[] args) throws Exception {
        int puerto = Integer.parseInt(args[0]);
        String huella = args[1];
        if (args.length > 2 && !args[2].isEmpty()) {
            // Transporte por socket Unix (puente de la prueba): la VM de
            // desarrollo bloquea el TCP directo desde Java.
            final String rutaUnix = args[2];
            fabrica = new NucleoProtocolo.FabricaSockets() {
                public java.net.Socket crear() throws java.io.IOException {
                    final java.nio.channels.SocketChannel canal =
                            java.nio.channels.SocketChannel.open(
                                    java.net.UnixDomainSocketAddress.of(rutaUnix));
                    // SocketChannel.socket() no admite dominios Unix: se
                    // envuelve el canal en un Socket de streams.
                    // Streams propios sin el cerrojo compartido de
                    // Channels.newInput/OutputStream (el lector bloqueado
                    // impediría escribir la segunda acción).
                    final java.io.InputStream entrada = new java.io.InputStream() {
                        private final byte[] uno = new byte[1];
                        @Override public int read() throws java.io.IOException {
                            int n = read(uno, 0, 1);
                            return n < 0 ? -1 : uno[0] & 0xff;
                        }
                        @Override public int read(byte[] b, int off, int len)
                                throws java.io.IOException {
                            return canal.read(java.nio.ByteBuffer.wrap(b, off, len));
                        }
                    };
                    final java.io.OutputStream salida = new java.io.OutputStream() {
                        @Override public void write(int b) throws java.io.IOException {
                            write(new byte[]{(byte) b}, 0, 1);
                        }
                        @Override public void write(byte[] b, int off, int len)
                                throws java.io.IOException {
                            java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(b, off, len);
                            while (buf.hasRemaining()) canal.write(buf);
                        }
                    };
                    return new java.net.Socket() {
                        @Override public java.io.InputStream getInputStream() { return entrada; }
                        @Override public java.io.OutputStream getOutputStream() { return salida; }
                        @Override public void close() throws java.io.IOException { canal.close(); }
                        @Override public boolean isConnected() { return canal.isConnected(); }
                        @Override public boolean isClosed() { return !canal.isOpen(); }
                    };
                }
            };
            System.out.println("Transporte de prueba: socket Unix " + rutaUnix);
        }

        // ---- JSON propio ----
        Map<String, Object> m = Json.objeto(
                "{\"a\":1,\"b\":[true,null,\"áé\\u00f1 \\\"x\\\"\"],\"c\":{\"d\":-2.5e3},\"e\":\"línea\\n2\"}");
        comprobar("json: entero", Json.numero(m, "a", 0) == 1);
        List<Object> b = Json.lista(m, "b");
        comprobar("json: lista y escapes", b.size() == 3
                && "áéñ \"x\"".equals(b.get(2)));
        comprobar("json: decimal exponente", Json.numero(Json.sub(m, "c"), "d", 0) == -2500.0);
        comprobar("json: salto de línea", "línea\n2".equals(Json.texto(m, "e")));
        String escrito = Json.escribir(m);
        Map<String, Object> releido = Json.objeto(escrito);
        comprobar("json: ida y vuelta", Json.escribir(releido).equals(escrito));
        boolean lanzo = false;
        try { Json.parse("{roto"); } catch (IllegalArgumentException e) { lanzo = true; }
        comprobar("json: rechaza basura", lanzo);

        // ---- Formato de mensajes del protocolo ----
        Map<String, Object> accion = Json.mapa("id", 2, "type", "action",
                "action", "mouse.move", "params", Json.mapa("dx", 12, "dy", -4));
        comprobar("protocolo: formato action",
                Json.escribir(accion).equals(
                        "{\"id\":2,\"type\":\"action\",\"action\":\"mouse.move\","
                                + "\"params\":{\"dx\":12,\"dy\":-4}}"));

        // ---- TOFU: huella equivocada se rechaza en el handshake ----
        NucleoProtocolo malo = nucleo(puerto,
                "0000000000000000000000000000000000000000000000000000000000000000");
        boolean rechazado = false;
        try {
            malo.conectar(5000);
        } catch (Exception e) {
            // JSSE envuelve el CertificateException del TrustManager; lo que
            // importa es que el handshake se abortó y la huella observada
            // era la real (distinta de la esperada).
            rechazado = true;
            System.out.println("      (rechazo TLS: " + e + ")");
        }
        comprobar("tofu: huella distinta rechazada", rechazado
                && huella.equals(malo.huellaObservada()));
        malo.cerrar();

        // ---- Emparejamiento sin huella previa (primer contacto) ----
        final NucleoProtocolo nucleo = nucleo(puerto, null);
        final AtomicReference<Map<String, Object>> frame = new AtomicReference<Map<String, Object>>();
        final CountDownLatch frameLatch = new CountDownLatch(1);
        nucleo.setEmpuje(new NucleoProtocolo.Empuje() {
            public void mensaje(Map<String, Object> mensaje) {
                frame.set(mensaje);
                frameLatch.countDown();
            }
            public void caida(String motivo) {}
        });
        nucleo.conectar(5000);
        comprobar("tls: huella observada coincide", huella.equals(nucleo.huellaObservada()));

        Map<String, Object> pairOk = enviarYEsperar(nucleo, Json.mapa(
                "type", "pair", "code", "123456", "device", "Prueba JVM"));
        comprobar("pair: pair_ok con token",
                "pair_ok".equals(Json.texto(pairOk, "type"))
                        && "token-de-prueba".equals(Json.texto(pairOk, "token")));

        // Código malo en otra conexión
        NucleoProtocolo otro = nucleo(puerto, huella);
        otro.conectar(5000);
        String errorCodigo = enviarYEsperarError(otro, Json.mapa(
                "type", "pair", "code", "000000", "device", "Prueba JVM"));
        comprobar("pair: código malo da error", errorCodigo != null
                && errorCodigo.contains("incorrecto"));
        otro.cerrar();

        // ---- Acción y catálogo ----
        Map<String, Object> movido = accionYEsperar(nucleo, "mouse.move",
                Json.mapa("dx", 12, "dy", -4));
        Map<String, Object> datos = Json.sub(movido, "data");
        comprobar("action: mouse.move responde con eco",
                datos != null && Json.numero(datos, "dx", 0) == 12
                        && Json.numero(datos, "dy", 0) == -4);

        Map<String, Object> catalogo = accionYEsperar(nucleo, "catalog.list", null);
        List<Object> remotes = Json.lista(Json.sub(catalogo, "data"), "remotes");
        comprobar("action: catalog.list trae mandos", remotes.size() == 1);

        // ---- Frame de pantalla (empuje id:0) ----
        accionYEsperar(nucleo, "screen.start",
                Json.mapa("monitor", 0, "quality", 60, "scale", 0.6, "fps", 10));
        boolean llegoFrame = frameLatch.await(5, TimeUnit.SECONDS);
        comprobar("screen: frame JPEG recibido por empuje", llegoFrame
                && frame.get() != null
                && "frame".equals(Json.texto(frame.get(), "type"))
                && !Json.texto(frame.get(), "jpeg", "").isEmpty());
        nucleo.cerrar();

        // ---- Hello con token y huella fijada ----
        NucleoProtocolo reconexion = nucleo(puerto, huella);
        reconexion.conectar(5000);
        Map<String, Object> helloOk = enviarYEsperar(reconexion, Json.mapa(
                "type", "hello", "token", "token-de-prueba", "device", "Prueba JVM"));
        comprobar("hello: hello_ok con huella fijada",
                "hello_ok".equals(Json.texto(helloOk, "type")));
        reconexion.cerrar();

        // ---- Persistencia tras pair_ok: muerte del proceso (ColorOS) ----
        // Editor falso fiel a SharedPreferences: apply() solo deja los datos
        // en memoria (se pierden si el proceso muere); commit() escribe el
        // archivo en el acto. Tras «matar» el proceso se relee del disco.
        final java.io.File disco = java.io.File.createTempFile("nexa-prefs", ".properties");
        disco.delete();
        final java.util.Properties enMemoria = new java.util.Properties();
        final boolean[] usoApply = {false};
        final boolean[] usoCommit = {false};
        GuardadoEmparejamiento.Editor editorFalso = new GuardadoEmparejamiento.Editor() {
            public GuardadoEmparejamiento.Editor putString(String k, String v) {
                enMemoria.setProperty(k, v); return this;
            }
            public GuardadoEmparejamiento.Editor putInt(String k, int v) {
                enMemoria.setProperty(k, String.valueOf(v)); return this;
            }
            public boolean commit() {
                usoCommit[0] = true;
                try {
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(disco);
                    enMemoria.store(fos, "emparejamiento");
                    fos.getFD().sync();
                    fos.close();
                    return true;
                } catch (Exception e) { return false; }
            }
            public void apply() { usoApply[0] = true; /* nunca llega a disco */ }
        };
        boolean guardado = GuardadoEmparejamiento.guardar(editorFalso,
                "192.168.1.50", 19512, "MI-PC", "AA:BB:CC:DD:EE:FF",
                Json.texto(pairOk, "token"), huella);
        comprobar("persistencia: guardar usa commit y nunca apply",
                guardado && usoCommit[0] && !usoApply[0]);
        // Muerte del proceso justo tras pair_ok: se tira la memoria.
        enMemoria.clear();
        java.util.Properties prefsReleidas = new java.util.Properties();
        java.io.FileInputStream fis = new java.io.FileInputStream(disco);
        prefsReleidas.load(fis);
        fis.close();
        comprobar("persistencia: tras morir el proceso sigue emparejado",
                "token-de-prueba".equals(prefsReleidas.getProperty("token"))
                        && "192.168.1.50".equals(prefsReleidas.getProperty("host"))
                        && huella.equals(prefsReleidas.getProperty("huella")));
        comprobar("persistencia: token vacío no se guarda",
                !GuardadoEmparejamiento.guardar(editorFalso,
                        "192.168.1.50", 19512, "MI-PC", "", "", huella));
        disco.delete();

        // ---- Escaneo TCP de la subred (respaldo si UDP no vuelve) ----
        int ipTelefono = 60 << 24 | 1 << 16 | 168 << 8 | 192; // 192.168.1.60 LE
        int mascara24 = 0x00FFFFFF;
        List<String> candidatos = EscaneoRed.candidatos(
                ipTelefono, mascara24, "192.168.1.50");
        comprobar("escaneo: última IP conocida va primera",
                !candidatos.isEmpty() && "192.168.1.50".equals(candidatos.get(0)));
        comprobar("escaneo: incluye la PC y excluye al propio teléfono",
                candidatos.contains("192.168.1.50")
                        && !candidatos.contains("192.168.1.60")
                        && candidatos.size() == 253);
        comprobar("escaneo: verifica un servidor Nexa real (falso TLS)",
                EscaneoRed.verificar("127.0.0.1", puerto, 800, fabrica));
        NucleoProtocolo.FabricaSockets fabricaMuerta =
                new NucleoProtocolo.FabricaSockets() {
                    public java.net.Socket crear() throws java.io.IOException {
                        throw new java.io.IOException("sin ruta");
                    }
                };
        comprobar("escaneo: candidato muerto no se reporta",
                !EscaneoRed.verificar("192.168.1.99", 19512, 300, fabricaMuerta));

        System.out.println(fallos == 0 ? "PRUEBA SUPERADA" : "PRUEBA CON " + fallos + " FALLOS");
        System.exit(fallos == 0 ? 0 : 1);
    }

    static Map<String, Object> enviarYEsperar(NucleoProtocolo n, Map<String, Object> msg)
            throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Map<String, Object>> ok = new AtomicReference<Map<String, Object>>();
        final AtomicReference<String> error = new AtomicReference<String>();
        n.enviar(msg, new NucleoProtocolo.Resultado() {
            public void ok(Map<String, Object> mensaje) { ok.set(mensaje); latch.countDown(); }
            public void error(String mensaje) { error.set(mensaje); latch.countDown(); }
        });
        if (!latch.await(5, TimeUnit.SECONDS)) throw new Exception("Sin respuesta del servidor falso");
        if (error.get() != null) throw new Exception("Error inesperado: " + error.get());
        return ok.get();
    }

    static String enviarYEsperarError(NucleoProtocolo n, Map<String, Object> msg) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> error = new AtomicReference<String>();
        n.enviar(msg, new NucleoProtocolo.Resultado() {
            public void ok(Map<String, Object> mensaje) { latch.countDown(); }
            public void error(String mensaje) { error.set(mensaje); latch.countDown(); }
        });
        latch.await(5, TimeUnit.SECONDS);
        return error.get();
    }

    static Map<String, Object> accionYEsperar(NucleoProtocolo n, String accion,
                                              Map<String, Object> params) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Map<String, Object>> ok = new AtomicReference<Map<String, Object>>();
        final AtomicReference<String> error = new AtomicReference<String>();
        n.accion(accion, params, new NucleoProtocolo.Resultado() {
            public void ok(Map<String, Object> mensaje) { ok.set(mensaje); latch.countDown(); }
            public void error(String mensaje) { error.set(mensaje); latch.countDown(); }
        });
        if (!latch.await(5, TimeUnit.SECONDS)) throw new Exception("Sin respuesta a " + accion);
        if (error.get() != null) throw new Exception("Error en " + accion + ": " + error.get());
        return ok.get();
    }
}
