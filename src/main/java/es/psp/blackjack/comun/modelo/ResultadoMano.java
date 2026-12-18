package es.psp.blackjack.comun.modelo;

/** Resultado de una mano del jugador frente a la del crupier. */
public enum ResultadoMano {
    /** Gana a la banca: cobra 1 a 1. */
    GANA,
    /** Pierde la apuesta. */
    PIERDE,
    /** Empate con la banca: recupera la apuesta. */
    EMPATE,
    /** Blackjack natural (As + carta de 10 con las dos primeras cartas): cobra 3 a 2. */
    BLACKJACK,
    /** El jugador abandonó la partida con la apuesta en la mesa: la pierde. */
    ABANDONO;

    /** Indica si la mano cuenta como ganada en las estadísticas. */
    public boolean esVictoria() {
        return this == GANA || this == BLACKJACK;
    }

    /** Indica si la mano cuenta como perdida en las estadísticas. */
    public boolean esDerrota() {
        return this == PIERDE || this == ABANDONO;
    }
}
