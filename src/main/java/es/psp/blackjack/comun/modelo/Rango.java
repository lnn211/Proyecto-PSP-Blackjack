package es.psp.blackjack.comun.modelo;

/**
 * Valor de una carta. Las figuras (J, Q, K) valen 10 y el As vale 1;
 * el cálculo de la mano decide si el As cuenta como 11 (ver MotorJuego).
 */
public enum Rango {
    AS("A", 1),
    DOS("2", 2),
    TRES("3", 3),
    CUATRO("4", 4),
    CINCO("5", 5),
    SEIS("6", 6),
    SIETE("7", 7),
    OCHO("8", 8),
    NUEVE("9", 9),
    DIEZ("10", 10),
    JOTA("J", 10),
    REINA("Q", 10),
    REY("K", 10);

    private final String simbolo;
    private final int valor;

    Rango(String simbolo, int valor) {
        this.simbolo = simbolo;
        this.valor = valor;
    }

    public String getSimbolo() {
        return simbolo;
    }

    /** Valor en puntos (el As devuelve 1). */
    public int getValor() {
        return valor;
    }
}
