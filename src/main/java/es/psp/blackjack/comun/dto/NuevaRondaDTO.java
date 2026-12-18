package es.psp.blackjack.comun.dto;

/** Datos de NUEVA_RONDA: comienza la fase de apuestas. */
public record NuevaRondaDTO(int ronda, int rondasTotales, int apuestaMinima, int apuestaMaxima, int segundos) {
}
