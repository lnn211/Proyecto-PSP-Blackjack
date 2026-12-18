package es.psp.blackjack.comun.modelo;

/** Situación de una mano mientras se juega la ronda. */
public enum EstadoMano {
    /** El jugador todavía puede pedir cartas. */
    EN_JUEGO,
    /** El jugador se ha plantado (o ha doblado y ya recibió su carta). */
    PLANTADA,
    /** La mano supera 21 puntos y pierde. */
    PASADA,
    /** As + carta de 10 con las dos primeras cartas. */
    BLACKJACK
}
