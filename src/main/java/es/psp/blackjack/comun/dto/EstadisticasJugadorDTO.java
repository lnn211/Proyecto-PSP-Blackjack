package es.psp.blackjack.comun.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Estadísticas acumuladas de un jugador en todas sus partidas.
 *
 * @param balanceFichas suma de lo ganado o perdido en todas las partidas
 */
public record EstadisticasJugadorDTO(int partidasJugadas, int partidasGanadas, int partidasAbandonadas,
                                     int manosJugadas, int manosGanadas, int manosPerdidas,
                                     int manosEmpatadas, int blackjacks, int balanceFichas) {

    /** Estadísticas de un jugador nuevo. */
    public static EstadisticasJugadorDTO vacias() {
        return new EstadisticasJugadorDTO(0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Porcentaje de manos ganadas; se incluye en el JSON como "porcentajeVictorias". */
    @JsonProperty("porcentajeVictorias")
    public double porcentajeVictorias() {
        return manosJugadas == 0 ? 0 : Math.round(manosGanadas * 1000.0 / manosJugadas) / 10.0;
    }
}
