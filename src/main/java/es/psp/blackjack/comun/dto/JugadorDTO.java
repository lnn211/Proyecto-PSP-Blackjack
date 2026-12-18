package es.psp.blackjack.comun.dto;

/**
 * Información pública de un jugador registrado.
 *
 * @param email         correo parcialmente oculto (por privacidad), null si no tiene
 * @param conectado     tiene una conexión TCP abierta con el servidor de partidas
 * @param partidaActual partida en la que está sentado (null si ninguna)
 */
public record JugadorDTO(int id, String nombre, String email, String fechaRegistro, boolean conectado,
                         Integer partidaActual, EstadisticasJugadorDTO estadisticas) {
}
