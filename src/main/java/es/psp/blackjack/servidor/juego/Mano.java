package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.EstadoMano;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.util.ArrayList;
import java.util.List;

/**
 * Mano de cartas de un jugador (con su apuesta) o del crupier.
 * <p>
 * Los métodos que la modifican son de paquete: solo {@link Partida} y
 * {@link Asiento} pueden cambiarla, siempre dentro del bloqueo de la partida.
 */
public class Mano {

    private final List<Carta> cartas = new ArrayList<>();
    private int apuesta;
    private boolean doblada;
    private boolean dividida;
    private boolean terminada;
    private ResultadoMano resultado;
    private int ganancia;

    public Mano(int apuesta) {
        this.apuesta = apuesta;
    }

    // ------------------------------------------------------------------
    // Cambios (solo desde el paquete del juego)
    // ------------------------------------------------------------------

    void recibir(Carta carta) {
        cartas.add(carta);
    }

    /** Quita la segunda carta para formar una nueva mano al dividir. */
    Carta quitarSegundaCarta() {
        return cartas.remove(1);
    }

    void doblar() {
        apuesta *= 2;
        doblada = true;
    }

    void marcarDividida() {
        dividida = true;
    }

    /** La mano ya no puede recibir más cartas (plantada, pasada, doblada o 21). */
    void terminar() {
        terminada = true;
    }

    void resolver(ResultadoMano resultado, int ganancia) {
        this.resultado = resultado;
        this.ganancia = ganancia;
        this.terminada = true;
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    public int valor() {
        return MotorJuego.valor(cartas);
    }

    public boolean esBlanda() {
        return MotorJuego.esBlanda(cartas);
    }

    public boolean esBlackjack() {
        return MotorJuego.esBlackjack(this);
    }

    public boolean sePasa() {
        return valor() > MotorJuego.VEINTIUNO;
    }

    public EstadoMano estado() {
        if (sePasa()) {
            return EstadoMano.PASADA;
        }
        if (esBlackjack()) {
            return EstadoMano.BLACKJACK;
        }
        return terminada ? EstadoMano.PLANTADA : EstadoMano.EN_JUEGO;
    }

    /** Copia inmutable de las cartas. */
    public List<Carta> getCartas() {
        return List.copyOf(cartas);
    }

    public int numCartas() {
        return cartas.size();
    }

    public Carta carta(int indice) {
        return cartas.get(indice);
    }

    public int getApuesta() {
        return apuesta;
    }

    public boolean isDoblada() {
        return doblada;
    }

    public boolean isDividida() {
        return dividida;
    }

    public boolean isTerminada() {
        return terminada;
    }

    public ResultadoMano getResultado() {
        return resultado;
    }

    public int getGanancia() {
        return ganancia;
    }

    /**
     * Vista de la mano para enviar a los clientes.
     *
     * @param ocultarSegunda si es true solo se muestra la primera carta (la carta tapada del crupier)
     */
    public ManoDTO aDTO(boolean ocultarSegunda) {
        if (ocultarSegunda && cartas.size() >= 2) {
            List<Carta> visibles = List.of(cartas.get(0));
            return new ManoDTO(visibles, cartas.size() - 1, MotorJuego.valor(visibles), MotorJuego.esBlanda(visibles),
                    apuesta, doblada, dividida, EstadoMano.EN_JUEGO, null, 0);
        }
        return new ManoDTO(getCartas(), 0, valor(), esBlanda(), apuesta, doblada, dividida, estado(),
                resultado, ganancia);
    }
}
