package es.psp.blackjack.comun.dto;

import java.util.List;

/**
 * Estadísticas globales de la plataforma (GET /estadisticas).
 *
 * @param manosGanadasBanca manos que perdieron los jugadores
 * @param ranking           mejores jugadores por partidas ganadas y balance de fichas
 */
public record EstadisticasDTO(int jugadoresRegistrados, int jugadoresConectados, int partidasEnEspera,
                              int partidasEnCurso, int partidasFinalizadas, int rondasJugadas,
                              int manosJugadas, int manosGanadasJugadores, int manosGanadasBanca,
                              int manosEmpatadas, int blackjacks, double porcentajeVictoriasBanca,
                              List<RankingDTO> ranking) {
}
