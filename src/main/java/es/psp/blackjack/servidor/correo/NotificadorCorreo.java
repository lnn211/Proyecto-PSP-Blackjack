package es.psp.blackjack.servidor.correo;

import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.Jugador;
import es.psp.blackjack.servidor.juego.OyentePartida;
import es.psp.blackjack.servidor.juego.Partida;

/**
 * Al terminar una partida envía el resultado por correo a cada jugador que
 * registró un email. El envío real lo hace {@link ServicioCorreo} en su propio
 * hilo, así que este oyente vuelve enseguida y no retiene el bloqueo de la partida.
 */
public class NotificadorCorreo implements OyentePartida {

    private final ServicioCorreo correo;
    private final GestorJugadores gestorJugadores;

    public NotificadorCorreo(ServicioCorreo correo, GestorJugadores gestorJugadores) {
        this.correo = correo;
        this.gestorJugadores = gestorJugadores;
    }

    @Override
    public void partidaFinalizada(Partida partida, ResultadoPartidaDTO resultado) {
        for (ClasificacionDTO fila : resultado.clasificacion()) {
            gestorJugadores.porNombre(fila.jugador())
                    .map(Jugador::getEmail)
                    .filter(email -> email != null && !email.isBlank())
                    .ifPresent(email -> correo.enviarEnSegundoPlano(email, asunto(resultado), cuerpo(resultado, fila)));
        }
    }

    static String asunto(ResultadoPartidaDTO r) {
        return "Blackjack Online - Resultado de la partida " + r.id() + " (" + r.nombre() + ")";
    }

    static String cuerpo(ResultadoPartidaDTO r, ClasificacionDTO tuya) {
        StringBuilder texto = new StringBuilder();
        texto.append("Hola ").append(tuya.jugador()).append(",\n\n")
                .append("Ha terminado la partida ").append(r.id()).append(" \"").append(r.nombre()).append("\".\n")
                .append("Inicio: ").append(r.fechaInicio()).append("   Fin: ").append(r.fechaFin()).append('\n')
                .append("Rondas jugadas: ").append(r.rondasJugadas()).append(" de ").append(r.rondasPrevistas())
                .append("\n\n")
                .append("TU RESULTADO\n")
                .append("  Posición: ").append(tuya.posicion()).append(tuya.abandono() ? " (abandonaste)" : "")
                .append('\n')
                .append("  Fichas: ").append(tuya.fichasIniciales()).append(" -> ").append(tuya.fichasFinales())
                .append(" (").append(tuya.balance() >= 0 ? "+" : "").append(tuya.balance()).append(")\n")
                .append("  Manos ganadas/perdidas/empatadas: ").append(tuya.manosGanadas()).append('/')
                .append(tuya.manosPerdidas()).append('/').append(tuya.manosEmpatadas())
                .append("   Blackjacks: ").append(tuya.blackjacks()).append("\n\n")
                .append("CLASIFICACIÓN\n");
        for (ClasificacionDTO c : r.clasificacion()) {
            texto.append(String.format("  %d. %-20s %6d fichas%s%n", c.posicion(), c.jugador(), c.fichasFinales(),
                    c.abandono() ? "  (abandono)" : ""));
        }
        texto.append('\n').append(r.ganadores().isEmpty()
                ? "Esta vez ha ganado la banca."
                : "Ganador(es): " + String.join(", ", r.ganadores())).append("\n\n")
                .append("Las fichas son virtuales: no se juega con dinero real.\n")
                .append("-- Blackjack Online (proyecto PSP)\n");
        return texto.toString();
    }
}
