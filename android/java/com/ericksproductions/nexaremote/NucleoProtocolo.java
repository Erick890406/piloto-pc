package com.ericksproductions.nexaremote;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Núcleo del protocolo Piloto-PC v1 (docs/protocolo.md): TCP + TLS,
 * un JSON por línea UTF-8. Java puro, sin Android, para poder probarlo
 * en la JVM contra un servidor falso.
 *
 * TOFU: si se pasa una huella SHA-256 esperada, el certificado del servidor
 * tiene que coincidir o la conexión se rechaza en el handshake. Si no hay
 * huella esperada (primer emparejamiento), se acepta y queda registrada en
 * {@link #huellaObservada()} para fijarla tras un pair_ok.
 */
public final class NucleoProtocolo {

    public interface Resultado {
        void ok(Map<String, Object> mensaje);
        void error(String mensaje);
    }

    public interface Empuje {
        /** Mensajes id:0 del servidor: frame, event. */
        void mensaje(Map<String, Object> mensaje);
        /** La conexión se cayó (no por cierre pedido). */
        void caida(String motivo);
    }

    /** Transporte inyectable (pruebas); por defecto, TCP directo. */
    public interface FabricaSockets {
        java.net.Socket crear() throws java.io.IOException;
    }

    private final String host;
    private final int puerto;
    private final String huellaEsperada; // hex minúsculas o null
    private final FabricaSockets fabrica;
    private volatile String huellaObservada;
    private SSLSocket socket;
    private BufferedWriter salida;
    private final Object cerrojoSalida = new Object();
    private final AtomicInteger siguienteId = new AtomicInteger(1);
    private final ConcurrentHashMap<Integer, Resultado> pendientes =
            new ConcurrentHashMap<Integer, Resultado>();
    private volatile boolean abierto;
    private volatile boolean cierrePedido;
    private Empuje empuje;

    public NucleoProtocolo(String host, int puerto, String huellaEsperada) {
        this(host, puerto, huellaEsperada, null);
    }

    public NucleoProtocolo(String host, int puerto, String huellaEsperada,
                           FabricaSockets fabrica) {
        this.host = host;
        this.puerto = puerto;
        this.huellaEsperada = huellaEsperada == null || huellaEsperada.isEmpty()
                ? null : huellaEsperada.trim().toLowerCase();
        this.fabrica = fabrica;
    }

    public void setEmpuje(Empuje empuje) { this.empuje = empuje; }
    public String huellaObservada() { return huellaObservada; }
    public boolean abierto() { return abierto; }

    public static String huellaDe(X509Certificate cert) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] resumen = md.digest(cert.getEncoded());
        StringBuilder sb = new StringBuilder(resumen.length * 2);
        for (byte b : resumen) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    /** Conecta y arranca el hilo lector. Bloquea hasta el handshake TLS. */
    public void conectar(int timeoutMs) throws Exception {
        TrustManager[] gestores = new TrustManager[]{new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] chain, String authType) {}
            public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                if (chain == null || chain.length == 0)
                    throw new CertificateException("El servidor no presentó certificado");
                try {
                    huellaObservada = huellaDe(chain[0]);
                } catch (Exception e) {
                    throw new CertificateException("No se pudo leer el certificado: " + e.getMessage());
                }
                if (huellaEsperada != null && !huellaEsperada.equals(huellaObservada)) {
                    throw new CertificateException(
                            "La huella del servidor cambió. Esperada " + huellaEsperada
                                    + ", recibida " + huellaObservada
                                    + ". Si reinstalaste el servidor, olvida el emparejamiento y vuelve a emparejar.");
                }
            }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }};
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, gestores, null);
        java.net.Socket plano;
        if (fabrica != null) {
            plano = fabrica.crear();
        } else {
            plano = new java.net.Socket();
            plano.connect(new InetSocketAddress(host, puerto), timeoutMs);
            plano.setTcpNoDelay(true);
        }
        socket = (SSLSocket) ctx.getSocketFactory()
                .createSocket(plano, host, puerto, true);
        socket.setSoTimeout(0);
        try {
            socket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
        } catch (IllegalArgumentException noSoporta13) {
            socket.setEnabledProtocols(new String[]{"TLSv1.2"});
        }
        socket.startHandshake();
        salida = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
        abierto = true;
        cierrePedido = false;
        Thread lector = new Thread(new Runnable() {
            public void run() { leer(); }
        }, "piloto-pc-lector");
        lector.setDaemon(true);
        lector.start();
    }

    private void leer() {
        String motivo = "Conexión cerrada";
        try {
            BufferedReader entrada = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), "UTF-8"));
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (linea.trim().isEmpty()) continue;
                Map<String, Object> msg;
                try {
                    msg = Json.objeto(linea);
                } catch (Exception e) {
                    continue; // línea corrupta: se ignora, no tumba la sesión
                }
                int id = (int) Json.numero(msg, "id", 0);
                if (id == 0) {
                    Empuje e = empuje;
                    if (e != null) e.mensaje(msg);
                } else {
                    Resultado r = pendientes.remove(id);
                    if (r != null) {
                        if ("error".equals(Json.texto(msg, "type"))) {
                            r.error(Json.texto(msg, "message", "Error del servidor"));
                        } else if ("result".equals(Json.texto(msg, "type"))
                                && !Json.bool(msg, "ok", true)) {
                            r.error(Json.texto(msg, "error", "La acción falló"));
                        } else {
                            r.ok(msg);
                        }
                    }
                }
            }
        } catch (IOException e) {
            motivo = e.getMessage() == null ? "Conexión perdida" : e.getMessage();
        } finally {
            abierto = false;
            for (Map.Entry<Integer, Resultado> e : pendientes.entrySet()) {
                e.getValue().error("Sin conexión con la PC");
            }
            pendientes.clear();
            if (!cierrePedido && empuje != null) empuje.caida(motivo);
        }
    }

    /**
     * Envía un mensaje con id nuevo y registra la respuesta esperada.
     * El mapa recibido se copia y se le pone el id.
     */
    public void enviar(Map<String, Object> mensaje, Resultado resultado) {
        if (!abierto || salida == null) {
            if (resultado != null) resultado.error("Sin conexión con la PC");
            return;
        }
        int id = siguienteId.getAndIncrement();
        Map<String, Object> copia = new java.util.LinkedHashMap<String, Object>();
        copia.put("id", id);
        copia.putAll(mensaje);
        if (resultado != null) pendientes.put(id, resultado);
        String linea = Json.escribir(copia) + "\n";
        synchronized (cerrojoSalida) {
            try {
                salida.write(linea);
                salida.flush();
            } catch (IOException e) {
                pendientes.remove(id);
                if (resultado != null) resultado.error("No se pudo enviar: " + e.getMessage());
                cerrarInterno();
            }
        }
    }

    /** Acción del protocolo: {"type":"action","action":...,"params":{...}} */
    public void accion(String accion, Map<String, Object> params, Resultado resultado) {
        Map<String, Object> m = Json.mapa("type", "action", "action", accion);
        if (params != null && !params.isEmpty()) m.put("params", params);
        enviar(m, resultado);
    }

    /** Cierre asíncrono: el close_notify TLS no debe bloquear el hilo que llama. */
    public void cerrar() {
        cierrePedido = true;
        abierto = false;
        Thread t = new Thread(new Runnable() {
            public void run() { cerrarInterno(); }
        }, "piloto-pc-cerrar");
        t.setDaemon(true);
        t.start();
    }

    private void cerrarInterno() {
        abierto = false;
        try { if (socket != null) socket.close(); } catch (IOException ignorado) {}
    }
}
