package es.psp.blackjack.comun.dto;

import java.util.List;

/**
 * Vista de un jugador sentado en una mesa.
 *
 * @param jugador    nombre del jugador
 * @param fichas     fichas disponibles (sin contar las apostadas en la ronda)
 * @param anfitrion  es quien creó la partida y puede iniciarla
 * @param haApostado ya ha hecho su apuesta en la ronda actual
 * @param abandonado abandonó la partida o se desconectó
 * @param sinFichas  no le quedan fichas para la apuesta mínima: ya no juega
 * @param manos      manos de la ronda actual (dos si ha dividido)
 */
public record AsientoDTO(String jugador, int fichas, boolean anfitrion, boolean haApostado,
                         boolean abandonado, boolean sinFichas, List<ManoDTO> manos) {
}
