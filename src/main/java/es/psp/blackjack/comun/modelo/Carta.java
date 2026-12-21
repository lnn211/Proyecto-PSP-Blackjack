package es.psp.blackjack.comun.modelo;

import java.util.Objects;

/**
 * Carta de la baraja. Es inmutable, así que se puede compartir entre hilos sin
 * sincronización. En JSON se representa como {@code {"rango":"AS","palo":"PICAS"}}.
 */
public record Carta(Rango rango, Palo palo) {

    public Carta {
        Objects.requireNonNull(rango, "rango");
        Objects.requireNonNull(palo, "palo");
    }

    /** Texto corto de la carta: "A♠", "10♥"... o "A-P", "10-C" si {@code ascii} es true. */
    public String texto(boolean ascii) {
        return ascii ? rango.getSimbolo() + "-" + palo.getLetra() : rango.getSimbolo() + palo.getSimbolo();
    }

    @Override
    public String toString() {
        return texto(false);
    }
}
