package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.EstadoPartida;

import java.util.List;

/** Datos resumidos de una partida para los listados (GET /partidas). */
public record PartidaResumenDTO(int id, String nombre, EstadoPartida estado, String anfitrion,
                                List<String> jugadores, int maxJugadores, int ronda, int rondasTotales,
                                String fechaCreacion, String fechaFin, List<String> ganadores) {
}
