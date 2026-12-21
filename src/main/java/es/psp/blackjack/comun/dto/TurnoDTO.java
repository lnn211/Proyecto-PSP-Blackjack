package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.Carta;

import java.util.List;

/**
 * Datos del mensaje TURNO.
 *
 * @param jugador      a quién le toca
 * @param numeroMano   mano que debe jugar (1 o 2 si dividió)
 * @param totalManos   manos que tiene en la ronda
 * @param cartas       cartas de esa mano
 * @param valor        puntos de esa mano
 * @param acciones     jugadas válidas en este momento
 * @param segundos     tiempo para decidir; al agotarse se planta automáticamente
 * @param cartaCrupier carta visible del crupier
 */
public record TurnoDTO(String jugador, int numeroMano, int totalManos, List<Carta> cartas, int valor,
                       List<Accion> acciones, int segundos, Carta cartaCrupier) {
}
