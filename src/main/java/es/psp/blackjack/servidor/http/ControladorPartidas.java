package es.psp.blackjack.servidor.http;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.PartidaDetalleDTO;
import es.psp.blackjack.comun.dto.PartidaResumenDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.modelo.EstadoPartida;
import es.psp.blackjack.servidor.gestion.GestorPartidas;
import es.psp.blackjack.servidor.juego.Partida;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Endpoints de partidas.
 * <pre>
 * GET    /partidas               Todas las partidas (?estado=ESPERANDO_JUGADORES|APUESTAS|...|FINALIZADA)
 * GET    /partidas/disponibles   Partidas en espera con plazas libres
 * GET    /partidas/activas       Partidas que se están jugando
 * GET    /partidas/{id}          Detalle: estado de la mesa o resultado si ha terminado
 * DELETE /partidas/{id}          Cancelar una partida que aún no ha empezado (409 si ya empezó)
 * </pre>
 * La vista de la mesa es la misma que reciben los jugadores por TCP: la carta
 * tapada del crupier tampoco se puede ver por HTTP.
 */
public class ControladorPartidas extends ControladorBase {

    private final GestorPartidas gestorPartidas;

    public ControladorPartidas(GestorPartidas gestorPartidas) {
        this.gestorPartidas = gestorPartidas;
    }

    @Override
    protected Respuesta atender(Peticion p) throws Exception {
        List<String> s = p.segmentos();
        if (s.size() == 1) {
            if (!p.metodo().equals("GET")) {
                throw metodoNoPermitido(p);
            }
            return Respuesta.ok(listar(p.parametros().get("estado")));
        }
        if (s.size() == 2 && (s.get(1).equals("disponibles") || s.get(1).equals("activas"))) {
            if (!p.metodo().equals("GET")) {
                throw metodoNoPermitido(p);
            }
            List<Partida> partidas = s.get(1).equals("disponibles")
                    ? gestorPartidas.partidasDisponibles() : gestorPartidas.partidasActivas();
            return Respuesta.ok(partidas.stream().map(Partida::resumen).toList());
        }
        if (s.size() == 2) {
            int id = entero(p.segmento(1), "id de partida");
            return switch (p.metodo()) {
                case "GET" -> Respuesta.ok(detalle(id));
                case "DELETE" -> {
                    Optional<Partida> partida = gestorPartidas.buscarEnJuego(id);
                    gestorPartidas.cancelar(id);         // 404 si no existe, 409 si ya ha empezado
                    yield Respuesta.ok(partida.map(Partida::resumen).orElse(null));
                }
                default -> throw metodoNoPermitido(p);
            };
        }
        throw rutaNoEncontrada(p);
    }

    /** Partidas en juego y terminadas, filtradas por estado si se indica. */
    private List<PartidaResumenDTO> listar(String filtroEstado) throws ExcepcionJuego {
        EstadoPartida estado = null;
        if (filtroEstado != null && !filtroEstado.isBlank()) {
            try {
                estado = EstadoPartida.valueOf(filtroEstado.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw ExcepcionJuego.peticionIncorrecta("Estado desconocido: " + filtroEstado);
            }
        }
        List<PartidaResumenDTO> todas = new ArrayList<>();
        gestorPartidas.partidasEnJuego().forEach(partida -> todas.add(partida.resumen()));
        gestorPartidas.historial().forEach(r -> todas.add(resumenDeTerminada(r)));
        EstadoPartida filtro = estado;
        return todas.stream()
                .filter(r -> filtro == null || r.estado() == filtro)
                .sorted((a, b) -> Integer.compare(a.id(), b.id()))
                .toList();
    }

    private PartidaDetalleDTO detalle(int id) throws ExcepcionJuego {
        Optional<Partida> enJuego = gestorPartidas.buscarEnJuego(id);
        if (enJuego.isPresent()) {
            Partida partida = enJuego.get();
            ResultadoPartidaDTO resultado = partida.getResultado();
            return new PartidaDetalleDTO(partida.resumen(), resultado == null ? partida.vista() : null, resultado);
        }
        ResultadoPartidaDTO resultado = gestorPartidas.buscarResultado(id)
                .orElseThrow(() -> ExcepcionJuego.noEncontrado("No existe la partida " + id));
        return new PartidaDetalleDTO(resumenDeTerminada(resultado), null, resultado);
    }

    private static PartidaResumenDTO resumenDeTerminada(ResultadoPartidaDTO r) {
        List<String> jugadores = r.clasificacion().stream().map(c -> c.jugador()).toList();
        return new PartidaResumenDTO(r.id(), r.nombre(), EstadoPartida.FINALIZADA, r.anfitrion(), jugadores,
                jugadores.size(), r.rondasJugadas(), r.rondasPrevistas(), r.fechaInicio(), r.fechaFin(), r.ganadores());
    }
}
