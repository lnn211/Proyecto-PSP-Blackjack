package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.EstadoPartida;

import java.util.List;

/**
 * Estado completo de una mesa tal y como lo puede ver cualquier jugador.
 * La carta oculta del crupier nunca se incluye hasta que le toca jugar.
 *
 * @param turnoDe          jugador que tiene el turno (null si no es la fase de turnos)
 * @param manoEnJuego      número de mano (1 o 2) que está jugando quien tiene el turno
 * @param accionesPosibles jugadas válidas para quien tiene el turno
 */
public record MesaDTO(int id, String nombre, EstadoPartida estado, String anfitrion, int ronda,
                      int rondasTotales, int maxJugadores, int fichasIniciales, int apuestaMinima,
                      int apuestaMaxima, int segundosApuesta, int segundosTurno, String turnoDe,
                      int manoEnJuego, List<Accion> accionesPosibles, ManoDTO crupier,
                      List<AsientoDTO> jugadores) {

    /** Busca el asiento de un jugador (sin distinguir mayúsculas). Devuelve null si no está. */
    public AsientoDTO asientoDe(String jugador) {
        if (jugador == null || jugadores == null) {
            return null;
        }
        return jugadores.stream()
                .filter(a -> a.jugador().equalsIgnoreCase(jugador))
                .findFirst()
                .orElse(null);
    }
}
