package es.psp.blackjack.comun.protocolo;

/**
 * Tipos de mensaje del protocolo TCP del juego.
 * <p>
 * Cada mensaje es un objeto JSON en una sola línea terminada en salto de línea
 * (así se delimitan los mensajes dentro del flujo de bytes de TCP).
 */
public enum TipoMensaje {

    // ---------------------------------------------------------------
    // Cliente -> Servidor
    // ---------------------------------------------------------------

    /** {"tipo":"IDENTIFICAR","jugador":"ana"} — primer mensaje de la conexión. */
    IDENTIFICAR,
    /** {"tipo":"CREAR_PARTIDA","jugador":"ana","datos":{"nombre":"Mesa 1","rondas":5,"maxJugadores":4}} */
    CREAR_PARTIDA,
    /** {"tipo":"UNIR_PARTIDA","jugador":"ana","partida":3} */
    UNIR_PARTIDA,
    /** {"tipo":"INICIAR_PARTIDA","jugador":"ana","partida":3} — solo el anfitrión. */
    INICIAR_PARTIDA,
    /** {"tipo":"APOSTAR","jugador":"ana","partida":3,"datos":{"fichas":100}} */
    APOSTAR,
    /** {"tipo":"JUGADA","jugador":"ana","partida":3,"datos":{"accion":"PEDIR"}} */
    JUGADA,
    /** {"tipo":"ABANDONAR_PARTIDA","jugador":"ana","partida":3} */
    ABANDONAR_PARTIDA,
    /** {"tipo":"DESCONECTAR","jugador":"ana"} — cierre ordenado de la conexión. */
    DESCONECTAR,

    // ---------------------------------------------------------------
    // Servidor -> Cliente
    // ---------------------------------------------------------------

    /** Respuesta a IDENTIFICAR cuando el jugador se ha identificado bien. */
    IDENTIFICADO,
    /** Respuesta a CREAR_PARTIDA (datos: estado de la mesa). */
    PARTIDA_CREADA,
    /** Un jugador (o tú mismo) se ha unido a la partida. */
    JUGADOR_UNIDO,
    /** El anfitrión ha iniciado la partida. */
    PARTIDA_INICIADA,
    /** Empieza una ronda: fase de apuestas (datos: ronda, límites y segundos). */
    NUEVA_RONDA,
    /** Un jugador ha apostado (datos: fichas). */
    APUESTA_ACEPTADA,
    /** Se han repartido las cartas (datos: estado de la mesa). */
    CARTAS_REPARTIDAS,
    /** Le toca jugar a un jugador (datos: mano, acciones posibles y segundos). */
    TURNO,
    /** El servidor ha validado y aplicado una jugada (incluye siguienteTurno). */
    JUGADA_ACEPTADA,
    /** El crupier destapa su carta y juega su mano. */
    TURNO_CRUPIER,
    /** Resultado de todas las manos de la ronda. */
    RESULTADO_RONDA,
    /** La partida ha terminado (datos: clasificación final). */
    FIN_PARTIDA,
    /** La partida se ha anulado antes de empezar. */
    PARTIDA_CANCELADA,
    /** Un jugador ha abandonado la partida o se ha desconectado. */
    JUGADOR_ABANDONA,
    /** Estado completo de la mesa (se envía tras cada cambio). */
    ESTADO_PARTIDA,
    /** Información general (avisos de tiempo agotado, cambio de anfitrión...). */
    AVISO,
    /** Error al procesar la petición: {"tipo":"ERROR","codigo":403,"mensaje":"No es tu turno"} */
    ERROR
}
