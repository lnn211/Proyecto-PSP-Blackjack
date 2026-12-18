package es.psp.blackjack.servidor.juego;

/**
 * Reglas configurables de una mesa. Los valores por defecto se leen de
 * servidor.properties; al crear una partida el jugador puede elegir el número de
 * rondas y de plazas dentro de los límites del servidor.
 *
 * @param maxJugadores       plazas de la mesa
 * @param rondas             rondas que dura la partida
 * @param fichasIniciales    fichas virtuales con las que empieza cada jugador
 * @param apuestaMinima      apuesta mínima por ronda
 * @param apuestaMaxima      apuesta máxima por ronda
 * @param mazos              barajas de 52 cartas que forman el zapato
 * @param segundosApuesta    tiempo para apostar; quien no apueste no juega la ronda
 * @param segundosTurno      tiempo para decidir una jugada; al agotarse se planta
 * @param pausaEntreRondasMs pausa para ver los resultados antes de la siguiente ronda
 */
public record ReglasPartida(int maxJugadores, int rondas, int fichasIniciales, int apuestaMinima,
                            int apuestaMaxima, int mazos, int segundosApuesta, int segundosTurno,
                            long pausaEntreRondasMs) {

    public ReglasPartida {
        exigir(maxJugadores >= 1, "El número de jugadores debe ser al menos 1");
        exigir(rondas >= 1, "El número de rondas debe ser al menos 1");
        exigir(apuestaMinima >= 1, "La apuesta mínima debe ser al menos 1");
        exigir(fichasIniciales >= apuestaMinima, "Las fichas iniciales deben cubrir la apuesta mínima");
        exigir(apuestaMaxima >= apuestaMinima, "La apuesta máxima no puede ser menor que la mínima");
        exigir(mazos >= 1 && mazos <= 8, "El zapato debe tener entre 1 y 8 mazos");
        exigir(segundosApuesta >= 1 && segundosTurno >= 1, "Los tiempos de apuesta y turno deben ser positivos");
        exigir(pausaEntreRondasMs >= 0, "La pausa entre rondas no puede ser negativa");
    }

    /** Copia de estas reglas con otro número de rondas y de plazas. */
    public ReglasPartida conMesa(int nuevasRondas, int nuevoMaxJugadores) {
        return new ReglasPartida(nuevoMaxJugadores, nuevasRondas, fichasIniciales, apuestaMinima, apuestaMaxima,
                mazos, segundosApuesta, segundosTurno, pausaEntreRondasMs);
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new IllegalArgumentException(mensaje);
        }
    }
}
