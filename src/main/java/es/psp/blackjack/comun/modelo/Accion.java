package es.psp.blackjack.comun.modelo;

/** Jugadas que puede hacer un jugador durante su turno. */
public enum Accion {
    /** Recibir una carta más. */
    PEDIR("Pedir carta"),
    /** No recibir más cartas en esta mano. */
    PLANTARSE("Plantarse"),
    /** Doblar la apuesta (solo con las dos primeras cartas): recibe una carta y se planta. */
    DOBLAR("Doblar apuesta"),
    /** Separar dos cartas del mismo valor en dos manos, cada una con la apuesta inicial. */
    DIVIDIR("Dividir pareja");

    private final String descripcion;

    Accion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }
}
