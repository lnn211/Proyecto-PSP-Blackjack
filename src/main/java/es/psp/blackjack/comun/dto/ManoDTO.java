package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.EstadoMano;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.util.List;

/**
 * Vista de una mano (de un jugador o del crupier).
 *
 * @param cartas        cartas visibles
 * @param cartasOcultas cartas boca abajo (la segunda del crupier hasta que juega)
 * @param valor         puntos de las cartas visibles
 * @param blanda        hay un As contando como 11
 * @param apuesta       fichas apostadas en esta mano (0 en el crupier)
 * @param doblada       el jugador dobló la apuesta
 * @param dividida      la mano procede de dividir una pareja
 * @param estado        situación de la mano en la ronda
 * @param resultado     resultado tras resolver la ronda (null mientras se juega)
 * @param ganancia      fichas ganadas (positivo) o perdidas (negativo) al resolver
 */
public record ManoDTO(List<Carta> cartas, int cartasOcultas, int valor, boolean blanda, int apuesta,
                      boolean doblada, boolean dividida, EstadoMano estado, ResultadoMano resultado,
                      int ganancia) {
}
