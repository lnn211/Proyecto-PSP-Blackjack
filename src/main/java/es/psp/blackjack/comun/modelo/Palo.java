package es.psp.blackjack.comun.modelo;

/** Palos de la baraja francesa que se usa en el Blackjack. */
public enum Palo {
    PICAS("♠", "P", false),
    CORAZONES("♥", "C", true),
    DIAMANTES("♦", "D", true),
    TREBOLES("♣", "T", false);

    private final String simbolo;
    private final String letra;
    private final boolean rojo;

    Palo(String simbolo, String letra, boolean rojo) {
        this.simbolo = simbolo;
        this.letra = letra;
        this.rojo = rojo;
    }

    /** Símbolo Unicode del palo (♠ ♥ ♦ ♣). */
    public String getSimbolo() {
        return simbolo;
    }

    /** Letra para consolas que no muestran los símbolos (P, C, D, T). */
    public String getLetra() {
        return letra;
    }

    public boolean esRojo() {
        return rojo;
    }
}
