package com.ericksproductions.nexaremote;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Búsqueda de la PC por TCP iniciado desde el teléfono.
 *
 * Defecto real (2026-12-22): el descubrimiento UDP llega al servidor pero
 * la respuesta no vuelve al teléfono porque Proton VPN bloquea lo que
 * inicia la PC. Una conexión TCP que inicia el teléfono sí pasa, así que
 * si el UDP no responde se escanea la subred local al puerto de control
 * y se verifica cada candidato con el saludo TLS + un ping sin emparejar
 * (el servidor responde «unauthorized», y eso ya lo identifica).
 * Java puro para probarlo en JVM contra el servidor falso.
 */
public final class EscaneoRed {

    private EscaneoRed() {}

    /**
     * Candidatos a probar: primero la última IP conocida (si hay) y luego
     * todos los hosts de la subred local, sin la propia IP ni la difusión.
     * ipPropia y mascara en formato entero de WifiManager (little-endian:
     * el primer octeto es el byte bajo).
     */
    public static List<String> candidatos(int ipPropia, int mascara, String ultimoHost) {
        LinkedHashSet<String> salida = new LinkedHashSet<String>();
        if (ultimoHost != null && !ultimoHost.trim().isEmpty())
            salida.add(ultimoHost.trim());
        if (ipPropia == 0) return new ArrayList<String>(salida);
        if (mascara == 0) mascara = 0x00FFFFFF; // /24 en little-endian
        int red = ipPropia & mascara;
        // Solo subredes razonables para escanear desde un teléfono.
        int bitsHost = Integer.bitCount(~mascara);
        if (bitsHost < 2 || bitsHost > 10) {
            // Máscara rara o subred enorme: probar solo el /24 de la propia IP.
            mascara = 0x00FFFFFF;
            red = ipPropia & mascara;
            bitsHost = 8;
        }
        // Recorrido en little-endian: el host varía en los bits
        // altos cuando la máscara es /24; en general se enumeran los
        // desplazamientos de host y se recomponen.
        int total = 1 << bitsHost;
        for (int i = 1; i < total - 1; i++) {
            int ip = red;
            int resto = i;
            for (int bit = 31; bit >= 0 && resto > 0; bit--) {
                if ((mascara & (1 << bit)) == 0) {
                    if ((resto & 1) != 0) ip |= (1 << bit);
                    resto >>= 1;
                }
            }
            if (ip == ipPropia) continue;
            salida.add(textoIp(ip));
        }
        return new ArrayList<String>(salida);
    }

    static String textoIp(int ip) {
        return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "."
                + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
    }

    /**
     * ¿Hay un servidor Piloto-PC en host:puerto? TCP abierto no basta:
     * se exige handshake TLS y respuesta JSON a un ping sin emparejar.
     */
    public static boolean verificar(String host, int puerto, int timeoutMs,
                                    NucleoProtocolo.FabricaSockets fabrica) {
        if (fabrica == null) {
            Socket plano = new Socket();
            try {
                plano.connect(new InetSocketAddress(host, puerto), timeoutMs);
            } catch (Exception cerrado) {
                return false;
            } finally {
                try { plano.close(); } catch (Exception ignorado) {}
            }
        }
        final NucleoProtocolo n = new NucleoProtocolo(host, puerto, null, fabrica);
        try {
            n.conectar(Math.max(timeoutMs, 800));
        } catch (Exception noEsNexa) {
            return false;
        }
        final AtomicBoolean respondio = new AtomicBoolean(false);
        final CountDownLatch latch = new CountDownLatch(1);
        n.accion("ping", null, new NucleoProtocolo.Resultado() {
            public void ok(Map<String, Object> mensaje) {
                respondio.set(true);
                latch.countDown();
            }
            public void error(String mensaje) {
                // «unauthorized» sin emparejar también identifica al servidor.
                respondio.set(mensaje != null && !mensaje.isEmpty()
                        && !"Sin conexión con la PC".equals(mensaje));
                latch.countDown();
            }
        });
        try {
            latch.await(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        n.cerrar();
        return respondio.get();
    }
}
