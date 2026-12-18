package es.psp.blackjack.comun.modelo;

/**
 * Estados por los que pasa una partida (mesa de Blackjack).
 *
 * <pre>
 * ESPERANDO_JUGADORES --iniciar--> APUESTAS --todos apuestan--> TURNO_JUGADORES
 *        |                            ^                              |
 *        | (se van todos / DELETE)    |  siguiente ronda             | juega el crupier
 *        v                            |                              v
 *    CANCELADA                     FIN_RONDA <-------- se resuelven las apuestas
 *                                     |
 *                                     +-- última ronda o sin jugadores --> FINALIZADA
 * </pre>
 */
public enum EstadoPartida {
    /** Esperando jugadores en la sala; el anfitrión puede iniciarla. */
    ESPERANDO_JUGADORES("Esperando jugadores"),
    /** Fase de apuestas de una ronda. */
    APUESTAS("Apuestas"),
    /** Los jugadores juegan sus manos por turnos. */
    TURNO_JUGADORES("Turno de los jugadores"),
    /** Ronda resuelta; en unos segundos empieza la siguiente. */
    FIN_RONDA("Fin de ronda"),
    /** Partida terminada con resultado. */
    FINALIZADA("Finalizada"),
    /** Partida anulada antes de empezar. */
    CANCELADA("Cancelada");

    private final String descripcion;

    EstadoPartida(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }

    /** La partida se está jugando (ya empezó y no ha terminado). */
    public boolean enCurso() {
        return this == APUESTAS || this == TURNO_JUGADORES || this == FIN_RONDA;
    }

    /** La partida ya no admite cambios. */
    public boolean terminada() {
        return this == FINALIZADA || this == CANCELADA;
    }
}
