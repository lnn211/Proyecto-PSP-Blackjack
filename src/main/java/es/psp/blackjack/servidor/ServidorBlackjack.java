package es.psp.blackjack.servidor;

import es.psp.blackjack.servidor.correo.NotificadorCorreo;
import es.psp.blackjack.servidor.correo.ServicioCorreo;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.GestorPartidas;
import es.psp.blackjack.servidor.http.ServidorHTTP;
import es.psp.blackjack.servidor.juego.Partida;
import es.psp.blackjack.servidor.persistencia.Persistencia;
import es.psp.blackjack.servidor.persistencia.PersistenciaMemoria;
import es.psp.blackjack.servidor.persistencia.PersistenciaSQLite;
import es.psp.blackjack.servidor.tcp.GestorSesiones;
import es.psp.blackjack.servidor.tcp.NotificadorTCP;
import es.psp.blackjack.servidor.tcp.ServidorTCP;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Aplicación servidor: arranca los dos servicios que comparten los mismos gestores.
 * <ul>
 *   <li>Servidor de partidas TCP (puerto 60000): identificación, jugadas, turnos y notificaciones.</li>
 *   <li>Servidor HTTP (puerto 8080): registro de jugadores, consultas, estadísticas e historial.</li>
 * </ul>
 * Uso: {@code java -jar blackjack.jar servidor [fichero.properties]}
 */
public final class ServidorBlackjack {

    private static final Logger LOG = Logger.getLogger(ServidorBlackjack.class.getName());

    private final ConfiguracionServidor config;
    private final Persistencia persistencia;
    private final ScheduledThreadPoolExecutor temporizador;
    private final GestorJugadores gestorJugadores;
    private final GestorPartidas gestorPartidas;
    private final ServicioCorreo correo;
    private final ServidorTCP servidorTCP;
    private final ServidorHTTP servidorHTTP;
    private final AtomicBoolean detenido = new AtomicBoolean(false);
    private final CountDownLatch fin = new CountDownLatch(1);

    private ServidorBlackjack(ConfiguracionServidor config) throws Exception {
        this.config = config;
        this.persistencia = config.persistenciaActivada()
                ? new PersistenciaSQLite(config.ficheroBaseDatos())
                : new PersistenciaMemoria();
        this.temporizador = new ScheduledThreadPoolExecutor(2, hilosConNombre("temporizador-"));
        this.temporizador.setRemoveOnCancelPolicy(true);

        // Lógica de negocio compartida por los dos servicios
        this.gestorJugadores = new GestorJugadores(persistencia);
        this.gestorPartidas = new GestorPartidas(config.reglas(), config.maxPartidasActivas(), config.maxRondas(),
                gestorJugadores, persistencia, temporizador);

        // Comunicación
        GestorSesiones sesiones = new GestorSesiones();
        gestorPartidas.agregarOyente(new NotificadorTCP(sesiones));
        this.correo = new ServicioCorreo(config.smtp());
        if (correo.estaActivado()) {
            gestorPartidas.agregarOyente(new NotificadorCorreo(correo, gestorJugadores));
        }
        this.servidorTCP = new ServidorTCP(config.puertoTcp(), config.maxConexiones(), gestorJugadores,
                gestorPartidas, sesiones);
        this.servidorHTTP = new ServidorHTTP(config.puertoHttp(), config.hilosHttp(), gestorJugadores, gestorPartidas);
    }

    public static void main(String[] args) {
        FormatoLog.configurar(Level.INFO);
        try {
            ConfiguracionServidor config = ConfiguracionServidor.cargar(args.length > 0 ? args[0] : null);
            ServidorBlackjack servidor = new ServidorBlackjack(config);
            servidor.iniciar();
            Runtime.getRuntime().addShutdownHook(new Thread(servidor::detener, "apagado"));
            servidor.consolaDeAdministracion();
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "No se pudo arrancar el servidor: " + e.getMessage(), e);
            System.exit(1);
        }
    }

    private void iniciar() throws IOException {
        LOG.info("Configuración: " + config.origen());
        LOG.info(() -> "Persistencia: " + persistencia.descripcion() + " | " + gestorJugadores.numeroRegistrados()
                + " jugadores y " + gestorPartidas.historial().size() + " partidas en el historial");
        LOG.info(() -> "Correo SMTP: " + config.smtp());
        LOG.info(() -> "Partidas activas simultáneas permitidas: " + config.maxPartidasActivas());
        servidorTCP.iniciar();
        try {
            servidorHTTP.iniciar();
        } catch (RuntimeException e) {
            servidorTCP.detener();
            throw e;
        }
        LOG.info("Servidor de Blackjack listo. Escribe 'ayuda' para ver los comandos de administración");
    }

    /** Comandos sencillos para el administrador en la consola del servidor. */
    private void consolaDeAdministracion() throws InterruptedException {
        try (BufferedReader consola = new BufferedReader(new InputStreamReader(System.in))) {
            String linea;
            while ((linea = consola.readLine()) != null) {
                switch (linea.trim().toLowerCase(Locale.ROOT)) {
                    case "" -> { }
                    case "estado" -> mostrarEstado();
                    case "salir" -> {
                        detener();
                        System.exit(0);
                    }
                    case "ayuda" -> System.out.println("Comandos: estado | salir | ayuda");
                    default -> System.out.println("Comando desconocido. Comandos: estado | salir | ayuda");
                }
            }
        } catch (IOException e) {
            LOG.fine("La consola de administración no está disponible");
        }
        fin.await();     // Sin consola (por ejemplo, lanzado en segundo plano): seguir hasta que se apague
    }

    private void mostrarEstado() {
        System.out.println("Conexiones TCP: " + servidorTCP.numeroConexiones()
                + " | Jugadores conectados: " + servidorTCP.jugadoresConectados());
        System.out.println("Partidas en juego: " + gestorPartidas.partidasEnJuego().size()
                + " | Terminadas: " + gestorPartidas.historial().size());
        for (Partida p : gestorPartidas.partidasEnJuego()) {
            System.out.println("  #" + p.getId() + " " + p.getNombre() + " [" + p.getEstado().getDescripcion()
                    + ", ronda " + p.getRonda() + "] " + p.jugadoresPresentes());
        }
    }

    /** Para los servicios y libera los recursos. Se puede llamar varias veces. */
    private void detener() {
        if (!detenido.compareAndSet(false, true)) {
            return;
        }
        LOG.info("Apagando el servidor...");
        servidorTCP.detener();
        servidorHTTP.detener();
        gestorPartidas.detener();
        temporizador.shutdownNow();
        correo.close();
        persistencia.close();
        LOG.info("Servidor detenido");
        fin.countDown();
    }

    private static java.util.concurrent.ThreadFactory hilosConNombre(String prefijo) {
        AtomicInteger contador = new AtomicInteger(1);
        return tarea -> {
            Thread hilo = new Thread(tarea, prefijo + contador.getAndIncrement());
            hilo.setDaemon(true);
            return hilo;
        };
    }
}
