package es.psp.blackjack.comun.dto;

/** Posición de un jugador en la clasificación general. */
public record RankingDTO(int posicion, String jugador, int partidasJugadas, int partidasGanadas,
                         int balanceFichas) {
}
