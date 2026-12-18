package es.psp.blackjack.cliente.consola;

import es.psp.blackjack.cliente.FormatoTexto;
import es.psp.blackjack.cliente.red.ClienteHTTP;
import es.psp.blackjack.cliente.red.ConexionJuego;
import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.dto.JugadaRealizadaDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.protocolo.Mensaje;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Locale;

/**
 * Cliente de consola del Blackjack.
 * <p>
 * Usa los dos servicios del servidor: HTTP (con {@link ClienteHTTP}) para
 * registrarse y consultar la plataforma, y TCP (con {@link ConexionJuego}) para
 * jugar. Mientras el hilo principal lee los comandos del teclado, el hilo de la
 * conexión recibe las notificaciones del servidor y las muestra al momento.
 * <p>
 * Uso: {@code java -jar blackjack.jar consola [--ascii]}
 */
public class ClienteJuego implements ConexionJuego.Oyente {

    private final BufferedReader teclado;
    private final FormatoTexto formato;
    private ClienteHTTP http;
    private String host;
    private int puertoTcp;
    private volatile ConexionJuego conexion;
    private volatile MesaDTO mesa;
    private volatile boolean trazaJson;

    public ClienteJuego(boolean ascii) {
        Console consola = System.console();
        this.teclado = consola != null ? new BufferedReader(consola.reader()) : new BufferedReader(new InputStreamReader(System.in));
        this.formato = new FormatoTexto(ascii);
    }

    public static void main(String[] args) {
        boolean ascii = Arrays.asList(args).contains("--ascii");
        new ClienteJuego(ascii).ejecutar();
    }

    /** Pide los datos del servidor y procesa comandos hasta que el usuario escribe "salir". */
    public void ejecutar() {
        System.out.println("=====================================");
        System.out.println("   BLACKJACK ONLINE - Cliente consola");
        System.out.println("=====================================");
        try {
            host = preguntar("IP del servidor", "localhost");
            puertoTcp = preguntarEntero("Puerto TCP (partidas)", 60000);
            int puertoHttp = preguntarEntero("Puerto HTTP (plataforma)", 8080);
            http = new ClienteHTTP(host, puertoHttp);
            mostrarAyuda();
            String linea;
            while ((linea = leer("> ")) != null) {
                if (!ejecutarComando(linea.trim())) {
                    break;
                }
            }
        } catch (IOException e) {
            System.out.println("Error leyendo del teclado: " + e.getMessage());
        }
        desconectar();
        System.out.println("¡Hasta pronto!");
    }

    // =====================================================================
    // Comandos del usuario
    // =====================================================================

    /** @return false si hay que salir */
    private boolean ejecutarComando(String linea) {
        if (linea.isEmpty()) {
            return true;
        }
        String[] partes = linea.split("\\s+");
        String comando = partes[0].toLowerCase(Locale.ROOT);
        String[] args = Arrays.copyOfRange(partes, 1, partes.length);
        try {
            switch (comando) {
                case "ayuda", "?" -> mostrarAyuda();
                case "salir" -> {
                    return false;
                }
                // ---- HTTP: plataforma ----
                case "registrar" -> registrar(args);
                case "jugadores" -> imprimir(formato.jugadores(http.jugadores(args.length > 0 && args[0].startsWith("con"))));
                case "jugador" -> imprimir(formato.jugador(http.jugador(argumento(args, 0, "jugador <nombre|id>"))));
                case "email" -> cambiarEmail(args);
                case "baja" -> darDeBaja(args);
                case "partidas" -> listarPartidas(args);
                case "partida" -> imprimir(formato.detallePartida(http.partida(entero(argumento(args, 0, "partida <id>"))), yo()));
                case "cancelar" -> imprimir("Partida cancelada: " + http.cancelarPartida(entero(argumento(args, 0, "cancelar <id>"))).nombre());
                case "estadisticas" -> imprimir(formato.estadisticas(http.estadisticas()));
                case "historial" -> imprimir(formato.historial(args.length > 0 ? http.historialDe(args[0]) : http.historial(null)));
                case "resultado" -> imprimir(formato.resultadoCompleto(http.resultado(entero(argumento(args, 0, "resultado <id>")))));
                // ---- TCP: juego ----
                case "conectar" -> conectar(argumento(args, 0, "conectar <nombre>"));
                case "crear" -> crearPartida(args);
                case "unirse" -> conexion().unirse(entero(argumento(args, 0, "unirse <id>")));
                case "iniciar" -> conexion().iniciarPartida();
                case "apostar" -> conexion().apostar(entero(argumento(args, 0, "apostar <fichas>")));
                case "pedir", "p" -> conexion().jugar(Accion.PEDIR);
                case "plantarse", "plantar", "s" -> conexion().jugar(Accion.PLANTARSE);
                case "doblar", "d" -> conexion().jugar(Accion.DOBLAR);
                case "dividir", "div" -> conexion().jugar(Accion.DIVIDIR);
                case "abandonar" -> conexion().abandonarPartida();
                case "mesa" -> imprimir(mesa == null ? "No estás en ninguna mesa." : formato.mesa(mesa, yo()));
                case "json" -> alternarTraza();
                default -> imprimir("Comando desconocido: " + comando + ". Escribe 'ayuda'.");
            }
        } catch (ExcepcionJuego e) {
            imprimir("[ERROR " + e.getCodigo() + "] " + e.getMessage());
        } catch (IOException e) {
            imprimir("[ERROR] " + e.getMessage());
        } catch (IllegalArgumentException e) {
            imprimir(e.getMessage());
        }
        return true;
    }

    private void registrar(String[] args) throws ExcepcionJuego {
        String nombre = argumento(args, 0, "registrar <nombre> [email]");
        JugadorDTO jugador = http.registrarJugador(nombre, args.length > 1 ? args[1] : null);
        imprimir("Jugador registrado (HTTP 201): " + jugador.nombre() + " con id " + jugador.id()
                + ". Ahora conéctate con: conectar " + jugador.nombre());
    }

    private void cambiarEmail(String[] args) throws ExcepcionJuego {
        String nombre = argumento(args, 0, "email <nombre> <nuevo-email | ->");
        String email = argumento(args, 1, "email <nombre> <nuevo-email | ->");
        JugadorDTO jugador = http.actualizarEmail(nombre, email.equals("-") ? null : email);
        imprimir("Email actualizado: " + (jugador.email() == null ? "(sin email)" : jugador.email()));
    }

    private void darDeBaja(String[] args) throws ExcepcionJuego {
        JugadorDTO eliminado = http.eliminarJugador(argumento(args, 0, "baja <nombre>"));
        imprimir("Jugador eliminado: " + eliminado.nombre());
    }

    private void listarPartidas(String[] args) throws ExcepcionJuego {
        String filtro = args.length == 0 ? null : args[0].toLowerCase(Locale.ROOT);
        if ("finalizadas".equals(filtro)) {
            imprimir(formato.partidas(http.partidasEnEstado("FINALIZADA")));
        } else {
            imprimir(formato.partidas(http.partidas(filtro)));
        }
    }

    /** Abre la conexión TCP y se identifica. */
    private void conectar(String nombre) {
        if (conexion != null && !conexion.estaCerrada()) {
            imprimir("Ya estás conectado como " + conexion.getJugador() + ". Escribe 'salir' para cambiar de jugador.");
            return;
        }
        try {
            ConexionJuego nueva = ConexionJuego.conectar(host, puertoTcp, nombre, this);
            if (trazaJson) {
                nueva.setTraza(this::imprimirAsincrono);
            }
            conexion = nueva;
            imprimir("Conectado al servidor de partidas como " + nueva.getJugador() + ".");
            if (nueva.getDatosJugador() != null) {
                imprimir(formato.jugador(nueva.getDatosJugador()));
            }
            imprimir("Ahora puedes: partidas disponibles | crear [rondas] [plazas] [nombre] | unirse <id>");
        } catch (ExcepcionJuego e) {
            imprimir("[ERROR " + e.getCodigo() + "] " + e.getMessage());
        } catch (IOException e) {
            imprimir("[ERROR] No se puede conectar con " + host + ":" + puertoTcp + " (" + e.getMessage() + ")");
        }
    }

    /** crear [rondas] [plazas] [nombre con espacios] */
    private void crearPartida(String[] args) throws IOException {
        Integer rondas = args.length > 0 ? entero(args[0]) : null;
        Integer plazas = args.length > 1 ? entero(args[1]) : null;
        String nombre = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : null;
        conexion().crearPartida(nombre, rondas, plazas);
    }

    private void alternarTraza() {
        trazaJson = !trazaJson;
        ConexionJuego c = conexion;
        if (c != null) {
            c.setTraza(trazaJson ? this::imprimirAsincrono : null);
        }
        http.setTraza(trazaJson ? texto -> imprimir("  HTTP " + texto) : null);
        imprimir("Traza del protocolo " + (trazaJson ? "ACTIVADA: verás cada mensaje JSON (>> enviado, << recibido) "
                + "y cada petición HTTP" : "desactivada"));
    }

    private void desconectar() {
        ConexionJuego c = conexion;
        if (c != null) {
            c.close();
        }
    }

    // =====================================================================
    // Notificaciones del servidor (llegan por el hilo de la conexión)
    // =====================================================================

    @Override
    public void mensajeRecibido(Mensaje m) {
        try {
            String texto = describir(m);
            if (texto != null) {
                imprimirAsincrono(texto);
            }
        } catch (ExcepcionJSON e) {
            imprimirAsincrono(m.getMensaje() != null ? m.getMensaje() : m.getTipo().name());
        }
    }

    /** Texto que se muestra para cada tipo de mensaje (null si no hay que mostrar nada). */
    private String describir(Mensaje m) throws ExcepcionJSON {
        String yo = yo();
        switch (m.getTipo()) {
            case ESTADO_PARTIDA -> {
                mesa = m.datosComo(MesaDTO.class);        // solo se guarda; se ve con el comando 'mesa'
                return null;
            }
            case PARTIDA_CREADA -> {
                mesa = m.datosComo(MesaDTO.class);
                return m.getMensaje() + "\nOtros jugadores pueden unirse con: unirse " + m.getPartida()
                        + "\nCuando estéis todos escribe: iniciar";
            }
            case CARTAS_REPARTIDAS -> {
                mesa = m.datosComo(MesaDTO.class);
                return formato.mesa(mesa, yo);
            }
            case NUEVA_RONDA -> {
                AsientoDTO asiento = mesa == null ? null : mesa.asientoDe(yo);
                String fichas = asiento == null ? "" : " Tienes " + asiento.fichas() + " fichas.";
                return m.getMensaje() + fichas + "\n    Escribe: apostar <fichas>";
            }
            case TURNO -> {
                TurnoDTO turno = m.datosComo(TurnoDTO.class);
                return turno.jugador().equalsIgnoreCase(yo) ? formato.miTurno(turno) : "Turno de " + turno.jugador();
            }
            case JUGADA_ACEPTADA -> {
                return formato.jugada(m.datosComo(JugadaRealizadaDTO.class));
            }
            case TURNO_CRUPIER -> {
                return formato.crupier(m.datosComo(ManoDTO.class));
            }
            case RESULTADO_RONDA -> {
                return formato.resultadoRonda(m.datosComo(ResumenRondaDTO.class), yo);
            }
            case FIN_PARTIDA -> {
                mesa = null;
                return formato.finPartida(m.datosComo(ResultadoPartidaDTO.class))
                        + "\nPuedes crear otra partida o unirte a una: partidas disponibles";
            }
            case JUGADOR_ABANDONA -> {
                if (m.getJugador() != null && m.getJugador().equalsIgnoreCase(yo)) {
                    mesa = null;
                    return "Has abandonado la partida " + m.getPartida() + ".";
                }
                return m.getMensaje();
            }
            case PARTIDA_CANCELADA -> {
                mesa = null;
                return "La partida " + m.getPartida() + " se ha cancelado: " + m.getMensaje();
            }
            case ERROR -> {
                return "[ERROR " + m.getCodigo() + "] " + m.getMensaje();
            }
            default -> {
                return m.getMensaje() != null ? m.getMensaje() : m.getTipo().name();
            }
        }
    }

    @Override
    public void conexionCerrada(String motivo) {
        mesa = null;
        imprimirAsincrono(motivo + ". Escribe 'conectar <nombre>' para volver a conectarte o 'salir'.");
    }

    // =====================================================================
    // Utilidades de consola
    // =====================================================================

    private void mostrarAyuda() {
        imprimir("""
                Comandos (entre paréntesis, el servicio que se usa):
                  registrar <nombre> [email]   Registrar un jugador                (HTTP POST /jugadores)
                  conectar <nombre>            Conectarse e identificarse          (TCP IDENTIFICAR)
                  jugadores [conectados]       Ver jugadores                       (HTTP GET /jugadores)
                  jugador <nombre|id>          Ver un jugador y sus estadísticas   (HTTP GET /jugadores/{id})
                  email <nombre> <email|->     Cambiar o borrar el email           (HTTP PUT /jugadores/{id})
                  baja <nombre>                Eliminar un jugador desconectado    (HTTP DELETE /jugadores/{id})
                  partidas [disponibles|activas|finalizadas]                       (HTTP GET /partidas...)
                  partida <id>                 Ver una partida                     (HTTP GET /partidas/{id})
                  cancelar <id>                Cancelar una partida sin empezar    (HTTP DELETE /partidas/{id})
                  estadisticas                 Estadísticas y clasificación        (HTTP GET /estadisticas)
                  historial [nombre]           Partidas terminadas                 (HTTP GET /historial)
                  resultado <id>               Resultado completo con sus rondas   (HTTP GET /historial/{id})
                  crear [rondas] [plazas] [nombre]   Crear una partida             (TCP CREAR_PARTIDA)
                  unirse <id>                  Unirse a una partida                (TCP UNIR_PARTIDA)
                  iniciar                      Empezar la partida (anfitrión)      (TCP INICIAR_PARTIDA)
                  apostar <fichas>             Apostar en la ronda                 (TCP APOSTAR)
                  pedir (p) | plantarse (s) | doblar (d) | dividir (div)           (TCP JUGADA)
                  abandonar                    Dejar la partida                    (TCP ABANDONAR_PARTIDA)
                  mesa                         Ver la mesa (último estado recibido)
                  json                         Ver/ocultar los mensajes JSON y peticiones HTTP
                  ayuda | salir""");
    }

    private ConexionJuego conexion() throws IOException {
        ConexionJuego c = conexion;
        if (c == null || c.estaCerrada()) {
            throw new IOException("No estás conectado al servidor de partidas. Usa: conectar <nombre>");
        }
        return c;
    }

    private String yo() {
        ConexionJuego c = conexion;
        return c == null ? null : c.getJugador();
    }

    private String preguntar(String texto, String porDefecto) throws IOException {
        String respuesta = leer(texto + " [" + porDefecto + "]: ");
        return respuesta == null || respuesta.isBlank() ? porDefecto : respuesta.trim();
    }

    private int preguntarEntero(String texto, int porDefecto) throws IOException {
        while (true) {
            String respuesta = preguntar(texto, String.valueOf(porDefecto));
            try {
                return Integer.parseInt(respuesta);
            } catch (NumberFormatException e) {
                System.out.println("Escribe un número.");
            }
        }
    }

    private String leer(String prompt) throws IOException {
        synchronized (System.out) {
            System.out.print(prompt);
            System.out.flush();
        }
        return teclado.readLine();
    }

    private static String argumento(String[] args, int indice, String uso) {
        if (args.length <= indice) {
            throw new IllegalArgumentException("Uso: " + uso);
        }
        return args[indice];
    }

    private static int entero(String texto) {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Se esperaba un número y se ha escrito: " + texto);
        }
    }

    private void imprimir(String texto) {
        synchronized (System.out) {
            System.out.println(texto);
        }
    }

    /**
     * Muestra un aviso que llega del servidor mientras el usuario puede estar escribiendo:
     * "\r" vuelve al principio de la línea para escribir encima del indicador "> ",
     * y después se vuelve a mostrar el indicador.
     */
    private void imprimirAsincrono(String texto) {
        synchronized (System.out) {
            System.out.print("\r");
            System.out.println(texto);
            System.out.print("> ");
            System.out.flush();
        }
    }
}
