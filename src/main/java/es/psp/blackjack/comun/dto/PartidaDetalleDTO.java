package es.psp.blackjack.comun.dto;

/**
 * Detalle de una partida (GET /partidas/{id}).
 *
 * @param resumen   datos generales
 * @param mesa      estado de la mesa si la partida no ha terminado (null si terminó)
 * @param resultado resultado completo si la partida ha terminado (null si no)
 */
public record PartidaDetalleDTO(PartidaResumenDTO resumen, MesaDTO mesa, ResultadoPartidaDTO resultado) {
}
