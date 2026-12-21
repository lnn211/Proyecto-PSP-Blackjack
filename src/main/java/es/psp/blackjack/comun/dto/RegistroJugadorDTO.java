package es.psp.blackjack.comun.dto;

/**
 * Cuerpo de POST /jugadores (nombre y email) y de PUT /jugadores/{id} (solo email).
 * El email es opcional: solo se usa para enviar el resultado de las partidas.
 */
public record RegistroJugadorDTO(String nombre, String email) {
}
