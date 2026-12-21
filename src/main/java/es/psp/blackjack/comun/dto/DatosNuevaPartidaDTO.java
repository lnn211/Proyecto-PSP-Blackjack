package es.psp.blackjack.comun.dto;

/**
 * Datos de CREAR_PARTIDA. Los campos nulos toman el valor por defecto del servidor.
 *
 * @param nombre       nombre de la mesa
 * @param rondas       número de rondas de la partida
 * @param maxJugadores plazas de la mesa
 */
public record DatosNuevaPartidaDTO(String nombre, Integer rondas, Integer maxJugadores) {
}
