package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Accion;

/** Datos del mensaje JUGADA que envía el cliente: {"accion":"PEDIR"}. */
public record JugadaDTO(Accion accion) {
}
