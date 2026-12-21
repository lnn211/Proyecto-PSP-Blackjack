package es.psp.blackjack.servidor.http;

import com.sun.net.httpserver.HttpServer;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.GestorPartidas;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Servicio HTTP de la plataforma con {@link HttpServer} (módulo jdk.httpserver).
 * <p>
 * Cada ruta base tiene su controlador. Las peticiones se atienden en un grupo de
 * hilos propio, así varias consultas se resuelven a la vez sin frenar al servidor
 * de partidas. Usa los mismos GestorJugadores y GestorPartidas que el servidor TCP.
 */
public class ServidorHTTP {

    private static final Logger LOG = Logger.getLogger(ServidorHTTP.class.getName());

    private final HttpServer servidor;
    private final ExecutorService hilos;
    private final int puerto;

    public ServidorHTTP(int puerto, int numeroHilos, GestorJugadores gestorJugadores, GestorPartidas gestorPartidas)
            throws IOException {
        this.puerto = puerto;
        this.servidor = HttpServer.create(new InetSocketAddress(puerto), 0);
        this.hilos = Executors.newFixedThreadPool(numeroHilos);
        servidor.createContext("/", new ControladorRaiz());
        servidor.createContext("/jugadores", new ControladorJugadores(gestorJugadores, gestorPartidas));
        servidor.createContext("/partidas", new ControladorPartidas(gestorPartidas));
        servidor.createContext("/estadisticas", new ControladorEstadisticas(gestorPartidas));
        servidor.createContext("/historial", new ControladorHistorial(gestorPartidas));
        servidor.setExecutor(hilos);
    }

    public void iniciar() {
        servidor.start();
        LOG.info(() -> "Servidor HTTP escuchando en http://localhost:" + puerto + "/");
    }

    public void detener() {
        servidor.stop(1);
        hilos.shutdownNow();
        LOG.info("Servidor HTTP detenido");
    }
}
