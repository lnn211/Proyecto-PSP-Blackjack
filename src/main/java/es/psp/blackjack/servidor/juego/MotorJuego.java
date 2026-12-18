package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.Rango;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.util.ArrayList;
import java.util.List;

/**
 * Reglas del Blackjack. Solo contiene funciones puras (sin estado), por eso
 * se pueden llamar desde cualquier hilo y son fáciles de probar.
 *
 * <ul>
 *   <li>Las cartas del 2 al 10 valen su número; J, Q y K valen 10.</li>
 *   <li>El As vale 11, salvo que así la mano se pase de 21: entonces vale 1.</li>
 *   <li>Blackjack: As + carta de 10 con las dos primeras cartas. Paga 3 a 2.</li>
 *   <li>El crupier pide con 16 o menos y se planta con 17 o más.</li>
 *   <li>Doblar: solo con dos cartas; se dobla la apuesta, se recibe una carta y se planta.</li>
 *   <li>Dividir: dos cartas del mismo valor, una vez por ronda. Los Ases divididos reciben
 *       una sola carta cada uno, y un 21 tras dividir no es Blackjack.</li>
 * </ul>
 */
public final class MotorJuego {

    public static final int VEINTIUNO = 21;
    public static final int CRUPIER_SE_PLANTA_CON = 17;

    private MotorJuego() {
    }

    /** Calcula los puntos de unas cartas contando un As como 11 si no hace pasarse de 21. */
    public static int valor(List<Carta> cartas) {
        int total = valorDuro(cartas);
        return tieneAs(cartas) && total + 10 <= VEINTIUNO ? total + 10 : total;
    }

    /** Una mano es "blanda" cuando tiene un As que está contando como 11. */
    public static boolean esBlanda(List<Carta> cartas) {
        return tieneAs(cartas) && valorDuro(cartas) + 10 <= VEINTIUNO;
    }

    /** Blackjack natural: 21 con las dos primeras cartas y sin haber dividido. */
    public static boolean esBlackjack(Mano mano) {
        return !mano.isDividida() && mano.numCartas() == 2 && mano.valor() == VEINTIUNO;
    }

    /** Se puede doblar con las dos primeras cartas si quedan fichas para igualar la apuesta. */
    public static boolean puedeDoblar(Mano mano, int fichasDisponibles) {
        return !mano.isTerminada() && mano.numCartas() == 2 && fichasDisponibles >= mano.getApuesta();
    }

    /** Se puede dividir una pareja del mismo valor, una sola vez por ronda, con fichas para la segunda mano. */
    public static boolean puedeDividir(Asiento asiento, Mano mano) {
        return !mano.isTerminada()
                && asiento.getManos().size() == 1
                && mano.numCartas() == 2
                && mano.carta(0).rango().getValor() == mano.carta(1).rango().getValor()
                && asiento.getFichas() >= mano.getApuesta();
    }

    /** Jugadas válidas para la mano que tiene el turno. */
    public static List<Accion> accionesPosibles(Asiento asiento, Mano mano) {
        if (mano == null || mano.isTerminada()) {
            return List.of();
        }
        List<Accion> acciones = new ArrayList<>(List.of(Accion.PEDIR, Accion.PLANTARSE));
        if (puedeDoblar(mano, asiento.getFichas())) {
            acciones.add(Accion.DOBLAR);
        }
        if (puedeDividir(asiento, mano)) {
            acciones.add(Accion.DIVIDIR);
        }
        return List.copyOf(acciones);
    }

    /** El crupier no decide: pide carta mientras tenga menos de 17 puntos. */
    public static boolean crupierDebePedir(Mano crupier) {
        return crupier.valor() < CRUPIER_SE_PLANTA_CON;
    }

    /** Compara una mano del jugador con la del crupier. */
    public static ResultadoMano resolver(Mano jugador, Mano crupier) {
        if (jugador.sePasa()) {
            return ResultadoMano.PIERDE;            // quien se pasa pierde aunque el crupier también se pase
        }
        boolean blackjackJugador = jugador.esBlackjack();
        boolean blackjackCrupier = crupier.esBlackjack();
        if (blackjackJugador && blackjackCrupier) {
            return ResultadoMano.EMPATE;
        }
        if (blackjackJugador) {
            return ResultadoMano.BLACKJACK;
        }
        if (blackjackCrupier) {
            return ResultadoMano.PIERDE;
        }
        if (crupier.sePasa()) {
            return ResultadoMano.GANA;
        }
        int puntosJugador = jugador.valor();
        int puntosCrupier = crupier.valor();
        if (puntosJugador > puntosCrupier) {
            return ResultadoMano.GANA;
        }
        if (puntosJugador < puntosCrupier) {
            return ResultadoMano.PIERDE;
        }
        return ResultadoMano.EMPATE;
    }

    /**
     * Fichas que recibe el jugador al resolver la mano (incluye la apuesta devuelta).
     * Blackjack paga 3:2, ganar paga 1:1 y el empate devuelve la apuesta.
     */
    public static int fichasADevolver(ResultadoMano resultado, int apuesta) {
        return switch (resultado) {
            case BLACKJACK -> apuesta + apuesta * 3 / 2;
            case GANA -> apuesta * 2;
            case EMPATE -> apuesta;
            case PIERDE, ABANDONO -> 0;
        };
    }

    private static int valorDuro(List<Carta> cartas) {
        int total = 0;
        for (Carta carta : cartas) {
            total += carta.rango().getValor();
        }
        return total;
    }

    private static boolean tieneAs(List<Carta> cartas) {
        for (Carta carta : cartas) {
            if (carta.rango() == Rango.AS) {
                return true;
            }
        }
        return false;
    }
}
