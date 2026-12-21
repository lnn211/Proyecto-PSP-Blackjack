package es.psp.blackjack.servidor.tcp;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.protocolo.Mensaje;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.GestorPartidas;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Servidor de partidas TCP: acepta conexiones y crea un {@link ManejadorJugador} por cliente.
 * <p>
 * El {@link ServerSocket} solo escucha en el puerto y devuelve, con {@code accept()},
 * un {@link Socket} nuevo por cada cliente; la comunicación con ese cliente va por
 * su propio socket en su propio hilo, así el servidor sigue aceptando a otros.
 * Hay un máximo de conexiones simultáneas (servidor.max.conexiones).
 */
public class ServidorTCP {

    private static final Logger LOG = Logger.getLogger(ServidorTCP.class.getName());

    private final int puerto;
    private final int maxConexiones;
    private final GestorJugadores gestorJugadores;
    private final GestorPartidas gestorPartidas;
    private final GestorSesiones sesiones;
    private final Set<ManejadorJugador> conexiones = ConcurrentHashMap.newKeySet();
    private final ExecutorService hilosClientes = Executors.newCachedThreadPool();

    private ServerSocket serverSocket;
    private volatile boolean deteniendose;

    public ServidorTCP(int puerto, int maxConexiones, GestorJugadores gestorJugadores,
                       GestorPartidas gestorPartidas, GestorSesiones sesiones) {
        this.puerto = puerto;
        this.maxConexiones = maxConexiones;
        this.gestorJugadores = gestorJugadores;
        this.gestorPartidas = gestorPartidas;
        this.sesiones = sesiones;
    }

    /** Abre el puerto y arranca el hilo que acepta conexiones. */
    public void iniciar() throws IOException {
        serverSocket = new ServerSocket(puerto);
        Thread aceptador = new Thread(this::aceptarConexiones, "aceptador-tcp");
        aceptador.start();
        LOG.info(() -> "Servidor de partidas TCP escuchando en el puerto " + puerto
                + " (máximo " + maxConexiones + " conexiones)");
    }

    private void aceptarConexiones() {
        while (!deteniendose) {
            try {
                Socket socket = serverSocket.accept();
                atender(socket);
            } catch (IOException e) {
                if (!deteniendose) {
                    LOG.warning(() -> "Error al aceptar una conexión: " + e.getMessage());
                }
            }
        }
    }

    private void atender(Socket socket) {
        ManejadorJugador manejador;
        try {
            manejador = new ManejadorJugador(socket, this, gestorJugadores, gestorPartidas, sesiones);
        } catch (IOException e) {
            LOG.warning(() -> "No se pudo atender la conexión de " + socket.getInetAddress() + ": " + e.getMessage());
            cerrarEnSilencio(socket);
            return;
        }
        if (conexiones.size() >= maxConexiones) {
            LOG.warning(() -> "Conexión rechazada desde " + manejador.getDireccion() + ": servidor lleno");
            manejador.rechazar(Mensaje.error(ExcepcionJuego.NO_DISPONIBLE,
                    "Servidor completo: hay " + maxConexiones + " jugadores conectados. Inténtalo más tarde"));
            return;
        }
        conexiones.add(manejador);
        LOG.info(() -> "Nueva conexión desde " + manejador.getDireccion() + " (" + conexiones.size() + "/"
                + maxConexiones + ")");
        hilosClientes.execute(manejador);
    }

    void conexionTerminada(ManejadorJugador manejador) {
        conexiones.remove(manejador);
    }

    boolean estaDeteniendose() {
        return deteniendose;
    }

    public int numeroConexiones() {
        return conexiones.size();
    }

    public List<String> jugadoresConectados() {
        return sesiones.jugadoresConectados();
    }

    /** Deja de aceptar conexiones y cierra las abiertas avisando a los clientes. */
    public void detener() {
        deteniendose = true;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignorada) {
            // Ya estaba cerrado
        }
        conexiones.forEach(ManejadorJugador::cerrarPorApagado);
        hilosClientes.shutdown();
        try {
            hilosClientes.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        hilosClientes.shutdownNow();
        LOG.info("Servidor TCP detenido");
    }

    private static void cerrarEnSilencio(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignorada) {
            // Nada más que hacer
        }
    }
}
