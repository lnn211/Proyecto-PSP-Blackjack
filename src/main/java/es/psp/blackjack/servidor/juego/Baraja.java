package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.Palo;
import es.psp.blackjack.comun.modelo.Rango;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Zapato del crupier: uno o varios mazos de 52 cartas mezclados.
 * <p>
 * No está sincronizada porque solo la usa su {@link Partida}, siempre dentro de
 * sus métodos sincronizados. Se mezcla con {@link SecureRandom} para que el
 * orden de las cartas no se pueda predecir.
 */
public class Baraja {

    /** Cuando quedan menos de este porcentaje de cartas se vuelve a barajar (la "carta de corte"). */
    private static final double PROPORCION_CORTE = 0.25;

    private final int mazos;
    private final Random aleatorio;
    private final Deque<Carta> cartas = new ArrayDeque<>();

    public Baraja(int mazos) {
        this(mazos, new SecureRandom());
    }

    public Baraja(int mazos, Random aleatorio) {
        this.mazos = mazos;
        this.aleatorio = aleatorio;
        barajar();
    }

    /** Recoge todas las cartas de los mazos y las mezcla. */
    public final void barajar() {
        List<Carta> todas = new ArrayList<>(totalCartas());
        for (int m = 0; m < mazos; m++) {
            for (Palo palo : Palo.values()) {
                for (Rango rango : Rango.values()) {
                    todas.add(new Carta(rango, palo));
                }
            }
        }
        Collections.shuffle(todas, aleatorio);
        cartas.clear();
        cartas.addAll(todas);
    }

    /** Saca la carta de arriba. Si el zapato se vacía (no debería, por la carta de corte) se baraja. */
    public Carta robar() {
        if (cartas.isEmpty()) {
            barajar();
        }
        return cartas.pop();
    }

    /** Indica si se ha llegado a la carta de corte y conviene barajar antes de la siguiente ronda. */
    public boolean necesitaBarajar() {
        return cartas.size() < totalCartas() * PROPORCION_CORTE;
    }

    public int restantes() {
        return cartas.size();
    }

    public int getMazos() {
        return mazos;
    }

    public final int totalCartas() {
        return mazos * Palo.values().length * Rango.values().length;
    }
}
