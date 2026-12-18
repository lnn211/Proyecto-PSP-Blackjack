package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Un jugador sentado en una mesa: sus fichas, sus manos de la ronda actual y
 * sus estadísticas dentro de la partida. Solo se modifica desde {@link Partida}.
 */
public class Asiento {

    private final String jugador;
    private final int fichasIniciales;
    private int fichas;
    private final List<Mano> manos = new ArrayList<>();
    private int indiceMano;
    private boolean haApostado;
    private boolean abandonado;

    private int manosGanadas;
    private int manosPerdidas;
    private int manosEmpatadas;
    private int blackjacks;

    Asiento(String jugador, int fichasIniciales) {
        this.jugador = jugador;
        this.fichasIniciales = fichasIniciales;
        this.fichas = fichasIniciales;
    }

    // ------------------------------------------------------------------
    // Cambios durante la partida
    // ------------------------------------------------------------------

    /** Limpia las manos de la ronda anterior. */
    void prepararRonda() {
        manos.clear();
        indiceMano = 0;
        haApostado = false;
    }

    /** Pone la apuesta en la mesa: las fichas salen del montón del jugador. */
    void apostar(int cantidad) {
        retirarFichas(cantidad);
        manos.add(new Mano(cantidad));
        haApostado = true;
    }

    void retirarFichas(int cantidad) {
        if (cantidad > fichas) {
            throw new IllegalStateException(jugador + " no tiene " + cantidad + " fichas");
        }
        fichas -= cantidad;
    }

    void cobrar(int cantidad) {
        fichas += cantidad;
    }

    void agregarMano(Mano mano) {
        manos.add(mano);
    }

    void abandonar() {
        abandonado = true;
    }

    /**
     * Avanza hasta la siguiente mano que aún no ha terminado (tras dividir hay dos).
     *
     * @return true si queda alguna mano por jugar
     */
    boolean siguienteManoPendiente() {
        while (indiceMano < manos.size() && manos.get(indiceMano).isTerminada()) {
            indiceMano++;
        }
        return indiceMano < manos.size();
    }

    void registrarResultado(ResultadoMano resultado) {
        switch (resultado) {
            case GANA -> manosGanadas++;
            case BLACKJACK -> {
                manosGanadas++;
                blackjacks++;
            }
            case EMPATE -> manosEmpatadas++;
            case PIERDE, ABANDONO -> manosPerdidas++;
        }
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    /** Participa en la ronda actual: ha apostado y sigue en la mesa. */
    public boolean juegaRonda() {
        return haApostado && !abandonado;
    }

    /** Puede apostar en una ronda nueva: sigue en la mesa y le llegan las fichas. */
    public boolean puedeApostar(int apuestaMinima) {
        return !abandonado && fichas >= apuestaMinima;
    }

    /** No le quedan fichas (contando las que tiene apostadas en la ronda) para seguir jugando. */
    public boolean sinFichas(int apuestaMinima) {
        int apostadoSinResolver = manos.stream()
                .filter(m -> m.getResultado() == null)
                .mapToInt(Mano::getApuesta)
                .sum();
        return !abandonado && fichas + apostadoSinResolver < apuestaMinima;
    }

    /** Mano que se está jugando ahora (null si no tiene). */
    public Mano manoActual() {
        return indiceMano < manos.size() ? manos.get(indiceMano) : null;
    }

    /** Número (empezando en 1) de la mano que se está jugando. */
    public int numeroManoActual() {
        return indiceMano + 1;
    }

    public List<Mano> getManos() {
        return Collections.unmodifiableList(manos);
    }

    public String getJugador() {
        return jugador;
    }

    public int getFichasIniciales() {
        return fichasIniciales;
    }

    public int getFichas() {
        return fichas;
    }

    public boolean isHaApostado() {
        return haApostado;
    }

    public boolean isAbandonado() {
        return abandonado;
    }

    public int getManosGanadas() {
        return manosGanadas;
    }

    public int getManosPerdidas() {
        return manosPerdidas;
    }

    public int getManosEmpatadas() {
        return manosEmpatadas;
    }

    public int getBlackjacks() {
        return blackjacks;
    }

    AsientoDTO aDTO(boolean esAnfitrion, int apuestaMinima) {
        return new AsientoDTO(jugador, fichas, esAnfitrion, haApostado, abandonado, sinFichas(apuestaMinima),
                manos.stream().map(m -> m.aDTO(false)).toList());
    }
}
