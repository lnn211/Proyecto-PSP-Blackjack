package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.Carta;

import java.util.List;

/**
 * Datos de JUGADA_ACEPTADA: qué jugada se aplicó y cómo queda la mano.
 *
 * @param numeroMano   mano sobre la que se jugó (1 o 2)
 * @param cartasNuevas cartas recibidas con la jugada (vacía al plantarse)
 * @param cartas       cartas de la mano tras la jugada
 * @param valor        puntos de la mano tras la jugada
 * @param pasada       la mano supera 21
 * @param apuesta      apuesta de la mano tras la jugada (cambia al doblar)
 */
public record JugadaRealizadaDTO(String jugador, Accion accion, int numeroMano, List<Carta> cartasNuevas,
                                 List<Carta> cartas, int valor, boolean pasada, int apuesta) {
}
