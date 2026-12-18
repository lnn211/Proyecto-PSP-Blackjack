package es.psp.blackjack.comun.dto;

/** Cuerpo JSON de las respuestas HTTP de error: {"codigo":404,"error":"Not Found","mensaje":"..."}. */
public record ErrorDTO(int codigo, String error, String mensaje) {
}
