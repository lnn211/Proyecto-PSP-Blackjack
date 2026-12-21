package es.psp.blackjack.comun.dto;

import es.psp.blackjack.comun.modelo.Carta;

import java.util.List;

/** Resultado de una ronda: la mano final del crupier y cómo terminó cada mano de los jugadores. */
public record ResumenRondaDTO(int ronda, List<Carta> cartasCrupier, int valorCrupier,
                              List<ManoResueltaDTO> manos) {
}
