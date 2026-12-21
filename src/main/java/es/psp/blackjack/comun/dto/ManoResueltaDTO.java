package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.util.List;

/**
 * Resultado de una mano al final de la ronda.
 *
 * @param ganancia fichas ganadas (positivo), 0 si empata, negativo si pierde
 */
public record ManoResueltaDTO(String jugador, int numeroMano, List<Carta> cartas, int valor, int apuesta,
                              ResultadoMano resultado, int ganancia) {
}
