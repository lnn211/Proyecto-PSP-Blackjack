package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.JugadaRealizadaDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.ManoResueltaDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.dto.NuevaRondaDTO;
import es.psp.blackjack.comun.dto.PartidaResumenDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.EstadoPartida;
import es.psp.blackjack.comun.modelo.Rango;
import es.psp.blackjack.comun.modelo.ResultadoMano;
import es.psp.blackjack.servidor.Fechas;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Una mesa de Blackjack: jugadores, crupier, rondas y turnos.
 *
 * <h2>Concurrencia</h2>
 * Varios hilos pueden actuar a la vez sobre la misma partida: el hilo de cada
 * jugador (sus mensajes TCP), el hilo del temporizador (tiempo agotado) y los
 * hilos del servidor HTTP (consultas). Todos los métodos públicos son
 * {@code synchronized}: el monitor de la partida garantiza que las jugadas se
 * aplican de una en una y siempre sobre el estado más reciente. Si dos clientes
 * envían una jugada a la vez, la segunda se valida con el estado que dejó la
 * primera (y será rechazada si ya no es su turno). Cada partida tiene su propio
 * monitor, así que mesas distintas se juegan en paralelo sin esperarse.
 *
 * <h2>Autoridad del servidor</h2>
 * El cliente solo envía intenciones (apostar, pedir...). Esta clase valida cada
 * una (fase de la partida, turno, fichas, reglas del {@link MotorJuego}), reparte
 * las cartas y decide los resultados. La carta tapada del crupier nunca sale de
 * aquí hasta que le toca jugar.
 */
public class Partida {

    private static final Logger LOG = Logger.getLogger(Partida.class.getName());

    /** Nombre que se usa en "siguienteTurno" cuando le toca al crupier. */
    public static final String CRUPIER = "CRUPIER";

    private final int id;
    private final String nombre;
    private final ReglasPartida reglas;
    private final Baraja baraja;
    private final ScheduledExecutorService temporizador;
    private final List<OyentePartida> oyentes = new CopyOnWriteArrayList<>();
    private final String fechaCreacion = Fechas.ahora();

    // ---- Estado protegido por el monitor de la partida ----
    private final List<Asiento> asientos = new ArrayList<>();
    private final List<ResumenRondaDTO> rondasJugadas = new ArrayList<>();
    private Mano crupier = new Mano(0);
    private boolean cartaCrupierOculta;
    private EstadoPartida estado = EstadoPartida.ESPERANDO_JUGADORES;
    private String anfitrion;
    private int ronda;
    private int turno = -1;
    private long esperaActual;
    private ScheduledFuture<?> tareaProgramada;
    private String fechaInicio;
    private String fechaFin;
    private ResultadoPartidaDTO resultado;

    /**
     * Crea la mesa con su anfitrión ya sentado.
     *
     * @param temporizador hilo compartido que avisa cuando se agota el tiempo de apostar o de jugar
     */
    public Partida(int id, String nombre, ReglasPartida reglas, Baraja baraja,
                   ScheduledExecutorService temporizador, String anfitrion) {
        this.id = id;
        this.nombre = nombre;
        this.reglas = reglas;
        this.baraja = baraja;
        this.temporizador = temporizador;
        this.anfitrion = anfitrion;
        this.asientos.add(new Asiento(anfitrion, reglas.fichasIniciales()));
    }

    public void agregarOyente(OyentePartida oyente) {
        oyentes.add(oyente);
    }

    // =====================================================================
    // Operaciones de los jugadores
    // =====================================================================

    /** Avisa a los oyentes de que la mesa existe. Se llama una vez, antes de publicarla en el gestor. */
    public synchronized void anunciarCreacion() {
        emitir(o -> o.partidaCreada(this));
        emitirEstado();
    }

    /** Sienta a un jugador en la mesa (solo antes de empezar y si hay sitio). */
    public synchronized void unir(String jugador) throws ExcepcionJuego {
        if (estado != EstadoPartida.ESPERANDO_JUGADORES) {
            throw ExcepcionJuego.conflicto("La partida " + id + " ya ha empezado o ha terminado");
        }
        if (buscarAsiento(jugador) != null) {
            throw ExcepcionJuego.conflicto("Ya estás en la partida " + id);
        }
        if (asientos.size() >= reglas.maxJugadores()) {
            throw ExcepcionJuego.conflicto("La partida " + id + " está completa (" + reglas.maxJugadores() + " jugadores)");
        }
        asientos.add(new Asiento(jugador, reglas.fichasIniciales()));
        LOG.info(() -> prefijo() + jugador + " se une (" + asientos.size() + "/" + reglas.maxJugadores() + ")");
        emitir(o -> o.jugadorUnido(this, jugador));
        emitirEstado();
    }

    /** El anfitrión empieza la partida: comienza la primera ronda de apuestas. */
    public synchronized void iniciar(String jugador) throws ExcepcionJuego {
        asientoDe(jugador);
        if (estado != EstadoPartida.ESPERANDO_JUGADORES) {
            throw ExcepcionJuego.conflicto("La partida " + id + " ya ha empezado");
        }
        if (!jugador.equalsIgnoreCase(anfitrion)) {
            throw ExcepcionJuego.prohibido("Solo el anfitrión (" + anfitrion + ") puede iniciar la partida");
        }
        fechaInicio = Fechas.ahora();
        LOG.info(() -> prefijo() + "comienza con " + asientos.size() + " jugador(es) y " + reglas.rondas() + " ronda(s)");
        emitir(o -> o.partidaIniciada(this));
        comenzarRonda();
        emitirEstado();
    }

    /** Apuesta de un jugador durante la fase de apuestas. */
    public synchronized void apostar(String jugador, int fichas) throws ExcepcionJuego {
        Asiento asiento = asientoDe(jugador);
        if (estado != EstadoPartida.APUESTAS) {
            throw ExcepcionJuego.conflicto("Ahora no se puede apostar (fase: " + estado.getDescripcion() + ")");
        }
        if (asiento.isHaApostado()) {
            throw ExcepcionJuego.conflicto("Ya has apostado en esta ronda");
        }
        if (!asiento.puedeApostar(reglas.apuestaMinima())) {
            throw ExcepcionJuego.prohibido("No te quedan fichas suficientes para la apuesta mínima");
        }
        int maximo = Math.min(reglas.apuestaMaxima(), asiento.getFichas());
        if (fichas < reglas.apuestaMinima() || fichas > maximo) {
            throw ExcepcionJuego.peticionIncorrecta(
                    "La apuesta debe estar entre " + reglas.apuestaMinima() + " y " + maximo + " fichas");
        }
        asiento.apostar(fichas);
        LOG.info(() -> prefijo() + asiento.getJugador() + " apuesta " + fichas);
        emitir(o -> o.apuestaRealizada(this, asiento.getJugador(), fichas));
        if (todosHanApostado()) {
            repartir();
        }
        emitirEstado();
    }

    /**
     * Jugada del jugador que tiene el turno. Es el método que valida las acciones:
     * fase correcta, turno del jugador y jugada permitida por las reglas.
     */
    public synchronized void jugar(String jugador, Accion accion) throws ExcepcionJuego {
        Asiento asiento = asientoDe(jugador);
        if (accion == null) {
            throw ExcepcionJuego.peticionIncorrecta("Jugada no válida. Usa PEDIR, PLANTARSE, DOBLAR o DIVIDIR");
        }
        if (estado != EstadoPartida.TURNO_JUGADORES) {
            throw ExcepcionJuego.conflicto("Ahora no se pueden hacer jugadas (fase: " + estado.getDescripcion() + ")");
        }
        Asiento enTurno = asientoEnTurno();
        if (asiento != enTurno) {
            throw ExcepcionJuego.prohibido("No es tu turno. Ahora juega "
                    + (enTurno == null ? "el crupier" : enTurno.getJugador()));
        }
        Mano mano = asiento.manoActual();
        if (accion == Accion.DOBLAR && !MotorJuego.puedeDoblar(mano, asiento.getFichas())) {
            throw ExcepcionJuego.peticionIncorrecta("Solo puedes doblar con tus dos primeras cartas y si te quedan "
                    + mano.getApuesta() + " fichas para igualar la apuesta");
        }
        if (accion == Accion.DIVIDIR && !MotorJuego.puedeDividir(asiento, mano)) {
            throw ExcepcionJuego.peticionIncorrecta("Solo puedes dividir dos cartas del mismo valor, una vez por ronda "
                    + "y si te quedan " + mano.getApuesta() + " fichas para la segunda mano");
        }
        aplicarJugada(asiento, accion);
        emitirEstado();
    }

    /**
     * El jugador deja la mesa (por decisión propia o porque se ha desconectado).
     * Antes de empezar simplemente se levanta; con la partida en marcha pierde lo
     * que tenga apostado y, si tenía el turno, el turno pasa al siguiente.
     */
    public synchronized void abandonar(String jugador, boolean desconexion) throws ExcepcionJuego {
        Asiento asiento = asientoDe(jugador);
        if (estado.terminada() || asiento.isAbandonado()) {
            return;
        }
        LOG.info(() -> prefijo() + jugador + (desconexion ? " se ha desconectado" : " abandona la partida"));

        if (estado == EstadoPartida.ESPERANDO_JUGADORES) {
            asientos.remove(asiento);
            emitir(o -> o.jugadorAbandona(this, asiento.getJugador(), desconexion));
            if (asientos.isEmpty()) {
                cancelarInterno("Todos los jugadores han salido de la sala");
                return;
            }
            if (asiento.getJugador().equalsIgnoreCase(anfitrion)) {
                anfitrion = asientos.get(0).getJugador();
                emitir(o -> o.aviso(this, anfitrion + " es ahora el anfitrión y puede iniciar la partida"));
            }
            emitirEstado();
            return;
        }

        boolean teniaElTurno = estado == EstadoPartida.TURNO_JUGADORES && asientoEnTurno() == asiento;
        asiento.abandonar();
        emitir(o -> o.jugadorAbandona(this, asiento.getJugador(), desconexion));

        if (asientos.stream().allMatch(Asiento::isAbandonado)) {
            finalizar();
        } else if (estado == EstadoPartida.APUESTAS && todosHanApostado()) {
            repartir();
        } else if (teniaElTurno) {
            continuarRonda(avanzarTurno());
        }
        emitirEstado();
    }

    /** Anula una partida que aún no ha empezado (DELETE /partidas/{id}). */
    public synchronized void cancelar(String motivo) throws ExcepcionJuego {
        if (estado != EstadoPartida.ESPERANDO_JUGADORES) {
            throw ExcepcionJuego.conflicto("Solo se pueden cancelar partidas que no han empezado (estado: "
                    + estado.getDescripcion() + ")");
        }
        cancelarInterno(motivo);
    }

    /** Detiene los temporizadores (al apagar el servidor). */
    public synchronized void detener() {
        cancelarTemporizador();
    }

    // =====================================================================
    // Desarrollo de la ronda (siempre con el monitor de la partida tomado)
    // =====================================================================

    /** Empieza una ronda nueva con su fase de apuestas, o termina la partida si ya no quedan rondas. */
    private void comenzarRonda() {
        if (ronda >= reglas.rondas() || ningunoPuedeApostar()) {
            finalizar();
            return;
        }
        ronda++;
        estado = EstadoPartida.APUESTAS;
        turno = -1;
        crupier = new Mano(0);
        cartaCrupierOculta = false;
        asientos.forEach(Asiento::prepararRonda);
        if (baraja.necesitaBarajar()) {
            baraja.barajar();
            emitir(o -> o.aviso(this, "El crupier baraja de nuevo el zapato (" + baraja.getMazos() + " mazos)"));
        }
        NuevaRondaDTO datos = new NuevaRondaDTO(ronda, reglas.rondas(), reglas.apuestaMinima(),
                reglas.apuestaMaxima(), reglas.segundosApuesta());
        LOG.info(() -> prefijo() + "ronda " + ronda + " de " + reglas.rondas() + ": apuestas");
        emitir(o -> o.nuevaRonda(this, datos));
        programar(reglas.segundosApuesta() * 1000L, this::tiempoApuestasAgotado);
    }

    /** Reparte dos cartas a cada jugador que ha apostado y dos al crupier (una tapada). */
    private void repartir() {
        cancelarTemporizador();
        estado = EstadoPartida.TURNO_JUGADORES;
        turno = -1;
        List<Asiento> enJuego = asientos.stream().filter(Asiento::juegaRonda).toList();
        // Orden de un casino: una carta a cada jugador, una al crupier, la segunda a cada jugador y la tapada del crupier
        enJuego.forEach(a -> a.manoActual().recibir(baraja.robar()));
        crupier.recibir(baraja.robar());
        enJuego.forEach(a -> a.manoActual().recibir(baraja.robar()));
        crupier.recibir(baraja.robar());
        cartaCrupierOculta = true;

        for (Asiento asiento : enJuego) {
            if (asiento.manoActual().esBlackjack()) {
                asiento.manoActual().terminar();       // con Blackjack no hace falta jugar
            }
        }
        LOG.info(() -> prefijo() + "cartas repartidas, el crupier muestra " + crupier.carta(0));
        emitir(o -> o.cartasRepartidas(this));

        if (crupier.esBlackjack()) {
            // El crupier mira su carta tapada: con Blackjack la ronda se resuelve sin que nadie juegue
            emitir(o -> o.aviso(this, "¡El crupier tiene Blackjack!"));
            jugarCrupier();
            return;
        }
        continuarRonda(avanzarTurno());
    }

    /** Aplica una jugada ya validada y pasa el turno si la mano ha terminado. */
    private void aplicarJugada(Asiento asiento, Accion accion) {
        Mano mano = asiento.manoActual();
        int numeroMano = asiento.numeroManoActual();
        List<Carta> nuevas = new ArrayList<>();
        switch (accion) {
            case PEDIR -> {
                Carta carta = baraja.robar();
                mano.recibir(carta);
                nuevas.add(carta);
                if (mano.valor() >= MotorJuego.VEINTIUNO) {
                    mano.terminar();                     // se ha pasado o tiene 21: no puede mejorar
                }
            }
            case PLANTARSE -> mano.terminar();
            case DOBLAR -> {
                asiento.retirarFichas(mano.getApuesta());
                mano.doblar();
                Carta carta = baraja.robar();
                mano.recibir(carta);
                nuevas.add(carta);
                mano.terminar();
            }
            case DIVIDIR -> nuevas.addAll(dividir(asiento, mano));
        }
        LOG.info(() -> prefijo() + asiento.getJugador() + " " + accion + " " + nuevas + " -> " + mano.valor()
                + (mano.sePasa() ? " (se pasa)" : ""));
        JugadaRealizadaDTO datos = new JugadaRealizadaDTO(asiento.getJugador(), accion, numeroMano, List.copyOf(nuevas),
                mano.getCartas(), mano.valor(), mano.sePasa(), mano.getApuesta());

        Asiento siguiente = mano.isTerminada() ? avanzarTurno() : asiento;
        String siguienteTurno = siguiente == null ? CRUPIER : siguiente.getJugador();
        emitir(o -> o.jugadaRealizada(this, datos, siguienteTurno));
        continuarRonda(siguiente);
    }

    /** Separa la pareja en dos manos con la misma apuesta y da una carta nueva a cada una. */
    private List<Carta> dividir(Asiento asiento, Mano mano) {
        asiento.retirarFichas(mano.getApuesta());
        Carta segunda = mano.quitarSegundaCarta();
        Mano nueva = new Mano(mano.getApuesta());
        nueva.marcarDividida();
        mano.marcarDividida();
        nueva.recibir(segunda);
        Carta paraPrimera = baraja.robar();
        Carta paraSegunda = baraja.robar();
        mano.recibir(paraPrimera);
        nueva.recibir(paraSegunda);
        asiento.agregarMano(nueva);
        if (segunda.rango() == Rango.AS) {
            mano.terminar();                             // Ases divididos: una sola carta por mano
            nueva.terminar();
        } else {
            if (mano.valor() == MotorJuego.VEINTIUNO) {
                mano.terminar();
            }
            if (nueva.valor() == MotorJuego.VEINTIUNO) {
                nueva.terminar();
            }
        }
        return List.of(paraPrimera, paraSegunda);
    }

    /**
     * Busca la siguiente mano que tiene que jugar: primero la otra mano del mismo
     * jugador (si dividió) y después los siguientes asientos.
     *
     * @return el asiento que tiene el turno o null si les toca al crupier
     */
    private Asiento avanzarTurno() {
        if (turno >= 0 && turno < asientos.size()) {
            Asiento actual = asientos.get(turno);
            if (actual.juegaRonda() && actual.siguienteManoPendiente()) {
                return actual;
            }
        }
        for (int i = turno + 1; i < asientos.size(); i++) {
            Asiento candidato = asientos.get(i);
            if (candidato.juegaRonda() && candidato.siguienteManoPendiente()) {
                turno = i;
                return candidato;
            }
        }
        turno = -1;
        return null;
    }

    private void continuarRonda(Asiento siguiente) {
        if (siguiente != null) {
            anunciarTurno(siguiente);
        } else {
            jugarCrupier();
        }
    }

    /** Comunica a quién le toca y arranca su cuenta atrás. */
    private void anunciarTurno(Asiento asiento) {
        Mano mano = asiento.manoActual();
        TurnoDTO datos = new TurnoDTO(asiento.getJugador(), asiento.numeroManoActual(), asiento.getManos().size(),
                mano.getCartas(), mano.valor(), MotorJuego.accionesPosibles(asiento, mano), reglas.segundosTurno(),
                crupier.carta(0));
        emitir(o -> o.turno(this, datos));
        programar(reglas.segundosTurno() * 1000L, this::tiempoTurnoAgotado);
    }

    /** El crupier destapa su carta y pide hasta llegar a 17. Después se resuelven las apuestas. */
    private void jugarCrupier() {
        cancelarTemporizador();
        turno = -1;
        cartaCrupierOculta = false;
        List<Carta> pedidas = new ArrayList<>();
        if (hayManosQueComparar()) {
            while (MotorJuego.crupierDebePedir(crupier)) {
                Carta carta = baraja.robar();
                crupier.recibir(carta);
                pedidas.add(carta);
            }
        }
        crupier.terminar();
        ManoDTO manoCrupier = crupier.aDTO(false);
        LOG.info(() -> prefijo() + "el crupier tiene " + crupier.getCartas() + " = " + crupier.valor());
        emitir(o -> o.turnoCrupier(this, manoCrupier, List.copyOf(pedidas)));
        resolverRonda();
    }

    /** Compara cada mano con la del crupier, paga las apuestas y guarda el resumen de la ronda. */
    private void resolverRonda() {
        List<ManoResueltaDTO> manos = new ArrayList<>();
        for (Asiento asiento : asientos) {
            if (!asiento.isHaApostado()) {
                continue;                                // no jugó esta ronda
            }
            int numero = 1;
            for (Mano mano : asiento.getManos()) {
                ResultadoMano res = asiento.isAbandonado() ? ResultadoMano.ABANDONO : MotorJuego.resolver(mano, crupier);
                int devolver = MotorJuego.fichasADevolver(res, mano.getApuesta());
                asiento.cobrar(devolver);
                int ganancia = devolver - mano.getApuesta();
                mano.resolver(res, ganancia);
                asiento.registrarResultado(res);
                manos.add(new ManoResueltaDTO(asiento.getJugador(), numero++, mano.getCartas(), mano.valor(),
                        mano.getApuesta(), res, ganancia));
            }
        }
        ResumenRondaDTO resumen = new ResumenRondaDTO(ronda, crupier.getCartas(), crupier.valor(), List.copyOf(manos));
        rondasJugadas.add(resumen);
        LOG.info(() -> prefijo() + "resultado ronda " + ronda + ": " + manos.stream()
                .map(m -> m.jugador() + " " + m.resultado() + " " + (m.ganancia() >= 0 ? "+" : "") + m.ganancia())
                .toList());
        emitir(o -> o.rondaResuelta(this, resumen));
        for (Asiento asiento : asientos) {
            if (asiento.isHaApostado() && asiento.sinFichas(reglas.apuestaMinima())) {
                emitir(o -> o.aviso(this, asiento.getJugador() + " se ha quedado sin fichas y ya no puede apostar"));
            }
        }
        cerrarRonda();
    }

    /** Tras resolver (o saltarse) una ronda: espera la pausa y empieza otra, o termina la partida. */
    private void cerrarRonda() {
        estado = EstadoPartida.FIN_RONDA;
        turno = -1;
        if (ronda >= reglas.rondas() || ningunoPuedeApostar()) {
            finalizar();
        } else {
            programar(reglas.pausaEntreRondasMs(), this::siguienteRonda);
        }
    }

    private void finalizar() {
        cancelarTemporizador();
        estado = EstadoPartida.FINALIZADA;
        turno = -1;
        fechaFin = Fechas.ahora();
        if (fechaInicio == null) {
            fechaInicio = fechaFin;
        }
        resultado = construirResultado();
        LOG.info(() -> prefijo() + "finalizada. Ganadores: "
                + (resultado.ganadores().isEmpty() ? "la banca" : resultado.ganadores()));
        emitir(o -> o.partidaFinalizada(this, resultado));
    }

    private void cancelarInterno(String motivo) {
        cancelarTemporizador();
        estado = EstadoPartida.CANCELADA;
        fechaFin = Fechas.ahora();
        LOG.info(() -> prefijo() + "cancelada: " + motivo);
        emitir(o -> o.partidaCancelada(this, motivo));
    }

    /**
     * Clasificación final: primero quienes terminan la partida, ordenados por fichas.
     * Gana quien acaba con más fichas (varios si empatan), pero solo si ha ganado a la
     * banca, es decir, si termina con más fichas de las que tenía al empezar.
     * Si nadie lo consigue, gana la banca y la lista de ganadores queda vacía.
     */
    private ResultadoPartidaDTO construirResultado() {
        List<Asiento> orden = new ArrayList<>(asientos);
        orden.sort(Comparator.comparing(Asiento::isAbandonado)
                .thenComparing(Asiento::getFichas, Comparator.reverseOrder()));
        int maximo = orden.stream().filter(a -> !a.isAbandonado()).mapToInt(Asiento::getFichas).max().orElse(0);
        List<String> ganadores = maximo <= reglas.fichasIniciales() ? List.of() : orden.stream()
                .filter(a -> !a.isAbandonado() && a.getFichas() == maximo)
                .map(Asiento::getJugador)
                .toList();
        List<ClasificacionDTO> clasificacion = new ArrayList<>();
        int posicion = 1;
        for (Asiento a : orden) {
            clasificacion.add(new ClasificacionDTO(posicion++, a.getJugador(), a.getFichasIniciales(), a.getFichas(),
                    a.getFichas() - a.getFichasIniciales(), a.getManosGanadas(), a.getManosPerdidas(),
                    a.getManosEmpatadas(), a.getBlackjacks(), a.isAbandonado()));
        }
        return new ResultadoPartidaDTO(id, nombre, anfitrion, fechaInicio, fechaFin, rondasJugadas.size(),
                reglas.rondas(), ganadores, List.copyOf(clasificacion), List.copyOf(rondasJugadas));
    }

    // =====================================================================
    // Temporizadores
    // =====================================================================

    /** Tiempo de apuestas agotado: quien no haya apostado se queda fuera de esta ronda. */
    private void tiempoApuestasAgotado() {
        if (estado != EstadoPartida.APUESTAS) {
            return;
        }
        List<String> sinApostar = asientos.stream()
                .filter(a -> !a.isHaApostado() && a.puedeApostar(reglas.apuestaMinima()))
                .map(Asiento::getJugador)
                .toList();
        if (!sinApostar.isEmpty()) {
            emitir(o -> o.aviso(this, "Tiempo de apuestas agotado. No juegan esta ronda: " + String.join(", ", sinApostar)));
        }
        if (asientos.stream().anyMatch(Asiento::juegaRonda)) {
            repartir();
        } else {
            emitir(o -> o.aviso(this, "Nadie ha apostado: la ronda " + ronda + " no se juega"));
            cerrarRonda();
        }
        emitirEstado();
    }

    /** Tiempo de turno agotado: la mano se planta automáticamente. */
    private void tiempoTurnoAgotado() {
        Asiento asiento = estado == EstadoPartida.TURNO_JUGADORES ? asientoEnTurno() : null;
        if (asiento == null) {
            return;
        }
        emitir(o -> o.aviso(this, asiento.getJugador() + " no ha jugado a tiempo y se planta automáticamente"));
        aplicarJugada(asiento, Accion.PLANTARSE);
        emitirEstado();
    }

    private void siguienteRonda() {
        if (estado != EstadoPartida.FIN_RONDA) {
            return;
        }
        comenzarRonda();
        emitirEstado();
    }

    /**
     * Programa una acción para dentro de un tiempo. Cada espera lleva un número:
     * si cuando salta la partida ya ha avanzado (otro número), la acción se descarta.
     * Así un aviso de "tiempo agotado" atrasado nunca planta a quien ya ha jugado.
     */
    private void programar(long retrasoMs, Runnable accion) {
        cancelarTemporizador();
        long espera = ++esperaActual;
        try {
            tareaProgramada = temporizador.schedule(() -> ejecutarProgramada(espera, accion),
                    retrasoMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            LOG.warning(prefijo() + "no se pudo programar el temporizador (servidor deteniéndose)");
        }
    }

    private void ejecutarProgramada(long espera, Runnable accion) {
        synchronized (this) {
            if (espera != esperaActual || estado.terminada()) {
                return;
            }
            tareaProgramada = null;
            try {
                accion.run();
            } catch (RuntimeException e) {
                LOG.log(Level.SEVERE, prefijo() + "error en una tarea programada", e);
            }
        }
    }

    private void cancelarTemporizador() {
        esperaActual++;
        if (tareaProgramada != null) {
            tareaProgramada.cancel(false);
            tareaProgramada = null;
        }
    }

    // =====================================================================
    // Utilidades internas
    // =====================================================================

    private boolean todosHanApostado() {
        boolean alguienJuega = asientos.stream().anyMatch(Asiento::juegaRonda);
        boolean faltaAlguien = asientos.stream()
                .anyMatch(a -> !a.isAbandonado() && !a.isHaApostado() && a.puedeApostar(reglas.apuestaMinima()));
        return alguienJuega && !faltaAlguien;
    }

    private boolean ningunoPuedeApostar() {
        return asientos.stream().noneMatch(a -> a.puedeApostar(reglas.apuestaMinima()));
    }

    /** Hay alguna mano viva (ni pasada ni con Blackjack) contra la que el crupier tenga que jugar. */
    private boolean hayManosQueComparar() {
        return asientos.stream()
                .filter(Asiento::juegaRonda)
                .flatMap(a -> a.getManos().stream())
                .anyMatch(m -> !m.sePasa() && !m.esBlackjack());
    }

    private Asiento asientoEnTurno() {
        return turno >= 0 && turno < asientos.size() ? asientos.get(turno) : null;
    }

    private Asiento buscarAsiento(String jugador) {
        for (Asiento asiento : asientos) {
            if (asiento.getJugador().equalsIgnoreCase(jugador)) {
                return asiento;
            }
        }
        return null;
    }

    private Asiento asientoDe(String jugador) throws ExcepcionJuego {
        Asiento asiento = buscarAsiento(jugador);
        if (asiento == null) {
            throw ExcepcionJuego.prohibido("No estás en la partida " + id);
        }
        return asiento;
    }

    private void emitir(Consumer<OyentePartida> evento) {
        for (OyentePartida oyente : oyentes) {
            try {
                evento.accept(oyente);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, prefijo() + "error en un oyente", e);
            }
        }
    }

    private void emitirEstado() {
        emitir(o -> o.estadoActualizado(this));
    }

    private String prefijo() {
        return "Partida " + id + ": ";
    }

    // =====================================================================
    // Consultas (también sincronizadas: devuelven una foto coherente)
    // =====================================================================

    /** Estado completo de la mesa tal y como lo ven los jugadores (sin la carta tapada del crupier). */
    public synchronized MesaDTO vista() {
        Asiento enTurno = estado == EstadoPartida.TURNO_JUGADORES ? asientoEnTurno() : null;
        List<Accion> acciones = enTurno == null ? List.of() : MotorJuego.accionesPosibles(enTurno, enTurno.manoActual());
        List<AsientoDTO> jugadores = asientos.stream()
                .map(a -> a.aDTO(a.getJugador().equalsIgnoreCase(anfitrion), reglas.apuestaMinima()))
                .toList();
        return new MesaDTO(id, nombre, estado, anfitrion, ronda, reglas.rondas(), reglas.maxJugadores(),
                reglas.fichasIniciales(), reglas.apuestaMinima(), reglas.apuestaMaxima(), reglas.segundosApuesta(),
                reglas.segundosTurno(), enTurno == null ? null : enTurno.getJugador(),
                enTurno == null ? 0 : enTurno.numeroManoActual(), acciones, crupier.aDTO(cartaCrupierOculta),
                jugadores);
    }

    public synchronized PartidaResumenDTO resumen() {
        List<String> ganadores = resultado == null ? List.of() : resultado.ganadores();
        return new PartidaResumenDTO(id, nombre, estado, anfitrion, todosLosJugadores(), reglas.maxJugadores(),
                ronda, reglas.rondas(), fechaCreacion, fechaFin, ganadores);
    }

    /** Jugadores que siguen en la mesa (los que deben recibir las notificaciones). */
    public synchronized List<String> jugadoresPresentes() {
        return asientos.stream().filter(a -> !a.isAbandonado()).map(Asiento::getJugador).toList();
    }

    /** Todos los jugadores que se han sentado, incluidos los que abandonaron. */
    public synchronized List<String> todosLosJugadores() {
        return asientos.stream().map(Asiento::getJugador).toList();
    }

    public synchronized EstadoPartida getEstado() {
        return estado;
    }

    public synchronized boolean tienePlazaLibre() {
        return estado == EstadoPartida.ESPERANDO_JUGADORES && asientos.size() < reglas.maxJugadores();
    }

    public synchronized int getRonda() {
        return ronda;
    }

    public synchronized String getAnfitrion() {
        return anfitrion;
    }

    public synchronized ResultadoPartidaDTO getResultado() {
        return resultado;
    }

    public int getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public ReglasPartida getReglas() {
        return reglas;
    }
}
