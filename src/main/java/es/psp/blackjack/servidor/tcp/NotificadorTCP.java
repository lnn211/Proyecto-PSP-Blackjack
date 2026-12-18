package es.psp.blackjack.servidor.tcp;

import es.psp.blackjack.comun.dto.ApuestaDTO;
import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.JugadaRealizadaDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.dto.NuevaRondaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.protocolo.Mensaje;
import es.psp.blackjack.comun.protocolo.TipoMensaje;
import es.psp.blackjack.servidor.juego.OyentePartida;
import es.psp.blackjack.servidor.juego.Partida;
import es.psp.blackjack.servidor.juego.ReglasPartida;

import java.util.List;

/**
 * Traduce los eventos de las partidas a mensajes JSON del protocolo y los envía
 * por TCP a los jugadores sentados en la mesa (notificaciones en tiempo real).
 * <p>
 * Se ejecuta dentro del bloqueo de la partida, pero no espera a la red: cada
 * envío solo se encola en la cola de salida del jugador (ver {@link ManejadorJugador}).
 * Como los eventos de una partida se producen de uno en uno, todos los jugadores
 * reciben los mensajes en el mismo orden.
 */
public class NotificadorTCP implements OyentePartida {

    private final GestorSesiones sesiones;

    public NotificadorTCP(GestorSesiones sesiones) {
        this.sesiones = sesiones;
    }

    @Override
    public void partidaCreada(Partida p) {
        ReglasPartida r = p.getReglas();
        sesiones.enviarA(p.getAnfitrion(), Mensaje.de(TipoMensaje.PARTIDA_CREADA)
                .conPartida(p.getId())
                .conJugador(p.getAnfitrion())
                .conMensaje("Partida " + p.getId() + " '" + p.getNombre() + "' creada (" + plural(r.rondas(), "ronda")
                        + ", " + plural(r.maxJugadores(), "plaza") + "). Eres el anfitrión: iníciala cuando estéis todos")
                .conDatos(p.vista()));
    }

    @Override
    public void jugadorUnido(Partida p, String jugador) {
        aLaMesa(p, Mensaje.de(TipoMensaje.JUGADOR_UNIDO)
                .conJugador(jugador)
                .conMensaje(jugador + " se ha unido a la partida (" + p.todosLosJugadores().size() + "/"
                        + p.getReglas().maxJugadores() + " jugadores)"));
    }

    @Override
    public void jugadorAbandona(Partida p, String jugador, boolean desconexion) {
        Mensaje mensaje = Mensaje.de(TipoMensaje.JUGADOR_ABANDONA)
                .conPartida(p.getId())
                .conJugador(jugador)
                .conMensaje(jugador + (desconexion ? " se ha desconectado" : " ha abandonado la partida"));
        sesiones.difundir(p.jugadoresPresentes(), mensaje);
        if (!desconexion) {
            sesiones.enviarA(jugador, mensaje);       // confirmación para quien se va (ya no está en la mesa)
        }
    }

    @Override
    public void partidaIniciada(Partida p) {
        ReglasPartida r = p.getReglas();
        aLaMesa(p, Mensaje.de(TipoMensaje.PARTIDA_INICIADA)
                .conMensaje("¡Empieza la partida! " + plural(r.rondas(), "ronda") + ", " + r.fichasIniciales()
                        + " fichas por jugador, apuestas de " + r.apuestaMinima() + " a " + r.apuestaMaxima()));
    }

    @Override
    public void nuevaRonda(Partida p, NuevaRondaDTO datos) {
        aLaMesa(p, Mensaje.de(TipoMensaje.NUEVA_RONDA)
                .conDatos(datos)
                .conMensaje("Ronda " + datos.ronda() + " de " + datos.rondasTotales() + ": haced vuestras apuestas ("
                        + datos.apuestaMinima() + "-" + datos.apuestaMaxima() + " fichas, " + datos.segundos() + " s)"));
    }

    @Override
    public void apuestaRealizada(Partida p, String jugador, int fichas) {
        aLaMesa(p, Mensaje.de(TipoMensaje.APUESTA_ACEPTADA)
                .conJugador(jugador)
                .conDatos(new ApuestaDTO(fichas))
                .conMensaje(jugador + " apuesta " + fichas + " fichas"));
    }

    @Override
    public void cartasRepartidas(Partida p) {
        MesaDTO mesa = p.vista();
        aLaMesa(p, Mensaje.de(TipoMensaje.CARTAS_REPARTIDAS)
                .conDatos(mesa)
                .conMensaje("Cartas repartidas. El crupier muestra " + mesa.crupier().cartas()));
    }

    @Override
    public void turno(Partida p, TurnoDTO datos) {
        aLaMesa(p, Mensaje.de(TipoMensaje.TURNO)
                .conJugador(datos.jugador())
                .conSiguienteTurno(datos.jugador())
                .conDatos(datos)
                .conMensaje("Turno de " + datos.jugador() + (datos.totalManos() > 1 ? " (mano " + datos.numeroMano() + ")" : "")
                        + ": " + datos.cartas() + " = " + datos.valor()));
    }

    @Override
    public void jugadaRealizada(Partida p, JugadaRealizadaDTO jugada, String siguienteTurno) {
        String texto = switch (jugada.accion()) {
            case PEDIR -> jugada.jugador() + " pide carta: " + jugada.cartasNuevas();
            case PLANTARSE -> jugada.jugador() + " se planta";
            case DOBLAR -> jugada.jugador() + " dobla la apuesta (" + jugada.apuesta() + ") y recibe " + jugada.cartasNuevas();
            case DIVIDIR -> jugada.jugador() + " divide la pareja y recibe " + jugada.cartasNuevas();
        };
        texto += " -> " + jugada.valor() + (jugada.pasada() ? " ¡Se pasa!" : "");
        aLaMesa(p, Mensaje.de(TipoMensaje.JUGADA_ACEPTADA)
                .conJugador(jugada.jugador())
                .conSiguienteTurno(siguienteTurno)
                .conDatos(jugada)
                .conMensaje(texto));
    }

    @Override
    public void turnoCrupier(Partida p, ManoDTO manoCrupier, List<Carta> cartasPedidas) {
        String texto = "El crupier descubre su carta: " + manoCrupier.cartas() + " = " + manoCrupier.valor()
                + (cartasPedidas.isEmpty() ? "" : " (ha pedido " + cartasPedidas + ")")
                + (manoCrupier.valor() > 21 ? " ¡Se pasa!" : "");
        aLaMesa(p, Mensaje.de(TipoMensaje.TURNO_CRUPIER).conDatos(manoCrupier).conMensaje(texto));
    }

    @Override
    public void rondaResuelta(Partida p, ResumenRondaDTO resumen) {
        aLaMesa(p, Mensaje.de(TipoMensaje.RESULTADO_RONDA)
                .conDatos(resumen)
                .conMensaje("Resultado de la ronda " + resumen.ronda() + " (crupier: " + resumen.valorCrupier() + ")"));
    }

    @Override
    public void partidaFinalizada(Partida p, ResultadoPartidaDTO resultado) {
        String texto;
        if (resultado.ganadores().isEmpty()) {
            texto = "Fin de la partida. Gana la banca";
        } else {
            ClasificacionDTO primero = resultado.clasificacion().get(0);
            texto = "Fin de la partida. Ganador: " + String.join(", ", resultado.ganadores()) + " con "
                    + primero.fichasFinales() + " fichas";
        }
        aLaMesa(p, Mensaje.de(TipoMensaje.FIN_PARTIDA).conDatos(resultado.sinRondas()).conMensaje(texto));
    }

    @Override
    public void partidaCancelada(Partida p, String motivo) {
        sesiones.difundir(p.todosLosJugadores(), Mensaje.de(TipoMensaje.PARTIDA_CANCELADA)
                .conPartida(p.getId())
                .conMensaje(motivo));
    }

    @Override
    public void aviso(Partida p, String texto) {
        aLaMesa(p, Mensaje.de(TipoMensaje.AVISO).conMensaje(texto));
    }

    @Override
    public void estadoActualizado(Partida p) {
        aLaMesa(p, Mensaje.de(TipoMensaje.ESTADO_PARTIDA).conDatos(p.vista()));
    }

    /** "1 ronda", "5 rondas". */
    private static String plural(int cantidad, String palabra) {
        return cantidad + " " + palabra + (cantidad == 1 ? "" : "s");
    }

    /** Envía el mensaje a todos los jugadores que siguen en la mesa. */
    private void aLaMesa(Partida p, Mensaje mensaje) {
        sesiones.difundir(p.jugadoresPresentes(), mensaje.conPartida(p.getId()));
    }
}
