package es.psp.blackjack.servidor.http;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.servidor.gestion.GestorPartidas;

import java.util.List;

/**
 * Historial de partidas terminadas (ampliación).
 * <pre>
 * GET /historial        Resultados de las partidas terminadas, de la más reciente a la más antigua
 *                       (?limite=N para las N últimas)
 * GET /historial/{id}   Resultado completo de una partida, con el detalle de cada ronda y mano
 * </pre>
 */
public class ControladorHistorial extends ControladorBase {

    private final GestorPartidas gestorPartidas;

    public ControladorHistorial(GestorPartidas gestorPartidas) {
        this.gestorPartidas = gestorPartidas;
    }

    @Override
    protected Respuesta atender(Peticion p) throws Exception {
        if (!p.metodo().equals("GET")) {
            throw metodoNoPermitido(p);
        }
        if (p.segmentos().size() == 1) {
            List<ResultadoPartidaDTO> historial = gestorPartidas.historial();
            String limite = p.parametros().get("limite");
            if (limite != null) {
                int n = entero(limite, "límite");
                if (n < 1) {
                    throw ExcepcionJuego.peticionIncorrecta("El límite debe ser mayor que 0");
                }
                historial = historial.stream().limit(n).toList();
            }
            return Respuesta.ok(historial.stream().map(ResultadoPartidaDTO::sinRondas).toList());
        }
        if (p.segmentos().size() == 2) {
            int id = entero(p.segmento(1), "id de partida");
            return Respuesta.ok(gestorPartidas.buscarResultado(id).orElseThrow(() -> ExcepcionJuego.noEncontrado(
                    "No hay ninguna partida terminada con id " + id)));
        }
        throw rutaNoEncontrada(p);
    }
}
