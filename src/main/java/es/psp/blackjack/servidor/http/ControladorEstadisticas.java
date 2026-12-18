package es.psp.blackjack.servidor.http;

import es.psp.blackjack.servidor.gestion.GestorPartidas;

/**
 * GET /estadisticas: jugadores registrados y conectados, partidas, manos ganadas
 * por los jugadores y por la banca, blackjacks y clasificación general.
 */
public class ControladorEstadisticas extends ControladorBase {

    private final GestorPartidas gestorPartidas;

    public ControladorEstadisticas(GestorPartidas gestorPartidas) {
        this.gestorPartidas = gestorPartidas;
    }

    @Override
    protected Respuesta atender(Peticion p) throws Exception {
        if (p.segmentos().size() != 1) {
            throw rutaNoEncontrada(p);
        }
        if (!p.metodo().equals("GET")) {
            throw metodoNoPermitido(p);
        }
        return Respuesta.ok(gestorPartidas.estadisticas());
    }
}
