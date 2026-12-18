package es.psp.blackjack.servidor.http;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GET / devuelve la lista de endpoints de la API (documentación rápida).
 * Cualquier otra ruta que no sea de otro controlador responde 404.
 */
public class ControladorRaiz extends ControladorBase {

    private static final List<String> ENDPOINTS = List.of(
            "GET    /jugadores                 Consultar jugadores (?conectados=true)",
            "POST   /jugadores                 Registrar un jugador {\"nombre\":\"ana\",\"email\":\"ana@ejemplo.com\"}",
            "GET    /jugadores/{id}            Consultar un jugador (id o nombre)",
            "PUT    /jugadores/{id}            Cambiar el email {\"email\":\"...\"}",
            "DELETE /jugadores/{id}            Eliminar un jugador desconectado",
            "GET    /jugadores/{id}/historial  Partidas terminadas del jugador",
            "GET    /partidas                  Consultar partidas (?estado=...)",
            "GET    /partidas/disponibles      Partidas con plazas libres",
            "GET    /partidas/activas          Partidas que se están jugando",
            "GET    /partidas/{id}             Consultar una partida",
            "DELETE /partidas/{id}             Cancelar una partida que no ha empezado",
            "GET    /estadisticas              Consultar estadísticas",
            "GET    /historial                 Historial de resultados (?limite=N)",
            "GET    /historial/{id}            Resultado completo de una partida terminada");

    @Override
    protected Respuesta atender(Peticion p) throws Exception {
        if (!p.segmentos().isEmpty()) {
            throw rutaNoEncontrada(p);
        }
        if (!p.metodo().equals("GET")) {
            throw metodoNoPermitido(p);
        }
        Map<String, Object> indice = new LinkedHashMap<>();
        indice.put("servicio", "Blackjack Online - API HTTP de la plataforma");
        indice.put("endpoints", ENDPOINTS);
        return Respuesta.ok(indice);
    }
}
