package es.psp.blackjack.servidor.gestion;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;
import es.psp.blackjack.comun.dto.RankingDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.servidor.Fechas;
import es.psp.blackjack.servidor.persistencia.ExcepcionPersistencia;
import es.psp.blackjack.servidor.persistencia.Persistencia;
import es.psp.blackjack.servidor.persistencia.RegistroJugador;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Jugadores registrados y jugadores conectados.
 * <p>
 * Lo comparten el servidor HTTP (registro y consultas) y el servidor TCP
 * (identificación al conectarse), así ambos ven siempre los mismos datos.
 * Se usan colecciones concurrentes: {@link ConcurrentHashMap#putIfAbsent} hace
 * en un solo paso atómico la comprobación "¿existe ya?" y la inserción, de modo
 * que dos registros simultáneos con el mismo nombre no pueden colarse los dos.
 */
public class GestorJugadores {

    private static final Logger LOG = Logger.getLogger(GestorJugadores.class.getName());

    /** Empieza por letra; letras, números o guion bajo; de 3 a 20 caracteres. */
    private static final Pattern PATRON_NOMBRE = Pattern.compile("^\\p{L}[\\p{L}\\p{N}_]{2,19}$");
    private static final Pattern PATRON_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int LONGITUD_MAXIMA_EMAIL = 100;

    /** Clave: nombre en minúsculas, así "Ana" y "ana" son el mismo jugador. */
    private final ConcurrentHashMap<String, Jugador> jugadores = new ConcurrentHashMap<>();
    private final Set<String> conectados = ConcurrentHashMap.newKeySet();
    private final AtomicInteger siguienteId;
    private final Persistencia persistencia;

    /** Carga los jugadores guardados (si la persistencia está activada). */
    public GestorJugadores(Persistencia persistencia) throws ExcepcionPersistencia {
        this.persistencia = persistencia;
        int maximoId = 0;
        for (RegistroJugador registro : persistencia.cargarJugadores()) {
            jugadores.put(clave(registro.nombre()), new Jugador(registro));
            maximoId = Math.max(maximoId, registro.id());
        }
        this.siguienteId = new AtomicInteger(maximoId + 1);
    }

    /** Registra un jugador nuevo (POST /jugadores). */
    public Jugador registrar(String nombre, String email) throws ExcepcionJuego {
        String nombreLimpio = nombre == null ? "" : nombre.trim();
        if (!PATRON_NOMBRE.matcher(nombreLimpio).matches()) {
            throw ExcepcionJuego.peticionIncorrecta("Nombre no válido: debe empezar por una letra y tener de 3 a 20 "
                    + "letras, números o guiones bajos");
        }
        if (nombreLimpio.equalsIgnoreCase("crupier")) {
            throw ExcepcionJuego.peticionIncorrecta("El nombre 'crupier' está reservado");
        }
        String emailLimpio = validarEmail(email);
        Jugador nuevo = new Jugador(siguienteId.getAndIncrement(), nombreLimpio, emailLimpio, Fechas.ahora());
        if (jugadores.putIfAbsent(clave(nombreLimpio), nuevo) != null) {
            throw ExcepcionJuego.conflicto("Ya existe un jugador llamado '" + nombreLimpio + "'");
        }
        try {
            persistencia.insertarJugador(nuevo.aRegistro());
        } catch (ExcepcionPersistencia e) {
            jugadores.remove(clave(nombreLimpio), nuevo);
            LOG.log(Level.SEVERE, "Error al guardar el jugador " + nombreLimpio, e);
            throw new ExcepcionJuego(ExcepcionJuego.ERROR_INTERNO, "No se pudo guardar el jugador");
        }
        LOG.info(() -> "Jugador registrado: " + nombreLimpio + " (id " + nuevo.getId() + ")");
        return nuevo;
    }

    /** Busca por id numérico ("5") o por nombre ("ana"). */
    public Jugador buscar(String idONombre) throws ExcepcionJuego {
        Optional<Jugador> encontrado;
        if (idONombre != null && idONombre.matches("\\d{1,9}")) {
            int id = Integer.parseInt(idONombre);
            encontrado = jugadores.values().stream().filter(j -> j.getId() == id).findFirst();
        } else {
            encontrado = porNombre(idONombre);
        }
        return encontrado.orElseThrow(() -> ExcepcionJuego.noEncontrado("No existe el jugador '" + idONombre + "'"));
    }

    public Optional<Jugador> porNombre(String nombre) {
        return nombre == null ? Optional.empty() : Optional.ofNullable(jugadores.get(clave(nombre)));
    }

    /** Todos los jugadores ordenados por id. */
    public List<Jugador> listar() {
        return jugadores.values().stream().sorted(Comparator.comparingInt(Jugador::getId)).toList();
    }

    /** Cambia (o borra, si llega vacío) el email de un jugador (PUT /jugadores/{id}). */
    public Jugador actualizarEmail(String idONombre, String email) throws ExcepcionJuego {
        Jugador jugador = buscar(idONombre);
        String emailLimpio = validarEmail(email);
        String anterior = jugador.getEmail();
        jugador.setEmail(emailLimpio);
        try {
            persistencia.actualizarJugador(jugador.aRegistro());
        } catch (ExcepcionPersistencia e) {
            jugador.setEmail(anterior);
            LOG.log(Level.SEVERE, "Error al actualizar el jugador " + jugador.getNombre(), e);
            throw new ExcepcionJuego(ExcepcionJuego.ERROR_INTERNO, "No se pudo actualizar el jugador");
        }
        return jugador;
    }

    /** Da de baja a un jugador (DELETE /jugadores/{id}). No se permite si está conectado. */
    public synchronized Jugador eliminar(String idONombre) throws ExcepcionJuego {
        Jugador jugador = buscar(idONombre);
        if (conectados.contains(clave(jugador.getNombre()))) {
            throw ExcepcionJuego.conflicto("No se puede eliminar a " + jugador.getNombre() + " mientras está conectado");
        }
        try {
            persistencia.eliminarJugador(jugador.getId());
        } catch (ExcepcionPersistencia e) {
            LOG.log(Level.SEVERE, "Error al eliminar el jugador " + jugador.getNombre(), e);
            throw new ExcepcionJuego(ExcepcionJuego.ERROR_INTERNO, "No se pudo eliminar el jugador");
        }
        jugadores.remove(clave(jugador.getNombre()), jugador);
        LOG.info(() -> "Jugador eliminado: " + jugador.getNombre());
        return jugador;
    }

    /**
     * Identifica a un jugador que se conecta por TCP. Debe estar registrado y no
     * puede tener otra conexión abierta (no se permiten dos sesiones a la vez).
     */
    public synchronized Jugador conectar(String nombre) throws ExcepcionJuego {
        if (nombre == null || nombre.isBlank()) {
            throw ExcepcionJuego.peticionIncorrecta("Falta el nombre del jugador");
        }
        Jugador jugador = porNombre(nombre.trim()).orElseThrow(() -> ExcepcionJuego.noEncontrado(
                "El jugador '" + nombre.trim() + "' no está registrado. Regístrate antes por HTTP (POST /jugadores)"));
        if (!conectados.add(clave(jugador.getNombre()))) {
            throw ExcepcionJuego.conflicto("El jugador " + jugador.getNombre() + " ya está conectado desde otra sesión");
        }
        return jugador;
    }

    public synchronized void desconectar(String nombre) {
        conectados.remove(clave(nombre));
    }

    public boolean estaConectado(String nombre) {
        return conectados.contains(clave(nombre));
    }

    public int numeroConectados() {
        return conectados.size();
    }

    public int numeroRegistrados() {
        return jugadores.size();
    }

    /**
     * Suma el resultado de una partida a las estadísticas de cada participante.
     *
     * @return los datos actualizados, para guardarlos en la base de datos
     */
    public List<RegistroJugador> registrarResultado(ResultadoPartidaDTO resultado) {
        List<RegistroJugador> actualizados = new ArrayList<>();
        for (ClasificacionDTO c : resultado.clasificacion()) {
            porNombre(c.jugador()).ifPresent(jugador -> {
                jugador.registrarPartida(c, resultado.ganadores().contains(c.jugador()));
                actualizados.add(jugador.aRegistro());
            });
        }
        return actualizados;
    }

    /** Clasificación general: más partidas ganadas y, a igualdad, mejor balance de fichas. */
    public List<RankingDTO> ranking(int limite) {
        record Fila(Jugador jugador, EstadisticasJugadorDTO e) {
        }
        List<Fila> filas = jugadores.values().stream()
                .map(j -> new Fila(j, j.estadisticas()))
                .filter(f -> f.e().partidasJugadas() > 0)
                .sorted(Comparator.comparingInt((Fila f) -> f.e().partidasGanadas()).reversed()
                        .thenComparing(Comparator.comparingInt((Fila f) -> f.e().balanceFichas()).reversed())
                        .thenComparing(f -> f.jugador().getNombre()))
                .limit(limite)
                .toList();
        List<RankingDTO> ranking = new ArrayList<>();
        int posicion = 1;
        for (Fila f : filas) {
            ranking.add(new RankingDTO(posicion++, f.jugador().getNombre(), f.e().partidasJugadas(),
                    f.e().partidasGanadas(), f.e().balanceFichas()));
        }
        return ranking;
    }

    private static String validarEmail(String email) throws ExcepcionJuego {
        if (email == null || email.isBlank()) {
            return null;
        }
        String limpio = email.trim();
        if (limpio.length() > LONGITUD_MAXIMA_EMAIL || !PATRON_EMAIL.matcher(limpio).matches()) {
            throw ExcepcionJuego.peticionIncorrecta("Email no válido: " + limpio);
        }
        return limpio;
    }

    private static String clave(String nombre) {
        return nombre.trim().toLowerCase(Locale.ROOT);
    }
}
