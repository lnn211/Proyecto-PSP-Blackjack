package es.psp.blackjack.comun.dto;

import java.util.List;

/**
 * Resultado de una partida terminada. Es lo que se guarda en el historial.
 *
 * @param ganadores     jugadores con más fichas al final, si superan las fichas iniciales
 *                      (varios si empatan; vacío si nadie gana a la banca)
 * @param clasificacion jugadores ordenados por fichas finales (los que abandonan van al final)
 * @param rondas        detalle de cada ronda jugada
 */
public record ResultadoPartidaDTO(int id, String nombre, String anfitrion, String fechaInicio, String fechaFin,
                                  int rondasJugadas, int rondasPrevistas, List<String> ganadores,
                                  List<ClasificacionDTO> clasificacion, List<ResumenRondaDTO> rondas) {

    /** Copia sin el detalle de las rondas, para los listados. */
    public ResultadoPartidaDTO sinRondas() {
        return new ResultadoPartidaDTO(id, nombre, anfitrion, fechaInicio, fechaFin, rondasJugadas,
                rondasPrevistas, ganadores, clasificacion, List.of());
    }

    /** Indica si el jugador participó en la partida. */
    public boolean participa(String jugador) {
        return clasificacion.stream().anyMatch(c -> c.jugador().equalsIgnoreCase(jugador));
    }
}
