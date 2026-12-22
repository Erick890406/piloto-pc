package com.ericksproductions.nexaremote;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Cliente Android del protocolo: envuelve NucleoProtocolo con el
 * emparejamiento guardado (token + huella TOFU), estado visible,
 * reconexión automática y descubrimiento UDP 19511.
 */
public final class Cliente {

    public interface Escucha {
        void estado(String texto, boolean conectado);
        void frame(Map<String, Object> mensaje);
    }

    public interface Resultado {
        void ok(Map<String, Object> datos);
        void error(String mensaje);
    }

    private static Cliente instancia;

    public static synchronized Cliente get(Context ctx) {
        if (instancia == null) instancia = new Cliente(ctx.getApplicationContext());
        return instancia;
    }

    private final Context ctx;
    private final Prefs prefs;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final List<Escucha> escuchas = new ArrayList<Escucha>();
    private NucleoProtocolo nucleo;
    private volatile boolean conectado;
    private volatile boolean conectando;
    private volatile String estadoTexto = "Sin conexión";
    private boolean reconexionActiva;
    private int intentosReconexion;
    private Runnable tareaReconexion;
    private Runnable tareaPing;
    // Enviar por el socket desde el hilo principal mata la app con
    // NetworkOnMainThreadException (defecto real 2026-12-22 al pedir el
    // catálogo tras reconectar). Un solo hilo: conserva el orden de las
    // acciones (trackpad, teclado) sin bloquear la interfaz.
    private final ExecutorService enviador = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "piloto-pc-envios");
            t.setDaemon(true);
            return t;
        }
    });

    private void enviarAccion(final String accion, final Map<String, Object> params,
                              final Resultado resultado) {
        enviador.execute(new Runnable() {
            public void run() {
                NucleoProtocolo n = nucleo;
                if (n != null && n.abierto()) n.accion(accion, params, envolver(resultado));
                else if (resultado != null) {
                    principal.post(new Runnable() {
                        public void run() { resultado.error("Sin conexión con la PC"); }
                    });
                }
            }
        });
    }

    private Cliente(Context ctx) {
        this.ctx = ctx;
        this.prefs = new Prefs(ctx);
    }

    public Prefs prefs() { return prefs; }
    public boolean conectado() { return conectado; }
    public String estadoTexto() { return estadoTexto; }

    public void agregarEscucha(Escucha e) {
        synchronized (escuchas) { if (!escuchas.contains(e)) escuchas.add(e); }
    }

    public void quitarEscucha(Escucha e) {
        synchronized (escuchas) { escuchas.remove(e); }
    }

    private void publicarEstado(final String texto, final boolean conn) {
        estadoTexto = texto;
        conectado = conn;
        principal.post(new Runnable() {
            public void run() {
                List<Escucha> copia;
                synchronized (escuchas) { copia = new ArrayList<Escucha>(escuchas); }
                for (Escucha e : copia) e.estado(texto, conn);
            }
        });
    }

    private NucleoProtocolo.Empuje empuje = new NucleoProtocolo.Empuje() {
        public void mensaje(final Map<String, Object> mensaje) {
            principal.post(new Runnable() {
                public void run() {
                    List<Escucha> copia;
                    synchronized (escuchas) { copia = new ArrayList<Escucha>(escuchas); }
                    for (Escucha e : copia) e.frame(mensaje);
                }
            });
        }

        public void caida(String motivo) {
            conectado = false;
            detenerPing();
            if (reconexionActiva && prefs.emparejado()) {
                publicarEstado("Reconectando…", false);
                programarReconexion();
            } else {
                publicarEstado("Sin conexión", false);
            }
        }
    };

    private String nombreDispositivo() {
        String modelo = Build.MODEL == null ? "Android" : Build.MODEL;
        return modelo + " (Piloto-PC)";
    }

    /** Empareja con código de 6 dígitos (+ contraseña opcional). Fija la huella TOFU. */
    public void emparejar(final String host, final int puerto, final String codigo,
                          final String contrasena, final Resultado resultado) {
        if (conectando) { resultado.error("Ya hay una conexión en curso"); return; }
        conectando = true;
        publicarEstado("Conectando con " + host + "…", false);
        new Thread(new Runnable() {
            public void run() {
                // Primer contacto: sin huella esperada; se fija tras pair_ok.
                final NucleoProtocolo n = new NucleoProtocolo(host, puerto, null);
                n.setEmpuje(empuje);
                try {
                    n.conectar(7000);
                } catch (final Exception e) {
                    conectando = false;
                    publicarEstado("Sin conexión", false);
                    principal.post(new Runnable() {
                        public void run() { resultado.error(mensajeError(e)); }
                    });
                    return;
                }
                Map<String, Object> m = Json.mapa(
                        "type", "pair", "code", codigo, "device", nombreDispositivo());
                if (contrasena != null && !contrasena.isEmpty()) m.put("password", contrasena);
                n.enviar(m, new NucleoProtocolo.Resultado() {
                    public void ok(final Map<String, Object> msg) {
                        conectando = false;
                        String token = Json.texto(msg, "token", "");
                        String huella = Json.texto(msg, "fingerprint", n.huellaObservada());
                        if (huella == null || huella.isEmpty()) huella = n.huellaObservada();
                        // La huella que manda es la del certificado visto en el handshake.
                        if (n.huellaObservada() != null) huella = n.huellaObservada();
                        // PRIMERO a disco, síncrono, antes que cualquier otra cosa:
                        // si ColorOS mata el proceso al pasar a segundo plano, el
                        // emparejamiento ya quedó guardado (defecto 2026-12-22).
                        boolean guardado = prefs.guardarEmparejamiento(host, puerto,
                                Json.texto(msg, "server", host), Json.texto(msg, "mac", ""),
                                token, huella);
                        if (!guardado) {
                            n.cerrar();
                            publicarEstado("Sin conexión", false);
                            principal.post(new Runnable() {
                                public void run() {
                                    resultado.error("La PC aceptó el código pero el teléfono "
                                            + "no pudo guardar el emparejamiento. Prueba otra vez.");
                                }
                            });
                            return;
                        }
                        nucleo = n;
                        arrancarServicioPrimerPlano();
                        reconexionActiva = true;
                        intentosReconexion = 0;
                        publicarEstado("Conectado a " + prefs.nombrePc(), true);
                        arrancarPing();
                        principal.post(new Runnable() {
                            public void run() { resultado.ok(msg); }
                        });
                    }

                    public void error(final String mensaje) {
                        conectando = false;
                        n.cerrar();
                        publicarEstado("Sin conexión", false);
                        principal.post(new Runnable() {
                            public void run() { resultado.error(mensaje); }
                        });
                    }
                });
            }
        }, "nexa-emparejar").start();
    }

    /** Conecta con el token guardado verificando la huella fijada. */
    public void conectarGuardado(final Resultado resultado) {
        if (conectado && nucleo != null && nucleo.abierto()) {
            if (resultado != null) resultado.ok(Json.mapa("server", prefs.nombrePc()));
            return;
        }
        if (!prefs.emparejado()) {
            if (resultado != null) resultado.error("Todavía no hay una PC emparejada");
            return;
        }
        if (conectando) {
            if (resultado != null) resultado.error("Ya hay una conexión en curso");
            return;
        }
        conectando = true;
        publicarEstado("Conectando con " + prefs.nombrePc() + "…", false);
        new Thread(new Runnable() {
            public void run() {
                final NucleoProtocolo n = new NucleoProtocolo(
                        prefs.host(), prefs.puerto(), prefs.huella());
                n.setEmpuje(empuje);
                try {
                    n.conectar(7000);
                } catch (final Exception e) {
                    conectando = false;
                    publicarEstado("Sin conexión", false);
                    if (resultado != null) principal.post(new Runnable() {
                        public void run() { resultado.error(mensajeError(e)); }
                    });
                    return;
                }
                n.enviar(Json.mapa("type", "hello", "token", prefs.token(),
                                "device", nombreDispositivo()),
                        new NucleoProtocolo.Resultado() {
                            public void ok(final Map<String, Object> msg) {
                                conectando = false;
                                prefs.guardarServidor(prefs.host(), prefs.puerto(),
                                        Json.texto(msg, "server", ""), Json.texto(msg, "mac", ""));
                                nucleo = n;
                                arrancarServicioPrimerPlano();
                                reconexionActiva = true;
                                intentosReconexion = 0;
                                publicarEstado("Conectado a " + prefs.nombrePc(), true);
                                arrancarPing();
                                if (resultado != null) principal.post(new Runnable() {
                                    public void run() { resultado.ok(msg); }
                                });
                            }

                            public void error(final String mensaje) {
                                conectando = false;
                                n.cerrar();
                                publicarEstado("Sin conexión", false);
                                if (resultado != null) principal.post(new Runnable() {
                                    public void run() { resultado.error(mensaje); }
                                });
                            }
                        });
            }
        }, "nexa-conectar").start();
    }

    public void desconectar() {
        reconexionActiva = false;
        if (tareaReconexion != null) principal.removeCallbacks(tareaReconexion);
        detenerPing();
        if (nucleo != null) nucleo.cerrar();
        nucleo = null;
        // Sin conexión en uso el servicio sobra, salvo que Erick lo quiera
        // fijo por la notificación de acciones rápidas.
        if (!prefs.notificacionActiva()) {
            try { AccionesService.detener(ctx); } catch (Exception ignorado) {}
        }
        publicarEstado("Sin conexión", false);
    }

    /**
     * Servicio en primer plano mientras hay conexión en uso: sin él,
     * ColorOS mata el proceso al pasar a segundo plano y la conexión
     * muere en menos de un segundo (defecto real del 2026-12-22).
     */
    private void arrancarServicioPrimerPlano() {
        try { AccionesService.arrancar(ctx); } catch (Exception ignorado) {}
    }

    private void programarReconexion() {
        if (intentosReconexion >= 6) {
            publicarEstado("Sin conexión (reconexión agotada)", false);
            return;
        }
        intentosReconexion++;
        long espera = Math.min(30000, 2000L * intentosReconexion);
        tareaReconexion = new Runnable() {
            public void run() {
                if (reconexionActiva && !conectado) conectarGuardado(null);
            }
        };
        principal.postDelayed(tareaReconexion, espera);
    }

    private void arrancarPing() {
        detenerPing();
        tareaPing = new Runnable() {
            public void run() {
                if (conectado) {
                    accion("ping", null, null);
                    principal.postDelayed(this, 25000);
                }
            }
        };
        principal.postDelayed(tareaPing, 25000);
    }

    private void detenerPing() {
        if (tareaPing != null) principal.removeCallbacks(tareaPing);
    }

    /**
     * Envía una acción del protocolo. Si no hay conexión pero sí emparejamiento,
     * intenta conectar primero (útil para widget, tile, NFC, voz…).
     */
    public void accion(final String accion, final Map<String, Object> params,
                       final Resultado resultado) {
        if (conectado && nucleo != null && nucleo.abierto()) {
            enviarAccion(accion, params, resultado);
            return;
        }
        if (!prefs.emparejado()) {
            if (resultado != null) resultado.error("Empareja primero tu PC");
            return;
        }
        conectarGuardado(new Resultado() {
            public void ok(Map<String, Object> datos) {
                enviarAccion(accion, params, resultado);
            }

            public void error(String mensaje) {
                if (resultado != null) resultado.error(mensaje);
            }
        });
    }

    private NucleoProtocolo.Resultado envolver(final Resultado resultado) {
        if (resultado == null) return null;
        return new NucleoProtocolo.Resultado() {
            public void ok(final Map<String, Object> msg) {
                Map<String, Object> datos = Json.sub(msg, "data");
                final Map<String, Object> entrega = datos == null ? msg : datos;
                principal.post(new Runnable() {
                    public void run() { resultado.ok(entrega); }
                });
            }

            public void error(final String mensaje) {
                principal.post(new Runnable() {
                    public void run() { resultado.error(mensaje); }
                });
            }
        };
    }

    static String mensajeError(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) m = e.getClass().getSimpleName();
        if (m.contains("huella")) return m;
        if (e instanceof java.net.ConnectException)
            return "La PC no responde en ese puerto. Revisa que Piloto-PC esté abierto en la PC y que estés en la misma red.";
        if (e instanceof java.net.SocketTimeoutException)
            return "Tiempo agotado al conectar. Revisa la red y que el servidor esté encendido.";
        if (e instanceof java.net.UnknownHostException)
            return "No se encontró esa dirección. Revisa la IP.";
        return m;
    }

    // ---- Descubrimiento UDP 19511 ----

    public interface Descubrimiento {
        void encontrado(Map<String, Object> servidor, String ip);
        void terminado(int total);
    }

    /**
     * Busca la PC: primero broadcast UDP 19511 (~3 s) y, si nadie responde
     * —en la red de Erick Proton bloquea la respuesta UDP que inicia la
     * PC—, escaneo TCP de la subred local al puerto 19512 iniciado por el
     * teléfono, que sí pasa. La última IP conocida se prueba la primera.
     */
    public void descubrir(final Descubrimiento cb) {
        new Thread(new Runnable() {
            public void run() {
                WifiManager.MulticastLock lock = null;
                DatagramSocket socket = null;
                final Map<String, Boolean> vistos = new LinkedHashMap<String, Boolean>();
                int ipPropia = 0;
                int mascaraRed = 0;
                try {
                    WifiManager wifi = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
                    if (wifi != null) {
                        lock = wifi.createMulticastLock("piloto-pc");
                        lock.setReferenceCounted(false);
                        lock.acquire();
                    }
                    socket = new DatagramSocket();
                    socket.setBroadcast(true);
                    socket.setSoTimeout(600);
                    byte[] datos = "NEXA_REMOTE_DISCOVER v1".getBytes("UTF-8");
                    List<InetAddress> destinos = new ArrayList<InetAddress>();
                    destinos.add(InetAddress.getByName("255.255.255.255"));
                    try {
                        if (wifi != null && wifi.getDhcpInfo() != null) {
                            int ip = wifi.getDhcpInfo().ipAddress;
                            int mascara = wifi.getDhcpInfo().netmask;
                            ipPropia = ip;
                            mascaraRed = mascara;
                            if (ip != 0 && mascara != 0) {
                                int difusion = (ip & mascara) | ~mascara;
                                byte[] b = {(byte) (difusion & 0xff), (byte) ((difusion >> 8) & 0xff),
                                        (byte) ((difusion >> 16) & 0xff), (byte) ((difusion >> 24) & 0xff)};
                                destinos.add(InetAddress.getByAddress(b));
                            }
                        }
                    } catch (Exception ignorado) {}
                    long fin = System.currentTimeMillis() + 3000;
                    byte[] bufer = new byte[4096];
                    while (System.currentTimeMillis() < fin) {
                        for (InetAddress destino : destinos) {
                            try {
                                socket.send(new DatagramPacket(datos, datos.length, destino, 19511));
                            } catch (Exception ignorado) {}
                        }
                        try {
                            DatagramPacket respuesta = new DatagramPacket(bufer, bufer.length);
                            socket.receive(respuesta);
                            String texto = new String(respuesta.getData(), 0,
                                    respuesta.getLength(), "UTF-8");
                            final Map<String, Object> servidor = Json.objeto(texto);
                            if (!"piloto-pc".equals(Json.texto(servidor, "service"))) continue;
                            final String ip = respuesta.getAddress().getHostAddress();
                            if (vistos.containsKey(ip)) continue;
                            vistos.put(ip, Boolean.TRUE);
                            principal.post(new Runnable() {
                                public void run() { cb.encontrado(servidor, ip); }
                            });
                        } catch (java.net.SocketTimeoutException seguir) {
                            // otra ronda de broadcast
                        }
                    }
                } catch (final Exception e) {
                    // Sin respuesta UDP: se sigue con el escaneo TCP.
                } finally {
                    if (socket != null) socket.close();
                    if (lock != null && lock.isHeld()) lock.release();
                }
                if (vistos.isEmpty()) escanearTcp(cb, vistos, ipPropia, mascaraRed);
                final int total = vistos.size();
                principal.post(new Runnable() {
                    public void run() { cb.terminado(total); }
                });
            }
        }, "nexa-descubrir").start();
    }

    /** Escaneo TCP en paralelo (24 hilos) verificando cada candidato. */
    private void escanearTcp(final Descubrimiento cb,
                             final Map<String, Boolean> vistos,
                             int ipPropia, int mascaraRed) {
        List<String> candidatos = EscaneoRed.candidatos(
                ipPropia, mascaraRed, prefs.host());
        if (candidatos.isEmpty()) return;
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(24);
        final java.util.concurrent.CountDownLatch fin =
                new java.util.concurrent.CountDownLatch(candidatos.size());
        for (final String ip : candidatos) {
            pool.execute(new Runnable() {
                public void run() {
                    try {
                        if (EscaneoRed.verificar(ip, 19512, 350, null)) {
                            synchronized (vistos) {
                                if (vistos.containsKey(ip)) return;
                                vistos.put(ip, Boolean.TRUE);
                            }
                            final Map<String, Object> servidor = Json.mapa(
                                    "service", "piloto-pc",
                                    "name", "Tu PC",
                                    "port", 19512,
                                    "version", "",
                                    "via", "tcp");
                            principal.post(new Runnable() {
                                public void run() { cb.encontrado(servidor, ip); }
                            });
                        }
                    } finally {
                        fin.countDown();
                    }
                }
            });
        }
        try {
            fin.await(20, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
    }
}
