package es.psp.blackjack.servidor.gestion;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.DatosNuevaPartidaDTO;
import es.psp.blackjack.comun.dto.EstadisticasDTO;
import es.psp.blackjack.comun.dto.ManoResueltaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.modelo.EstadoPartida;
import es.psp.blackjack.comun.modelo.ResultadoMano;
import es.psp.blackjack.servidor.juego.Baraja;
import es.psp.blackjack.servidor.juego.OyentePartida;
import es.psp.blackjack.servidor.juego.Partida;
import es.psp.blackjack.servidor.juego.ReglasPartida;
import es.psp.blackjack.servidor.persistencia.ExcepcionPersistencia;
import es.psp.blackjack.servidor.persistencia.Persistencia;
import es.psp.blackjack.servidor.persistencia.RegistroJugador;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Partidas de la plataforma: las que se están jugando y el historial de las terminadas.
 * <p>
 * Es único y lo comparten el servidor TCP (crear, unirse, jugar) y el servidor
 * HTTP (consultas), así los dos servicios ven exactamente la misma información.
 * <ul>
 *   <li>{@code partidas}: mesas en espera o en curso ({@link ConcurrentHashMap}).</li>
 *   <li>{@code historial}: resultados de las terminadas, ordenados por id ({@link ConcurrentSkipListMap}).</li>
 *   <li>{@code partidaDeJugador}: en qué mesa está sentado cada jugador; un jugador solo puede estar en una.</li>
 * </ul>
 * También es oyente de cada partida: cuando una termina la pasa al historial,
 * actualiza las estadísticas de los jugadores y la guarda en la base de datos.
 */
public class GestorPartidas implements OyentePartida {

    private static final Logger LOG = Logger.getLogger(GestorPartidas.class.getName());
    private static final int LONGITUD_MAXIMA_NOMBRE = 40;
    private static final int TAMANO_RANKING = 10;

    private final ConcurrentHashMap<Integer, Partida> partidas = new ConcurrentHashMap<>();
    private final ConcurrentSkipListMap<Integer, ResultadoPartidaDTO> historial = new ConcurrentSkipListMap<>();
    private final ConcurrentHashMap<String, Integer> partidaDeJugador = new ConcurrentHashMap<>();
    private final List<OyentePartida> oyentes = new CopyOnWriteArrayList<>();
    private final AtomicInteger siguienteId;

    private final ReglasPartida reglasPorDefecto;
    private final int maxPartidasActivas;
    private final int maxRondas;
    private final GestorJugadores gestorJugadores;
    private final Persistencia persistencia;
    private final ScheduledExecutorService temporizador;

    /**
     * @param maxPartidasActivas mesas simultáneas permitidas (en espera + en curso); con 1 solo hay una partida activa
     * @param maxRondas          máximo de rondas que se puede pedir al crear una partida
     */
    public GestorPartidas(ReglasPartida reglasPorDefecto, int maxPartidasActivas, int maxRondas,
                          GestorJugadores gestorJugadores, Persistencia persistencia,
                          ScheduledExecutorService temporizador) throws ExcepcionPersistencia {
        this.reglasPorDefecto = reglasPorDefecto;
        this.maxPartidasActivas = maxPartidasActivas;
        this.maxRondas = maxRondas;
        this.gestorJugadores = gestorJugadores;
        this.persistencia = persistencia;
        this.temporizador = temporizador;
        for (ResultadoPartidaDTO resultado : persistencia.cargarHistorial()) {
            historial.put(resultado.id(), resultado);
        }
        this.siguienteId = new AtomicInteger(historial.isEmpty() ? 1 : historial.lastKey() + 1);
    }

    /** Oyente que recibirá los eventos de todas las partidas nuevas (por ejemplo, el notificador TCP). */
    public void agregarOyente(OyentePartida oyente) {
        oyentes.add(oyente);
    }

    // =====================================================================
    // Operaciones (llegan desde el servidor TCP o HTTP)
    // =====================================================================

    /**
     * Crea una mesa con el jugador como anfitrión. Se sincroniza para que la
     * comprobación del límite de partidas activas y el alta sean atómicas.
     */
    public Partida crearPartida(String anfitrion, DatosNuevaPartidaDTO datos) throws ExcepcionJuego {
        DatosNuevaPartidaDTO d = datos == null ? new DatosNuevaPartidaDTO(null, null, null) : datos;
        String nombre = d.nombre() == null || d.nombre().isBlank() ? "Mesa de " + anfitrion : d.nombre().trim();
        if (nombre.length() > LONGITUD_MAXIMA_NOMBRE) {
            throw ExcepcionJuego.peticionIncorrecta("El nombre de la partida no puede superar "
                    + LONGITUD_MAXIMA_NOMBRE + " caracteres");
        }
        int rondas = d.rondas() == null ? reglasPorDefecto.rondas() : d.rondas();
        if (rondas < 1 || rondas > maxRondas) {
            throw ExcepcionJuego.peticionIncorrecta("El número de rondas debe estar entre 1 y " + maxRondas);
        }
        int plazas = d.maxJugadores() == null ? reglasPorDefecto.maxJugadores() : d.maxJugadores();
        if (plazas < 1 || plazas > reglasPorDefecto.maxJugadores()) {
            throw ExcepcionJuego.peticionIncorrecta("El número de jugadores debe estar entre 1 y "
                    + reglasPorDefecto.maxJugadores());
        }

        synchronized (this) {
            if (partidas.size() >= maxPartidasActivas) {
                throw ExcepcionJuego.conflicto("Se ha alcanzado el máximo de " + maxPartidasActivas
                        + " partida(s) activa(s). Espera a que termine alguna o únete a una existente");
            }
            Integer actual = partidaDeJugador.get(clave(anfitrion));
            if (actual != null) {
                throw ExcepcionJuego.conflicto("Ya estás en la partida " + actual + ". Abandónala antes de crear otra");
            }
            int id = siguienteId.getAndIncrement();
            Partida partida = new Partida(id, nombre, reglasPorDefecto.conMesa(rondas, plazas),
                    new Baraja(reglasPorDefecto.mazos()), temporizador, anfitrion);
            partida.agregarOyente(this);              // primero el gestor: actualiza el registro antes de notificar
            oyentes.forEach(partida::agregarOyente);
            partidaDeJugador.put(clave(anfitrion), id);
            partida.anunciarCreacion();               // el anfitrión recibe PARTIDA_CREADA antes que nadie la vea
            partidas.put(id, partida);
            LOG.info(() -> "Partida " + id + " creada por " + anfitrion + ": '" + nombre + "', " + rondas
                    + " ronda(s), " + plazas + " plaza(s)");
            return partida;
        }
    }

    /** Sienta al jugador en una partida en espera. */
    public Partida unirse(String jugador, int idPartida) throws ExcepcionJuego {
        Partida partida = partidas.get(idPartida);
        if (partida == null) {
            throw historial.containsKey(idPartida)
                    ? ExcepcionJuego.conflicto("La partida " + idPartida + " ya ha terminado")
                    : ExcepcionJuego.noEncontrado("No existe la partida " + idPartida);
        }
        Integer actual = partidaDeJugador.putIfAbsent(clave(jugador), idPartida);
        if (actual != null) {
            throw ExcepcionJuego.conflicto(actual == idPartida ? "Ya estás en la partida " + idPartida
                    : "Ya estás en la partida " + actual + ". Abandónala antes de unirte a otra");
        }
        try {
            partida.unir(jugador);
        } catch (ExcepcionJuego e) {
            partidaDeJugador.remove(clave(jugador), idPartida);
            throw e;
        }
        return partida;
    }

    /** Partida en la que está sentado el jugador. */
    public Partida partidaDe(String jugador) throws ExcepcionJuego {
        Integer id = partidaDeJugador.get(clave(jugador));
        Partida partida = id == null ? null : partidas.get(id);
        if (partida == null) {
            throw ExcepcionJuego.conflicto("No estás en ninguna partida. Crea una o únete a una existente");
        }
        return partida;
    }

    /** Id de la partida en la que está el jugador, si está en alguna. */
    public Optional<Integer> idPartidaDe(String jugador) {
        return Optional.ofNullable(partidaDeJugador.get(clave(jugador)));
    }

    /**
     * El jugador deja su partida. Con {@code desconexion} se llama al perder la
     * conexión: si no estaba en ninguna partida no es un error.
     */
    public void abandonar(String jugador, boolean desconexion) throws ExcepcionJuego {
        Integer id = partidaDeJugador.remove(clave(jugador));
        if (id == null) {
            if (desconexion) {
                return;
            }
            throw ExcepcionJuego.conflicto("No estás en ninguna partida");
        }
        Partida partida = partidas.get(id);
        if (partida != null) {
            partida.abandonar(jugador, desconexion);
        }
    }

    /** Anula una partida que todavía no ha empezado (DELETE /partidas/{id}). */
    public void cancelar(int idPartida) throws ExcepcionJuego {
        Partida partida = partidas.get(idPartida);
        if (partida == null) {
            throw historial.containsKey(idPartida)
                    ? ExcepcionJuego.conflicto("La partida " + idPartida + " ya ha terminado")
                    : ExcepcionJuego.noEncontrado("No existe la partida " + idPartida);
        }
        partida.cancelar("La partida ha sido cancelada por la administración de la plataforma");
    }

    /** Para los temporizadores de todas las partidas (al apagar el servidor). */
    public void detener() {
        partidas.values().forEach(Partida::detener);
    }

    // =====================================================================
    // Consultas
    // =====================================================================

    /** Partidas en espera o en curso, por id. */
    public List<Partida> partidasEnJuego() {
        return partidas.values().stream().sorted(Comparator.comparingInt(Partida::getId)).toList();
    }

    /** Partidas que admiten jugadores. */
    public List<Partida> partidasDisponibles() {
        return partidasEnJuego().stream().filter(Partida::tienePlazaLibre).toList();
    }

    /** Partidas que se están jugando. */
    public List<Partida> partidasActivas() {
        return partidasEnJuego().stream().filter(p -> p.getEstado().enCurso()).toList();
    }

    public Optional<Partida> buscarEnJuego(int id) {
        return Optional.ofNullable(partidas.get(id));
    }

    public Optional<ResultadoPartidaDTO> buscarResultado(int id) {
        return Optional.ofNullable(historial.get(id));
    }

    /** Partidas terminadas, de la más reciente a la más antigua. */
    public List<ResultadoPartidaDTO> historial() {
        return List.copyOf(historial.descendingMap().values());
    }

    public List<ResultadoPartidaDTO> historialDe(String jugador) {
        return historial().stream().filter(r -> r.participa(jugador)).toList();
    }

    /** Estadísticas globales calculadas a partir de las partidas en juego y del historial. */
    public EstadisticasDTO estadisticas() {
        List<Partida> enJuego = partidasEnJuego();
        int enEspera = (int) enJuego.stream().filter(p -> p.getEstado() == EstadoPartida.ESPERANDO_JUGADORES).count();
        int enCurso = (int) enJuego.stream().filter(p -> p.getEstado().enCurso()).count();
        int rondas = 0;
        int manos = 0;
        int ganadasJugadores = 0;
        int ganadasBanca = 0;
        int empates = 0;
        int blackjacks = 0;
        for (ResultadoPartidaDTO resultado : historial.values()) {
            for (ResumenRondaDTO ronda : resultado.rondas()) {
                rondas++;
                for (ManoResueltaDTO mano : ronda.manos()) {
                    manos++;
                    ResultadoMano r = mano.resultado();
                    if (r.esVictoria()) {
                        ganadasJugadores++;
                    } else if (r.esDerrota()) {
                        ganadasBanca++;
                    } else {
                        empates++;
                    }
                    if (r == ResultadoMano.BLACKJACK) {
                        blackjacks++;
                    }
                }
            }
        }
        double porcentajeBanca = manos == 0 ? 0 : Math.round(ganadasBanca * 1000.0 / manos) / 10.0;
        return new EstadisticasDTO(gestorJugadores.numeroRegistrados(), gestorJugadores.numeroConectados(), enEspera,
                enCurso, historial.size(), rondas, manos, ganadasJugadores, ganadasBanca, empates, blackjacks,
                porcentajeBanca, gestorJugadores.ranking(TAMANO_RANKING));
    }

    // =====================================================================
    // Eventos de las partidas
    // =====================================================================

    @Override
    public void partidaFinalizada(Partida partida, ResultadoPartidaDTO resultado) {
        historial.put(partida.getId(), resultado);
        partidas.remove(partida.getId());
        liberarJugadores(partida);
        List<RegistroJugador> actualizados = gestorJugadores.registrarResultado(resultado);
        try {
            persistencia.guardarPartida(resultado, actualizados);
        } catch (ExcepcionPersistencia e) {
            // La partida sigue en el historial en memoria aunque no se haya podido guardar
            LOG.log(Level.SEVERE, "No se pudo guardar la partida " + partida.getId() + " en la base de datos", e);
        }
    }

    @Override
    public void partidaCancelada(Partida partida, String motivo) {
        partidas.remove(partida.getId());
        liberarJugadores(partida);
    }

    private void liberarJugadores(Partida partida) {
        for (String jugador : partida.todosLosJugadores()) {
            partidaDeJugador.remove(clave(jugador), partida.getId());
        }
    }

    private static String clave(String jugador) {
        return jugador.trim().toLowerCase(Locale.ROOT);
    }
}
