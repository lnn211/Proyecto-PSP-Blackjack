package es.psp.blackjack.servidor.juego;

import es.psp.blackjack.comun.dto.JugadaRealizadaDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.NuevaRondaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.modelo.Carta;

import java.util.List;

/**
 * Eventos que produce una {@link Partida}.
 * <p>
 * Así la lógica del juego no sabe nada de sockets ni de JSON: quien quiera
 * enterarse de lo que pasa (el notificador TCP, el gestor de partidas, el
 * servicio de correo) implementa esta interfaz y se registra en la partida.
 * Todos los métodos tienen una implementación vacía por defecto, de modo que
 * cada oyente solo sobrescribe los que le interesan.
 * <p>
 * Importante: la partida llama a estos métodos mientras tiene su bloqueo, así
 * que las implementaciones deben ser rápidas y no bloquearse (por ejemplo,
 * encolar el envío en vez de escribir directamente en un socket lento).
 */
public interface OyentePartida {

    default void partidaCreada(Partida partida) {
    }

    default void jugadorUnido(Partida partida, String jugador) {
    }

    default void jugadorAbandona(Partida partida, String jugador, boolean desconexion) {
    }

    default void partidaIniciada(Partida partida) {
    }

    default void nuevaRonda(Partida partida, NuevaRondaDTO datos) {
    }

    default void apuestaRealizada(Partida partida, String jugador, int fichas) {
    }

    default void cartasRepartidas(Partida partida) {
    }

    default void turno(Partida partida, TurnoDTO datos) {
    }

    default void jugadaRealizada(Partida partida, JugadaRealizadaDTO jugada, String siguienteTurno) {
    }

    default void turnoCrupier(Partida partida, ManoDTO manoCrupier, List<Carta> cartasPedidas) {
    }

    default void rondaResuelta(Partida partida, ResumenRondaDTO resumen) {
    }

    default void partidaFinalizada(Partida partida, ResultadoPartidaDTO resultado) {
    }

    default void partidaCancelada(Partida partida, String motivo) {
    }

    default void aviso(Partida partida, String texto) {
    }

    /** Se llama al final de cada operación, cuando el estado de la mesa ha cambiado. */
    default void estadoActualizado(Partida partida) {
    }
}
