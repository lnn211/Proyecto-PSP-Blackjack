package es.psp.blackjack.servidor.tcp;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ApuestaDTO;
import es.psp.blackjack.comun.dto.DatosNuevaPartidaDTO;
import es.psp.blackjack.comun.dto.JugadaDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;
import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.protocolo.Mensaje;
import es.psp.blackjack.comun.protocolo.TipoMensaje;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.GestorPartidas;
import es.psp.blackjack.servidor.gestion.Jugador;
import es.psp.blackjack.servidor.juego.Partida;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Atiende la conexión TCP de un jugador (un objeto y un hilo por cliente).
 *
 * <h2>Delimitación de mensajes</h2>
 * TCP es un flujo de bytes: no conserva los límites de los mensajes. Por eso el
 * protocolo envía un objeto JSON por línea. {@link BufferedReader#readLine()}
 * devuelve siempre una línea completa, aunque haya llegado en varios trozos o
 * junto a otras, y {@link PrintWriter#println} añade el salto de línea al enviar.
 *
 * <h2>Hilos</h2>
 * <ul>
 *   <li>Hilo lector (este Runnable): lee las peticiones y las procesa de una en una.</li>
 *   <li>Hilo escritor (un executor de un solo hilo): saca los mensajes de la cola de
 *       salida y los escribe en el socket en orden. Quien envía solo encola, así la
 *       lógica de una partida nunca se queda bloqueada esperando a un cliente lento.</li>
 * </ul>
 */
public class ManejadorJugador implements Runnable {

    private static final Logger LOG = Logger.getLogger(ManejadorJugador.class.getName());

    private final Socket socket;
    private final String direccion;
    private final BufferedReader entrada;
    private final PrintWriter salida;
    private final ExecutorService colaSalida;
    private final AtomicBoolean cerrada = new AtomicBoolean(false);

    private final ServidorTCP servidor;
    private final GestorJugadores gestorJugadores;
    private final GestorPartidas gestorPartidas;
    private final GestorSesiones sesiones;

    /** Nombre del jugador una vez identificado (null hasta entonces). */
    private volatile String jugador;

    ManejadorJugador(Socket socket, ServidorTCP servidor, GestorJugadores gestorJugadores,
                     GestorPartidas gestorPartidas, GestorSesiones sesiones) throws IOException {
        this.socket = socket;
        this.direccion = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
        this.servidor = servidor;
        this.gestorJugadores = gestorJugadores;
        this.gestorPartidas = gestorPartidas;
        this.sesiones = sesiones;
        this.entrada = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.salida = new PrintWriter(new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)), true);
        this.colaSalida = Executors.newSingleThreadExecutor(tarea -> new Thread(tarea, "salida-" + direccion));
    }

    /** Bucle del hilo lector: una línea = un mensaje JSON. */
    @Override
    public void run() {
        Thread.currentThread().setName("jugador-" + direccion);
        try {
            String linea;
            while (!cerrada.get() && (linea = entrada.readLine()) != null) {
                if (!linea.isBlank()) {
                    procesar(linea);
                }
            }
        } catch (IOException e) {
            if (!cerrada.get()) {
                LOG.info(() -> "Conexión perdida con " + quien() + ": " + e.getMessage());
            }
        } finally {
            cerrar();
        }
    }

    /** Convierte la línea en un Mensaje, lo atiende y responde con ERROR si algo no es válido. */
    private void procesar(String linea) {
        Mensaje peticion;
        try {
            peticion = GestorJSON.leerMensaje(linea);
        } catch (ExcepcionJSON e) {
            LOG.warning(() -> quien() + " envió un mensaje mal formado: " + recortar(linea));
            enviar(Mensaje.error(ExcepcionJuego.PETICION_INCORRECTA,
                    "Mensaje mal formado: cada mensaje debe ser un objeto JSON en una sola línea"));
            return;
        }
        if (peticion.getTipo() == null) {
            enviar(Mensaje.error(ExcepcionJuego.PETICION_INCORRECTA, "Falta el campo 'tipo' o el tipo no existe"));
            return;
        }
        LOG.info(() -> quien() + " -> " + recortar(linea));
        try {
            atender(peticion);
        } catch (ExcepcionJuego e) {
            LOG.info(() -> quien() + ": " + peticion.getTipo() + " rechazado (" + e.getCodigo() + ") " + e.getMessage());
            enviar(Mensaje.error(e.getCodigo(), e.getMessage()).conPartida(peticion.getPartida()));
        } catch (ExcepcionJSON e) {
            enviar(Mensaje.error(ExcepcionJuego.PETICION_INCORRECTA,
                    "Los datos de " + peticion.getTipo() + " no tienen el formato esperado"));
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Error inesperado procesando " + linea, e);
            enviar(Mensaje.error(ExcepcionJuego.ERROR_INTERNO, "Error interno del servidor"));
        }
    }

    /** Ejecuta la petición según su tipo. */
    private void atender(Mensaje m) throws ExcepcionJuego, ExcepcionJSON {
        if (m.getTipo() == TipoMensaje.IDENTIFICAR) {
            identificar(m);
            return;
        }
        if (jugador == null) {
            throw new ExcepcionJuego(ExcepcionJuego.NO_IDENTIFICADO, "Primero tienes que identificarte (IDENTIFICAR)");
        }
        if (m.getJugador() != null && !m.getJugador().equalsIgnoreCase(jugador)) {
            throw ExcepcionJuego.prohibido("No puedes enviar mensajes en nombre de otro jugador");
        }
        switch (m.getTipo()) {
            case CREAR_PARTIDA -> gestorPartidas.crearPartida(jugador, m.datosComo(DatosNuevaPartidaDTO.class));
            case UNIR_PARTIDA -> {
                if (m.getPartida() == null) {
                    throw ExcepcionJuego.peticionIncorrecta("Falta el campo 'partida' con el id de la partida");
                }
                gestorPartidas.unirse(jugador, m.getPartida());
            }
            case INICIAR_PARTIDA -> partidaActual(m).iniciar(jugador);
            case APOSTAR -> {
                ApuestaDTO apuesta = m.datosComo(ApuestaDTO.class);
                if (apuesta == null) {
                    throw ExcepcionJuego.peticionIncorrecta("Falta la apuesta: \"datos\":{\"fichas\":100}");
                }
                partidaActual(m).apostar(jugador, apuesta.fichas());
            }
            case JUGADA -> {
                JugadaDTO jugada = m.datosComo(JugadaDTO.class);
                Accion accion = jugada == null ? null : jugada.accion();
                partidaActual(m).jugar(jugador, accion);
            }
            case ABANDONAR_PARTIDA -> {
                partidaActual(m);
                gestorPartidas.abandonar(jugador, false);
            }
            case DESCONECTAR -> cerrar();
            default -> throw ExcepcionJuego.peticionIncorrecta("El mensaje " + m.getTipo() + " solo lo envía el servidor");
        }
    }

    /** IDENTIFICAR: el jugador tiene que estar registrado (HTTP) y no estar ya conectado. */
    private void identificar(Mensaje m) throws ExcepcionJuego {
        if (jugador != null) {
            throw ExcepcionJuego.conflicto("Ya estás identificado como " + jugador);
        }
        Jugador registrado = gestorJugadores.conectar(m.getJugador());
        jugador = registrado.getNombre();
        sesiones.registrar(jugador, this);
        LOG.info(() -> "Jugador identificado: " + jugador + " desde " + direccion);
        enviar(Mensaje.de(TipoMensaje.IDENTIFICADO)
                .conJugador(jugador)
                .conMensaje("Hola, " + jugador + ". Te has conectado al servidor de Blackjack")
                .conDatos(registrado.aDTO(true, gestorPartidas.idPartidaDe(jugador).orElse(null))));
    }

    /** Partida del jugador; si el mensaje indica otra, se rechaza. */
    private Partida partidaActual(Mensaje m) throws ExcepcionJuego {
        Partida partida = gestorPartidas.partidaDe(jugador);
        if (m.getPartida() != null && m.getPartida() != partida.getId()) {
            throw ExcepcionJuego.conflicto("No estás en la partida " + m.getPartida() + " (estás en la "
                    + partida.getId() + ")");
        }
        return partida;
    }

    // ------------------------------------------------------------------
    // Envío
    // ------------------------------------------------------------------

    public void enviar(Mensaje mensaje) {
        enviarJson(GestorJSON.escribirMensaje(mensaje));
    }

    /** Encola una línea JSON para enviarla. Vuelve al momento, sin esperar a la red. */
    void enviarJson(String json) {
        if (cerrada.get()) {
            return;
        }
        try {
            colaSalida.execute(() -> {
                salida.println(json);              // println añade el salto de línea que delimita el mensaje
                if (salida.checkError()) {
                    cerrarSocket();                // el cliente ya no está: el hilo lector terminará la sesión
                }
            });
        } catch (RejectedExecutionException e) {
            // La conexión se está cerrando
        }
    }

    /** Rechaza la conexión (servidor lleno) sin llegar a atenderla. */
    void rechazar(Mensaje motivo) {
        salida.println(GestorJSON.escribirMensaje(motivo));
        cerrada.set(true);
        colaSalida.shutdownNow();
        cerrarSocket();
    }

    // ------------------------------------------------------------------
    // Cierre
    // ------------------------------------------------------------------

    /**
     * Termina la sesión: el jugador abandona su partida (para que no la bloquee),
     * deja de constar como conectado y se cierra el socket. Puede llamarse desde
     * varios sitios; solo la primera llamada hace algo.
     */
    void cerrar() {
        if (!cerrada.compareAndSet(false, true)) {
            return;
        }
        String nombre = jugador;
        if (nombre != null) {
            if (!servidor.estaDeteniendose()) {
                try {
                    gestorPartidas.abandonar(nombre, true);
                } catch (ExcepcionJuego e) {
                    LOG.fine(() -> "Al desconectar " + nombre + ": " + e.getMessage());
                }
            }
            sesiones.eliminar(nombre, this);
            gestorJugadores.desconectar(nombre);
        }
        LOG.info(() -> "Conexión cerrada: " + quien());
        colaSalida.shutdown();                     // deja salir los mensajes pendientes
        try {
            colaSalida.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        cerrarSocket();
        servidor.conexionTerminada(this);
    }

    /** Cierre ordenado cuando se apaga el servidor. */
    void cerrarPorApagado() {
        enviar(Mensaje.de(TipoMensaje.AVISO).conMensaje("El servidor se está apagando. Hasta pronto"));
        cerrar();
    }

    private void cerrarSocket() {
        try {
            socket.close();
        } catch (IOException ignorada) {
            // Ya estaba cerrado
        }
    }

    String getJugador() {
        return jugador;
    }

    String getDireccion() {
        return direccion;
    }

    private String quien() {
        return jugador == null ? direccion : jugador + " (" + direccion + ")";
    }

    private static String recortar(String texto) {
        return texto.length() <= 300 ? texto : texto.substring(0, 300) + "...";
    }
}
