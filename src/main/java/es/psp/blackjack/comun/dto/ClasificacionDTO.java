package es.psp.blackjack.comun.dto;

/**
 * Posición de un jugador al terminar la partida.
 *
 * @param balance  fichasFinales - fichasIniciales
 * @param abandono el jugador no terminó la partida
 */
public record ClasificacionDTO(int posicion, String jugador, int fichasIniciales, int fichasFinales,
                               int balance, int manosGanadas, int manosPerdidas, int manosEmpatadas,
                               int blackjacks, boolean abandono) {
}
