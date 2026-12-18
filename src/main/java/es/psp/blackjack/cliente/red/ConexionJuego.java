package es.psp.blackjack.cliente.red;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ApuestaDTO;
import es.psp.blackjack.comun.dto.DatosNuevaPartidaDTO;
import es.psp.blackjack.comun.dto.JugadaDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;
import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.protocolo.Mensaje;
import es.psp.blackjack.comun.protocolo.TipoMensaje;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Conexión TCP del cliente con el servidor de partidas.
 * <p>
 * Tiene un hilo que escucha continuamente al servidor y entrega cada mensaje al
 * {@link Oyente} (la consola o la ventana Swing), mientras el hilo principal
 * sigue libre para leer lo que hace el usuario y enviar sus jugadas.
 * Los mensajes se envían y reciben como una línea JSON cada uno.
 */
public class ConexionJuego implements AutoCloseable {

    /** Quien quiere enterarse de lo que envía el servidor. */
    public interface Oyente {
        /** Se llama desde el hilo lector para cada mensaje recibido. */
        void mensajeRecibido(Mensaje mensaje);

        /** Se llama una vez cuando la conexión termina (por el cliente o por el servidor). */
        void conexionCerrada(String motivo);
    }

    private static final int TIEMPO_CONEXION_MS = 5000;
    private static final int TIEMPO_IDENTIFICACION_MS = 10000;

    private final Socket socket;
    private final BufferedReader entrada;
    private final PrintWriter salida;
    private final String jugador;
    private final JugadorDTO datosJugador;
    private final Oyente oyente;
    private volatile Integer partidaActual;
    private volatile boolean cerrada;
    private volatile Consumer<String> traza;

    private ConexionJuego(Socket socket, BufferedReader entrada, PrintWriter salida, String jugador,
                          JugadorDTO datosJugador, Oyente oyente) {
        this.socket = socket;
        this.entrada = entrada;
        this.salida = salida;
        this.jugador = jugador;
        this.datosJugador = datosJugador;
        this.oyente = oyente;
        this.partidaActual = datosJugador == null ? null : datosJugador.partidaActual();
    }

    /**
     * Abre la conexión TCP, envía IDENTIFICAR y espera la respuesta.
     *
     * @throws ExcepcionJuego si el servidor rechaza al jugador (no registrado, ya conectado, servidor lleno...)
     * @throws IOException    si no se puede conectar con el servidor
     */
    public static ConexionJuego conectar(String host, int puerto, String jugador, Oyente oyente)
            throws IOException, ExcepcionJuego {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, puerto), TIEMPO_CONEXION_MS);
            socket.setSoTimeout(TIEMPO_IDENTIFICACION_MS);       // no esperar indefinidamente la respuesta
            BufferedReader entrada = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter salida = new PrintWriter(new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)), true);

            salida.println(GestorJSON.escribirMensaje(Mensaje.de(TipoMensaje.IDENTIFICAR).conJugador(jugador)));
            String linea = entrada.readLine();
            if (linea == null) {
                throw new IOException("El servidor ha cerrado la conexión");
            }
            Mensaje respuesta = GestorJSON.leerMensaje(linea);
            if (respuesta.getTipo() == TipoMensaje.ERROR) {
                throw new ExcepcionJuego(respuesta.getCodigo() == null ? 500 : respuesta.getCodigo(),
                        respuesta.getMensaje());
            }
            if (respuesta.getTipo() != TipoMensaje.IDENTIFICADO) {
                throw new IOException("Respuesta inesperada del servidor: " + respuesta.getTipo());
            }
            socket.setSoTimeout(0);                              // a partir de aquí se espera sin límite
            ConexionJuego conexion = new ConexionJuego(socket, entrada, salida, respuesta.getJugador(),
                    respuesta.datosComo(JugadorDTO.class), oyente);
            Thread lector = new Thread(conexion::escuchar, "escucha-servidor");
            lector.setDaemon(true);
            lector.start();
            return conexion;
        } catch (IOException | ExcepcionJuego e) {
            socket.close();
            throw e;
        } catch (ExcepcionJSON e) {
            socket.close();
            throw new IOException("El servidor ha respondido con un mensaje no válido", e);
        }
    }

    /** Bucle del hilo lector: cada línea recibida es un mensaje JSON completo. */
    private void escuchar() {
        String motivo = "El servidor ha cerrado la conexión";
        try {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (linea.isBlank()) {
                    continue;
                }
                anotar("<< " + linea);
                try {
                    Mensaje mensaje = GestorJSON.leerMensaje(linea);
                    actualizarPartidaActual(mensaje);
                    oyente.mensajeRecibido(mensaje);
                } catch (ExcepcionJSON e) {
                    anotar("(mensaje no válido ignorado)");
                } catch (RuntimeException e) {
                    anotar("(error al procesar un mensaje: " + e + ")");   // el hilo lector sigue escuchando
                }
            }
        } catch (IOException e) {
            motivo = cerrada ? "Desconectado del servidor" : "Se ha perdido la conexión con el servidor";
        } finally {
            cerrada = true;
            cerrarSocket();
        }
        oyente.conexionCerrada(motivo);
    }

    /** Recuerda en qué partida está el jugador según los mensajes del servidor. */
    private void actualizarPartidaActual(Mensaje m) {
        boolean soyYo = jugador.equalsIgnoreCase(m.getJugador());
        switch (m.getTipo()) {
            case PARTIDA_CREADA -> partidaActual = m.getPartida();
            case JUGADOR_UNIDO -> {
                if (soyYo) {
                    partidaActual = m.getPartida();
                }
            }
            case JUGADOR_ABANDONA -> {
                if (soyYo) {
                    partidaActual = null;
                }
            }
            case FIN_PARTIDA, PARTIDA_CANCELADA -> {
                if (m.getPartida() != null && m.getPartida().equals(partidaActual)) {
                    partidaActual = null;
                }
            }
            default -> {
                // El resto de mensajes no cambia la partida actual
            }
        }
    }

    // ------------------------------------------------------------------
    // Envío de peticiones
    // ------------------------------------------------------------------

    /** Envía un mensaje (siempre con el nombre de este jugador). */
    public synchronized void enviar(Mensaje mensaje) throws IOException {
        if (cerrada) {
            throw new IOException("No estás conectado al servidor de partidas");
        }
        String json = GestorJSON.escribirMensaje(mensaje.conJugador(jugador));
        anotar(">> " + json);
        salida.println(json);
        if (salida.checkError()) {
            throw new IOException("No se pudo enviar el mensaje: la conexión se ha cerrado");
        }
    }

    public void crearPartida(String nombre, Integer rondas, Integer maxJugadores) throws IOException {
        enviar(Mensaje.de(TipoMensaje.CREAR_PARTIDA).conDatos(new DatosNuevaPartidaDTO(nombre, rondas, maxJugadores)));
    }

    public void unirse(int idPartida) throws IOException {
        enviar(Mensaje.de(TipoMensaje.UNIR_PARTIDA).conPartida(idPartida));
    }

    public void iniciarPartida() throws IOException {
        enviar(Mensaje.de(TipoMensaje.INICIAR_PARTIDA).conPartida(partidaActual));
    }

    public void apostar(int fichas) throws IOException {
        enviar(Mensaje.de(TipoMensaje.APOSTAR).conPartida(partidaActual).conDatos(new ApuestaDTO(fichas)));
    }

    public void jugar(Accion accion) throws IOException {
        enviar(Mensaje.de(TipoMensaje.JUGADA).conPartida(partidaActual).conDatos(new JugadaDTO(accion)));
    }

    public void abandonarPartida() throws IOException {
        enviar(Mensaje.de(TipoMensaje.ABANDONAR_PARTIDA).conPartida(partidaActual));
    }

    /** Se despide del servidor (DESCONECTAR) y cierra el socket. */
    @Override
    public void close() {
        if (cerrada) {
            return;
        }
        try {
            enviar(Mensaje.de(TipoMensaje.DESCONECTAR));
        } catch (IOException ignorada) {
            // Se cierra igualmente
        }
        cerrada = true;
        cerrarSocket();
    }

    private void cerrarSocket() {
        try {
            socket.close();
        } catch (IOException ignorada) {
            // Ya estaba cerrado
        }
    }

    /** Activa (o desactiva con null) la traza de los mensajes JSON enviados (>>) y recibidos (<<). */
    public void setTraza(Consumer<String> traza) {
        this.traza = traza;
    }

    private void anotar(String texto) {
        Consumer<String> t = traza;
        if (t != null) {
            t.accept(texto);
        }
    }

    public String getJugador() {
        return jugador;
    }

    /** Datos del jugador que devolvió el servidor al identificarse. */
    public JugadorDTO getDatosJugador() {
        return datosJugador;
    }

    public Integer getPartidaActual() {
        return partidaActual;
    }

    public boolean estaCerrada() {
        return cerrada;
    }
}
