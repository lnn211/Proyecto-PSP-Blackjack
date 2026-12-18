package es.psp.blackjack.servidor.persistencia;

import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;

/**
 * Datos de un jugador tal y como se guardan (fila de la tabla "jugadores").
 * Al ser un record inmutable se puede pasar a la capa de persistencia sin
 * compartir el objeto Jugador, que cambia mientras se juega.
 */
public record RegistroJugador(int id, String nombre, String email, String fechaRegistro,
                              EstadisticasJugadorDTO estadisticas) {
}
