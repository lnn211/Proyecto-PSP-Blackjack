package es.psp.blackjack.servidor.http;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.comun.dto.RegistroJugadorDTO;
import es.psp.blackjack.servidor.gestion.GestorJugadores;
import es.psp.blackjack.servidor.gestion.GestorPartidas;
import es.psp.blackjack.servidor.gestion.Jugador;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Endpoints de jugadores.
 * <pre>
 * GET    /jugadores                  Consultar jugadores (?conectados=true solo los conectados)
 * POST   /jugadores                  Registrar un jugador        {"nombre":"ana","email":"ana@ejemplo.com"}
 * GET    /jugadores/{id}             Consultar un jugador (id numérico o nombre)
 * PUT    /jugadores/{id}             Cambiar el email            {"email":"nuevo@ejemplo.com"}
 * DELETE /jugadores/{id}             Dar de baja (409 si está conectado)
 * GET    /jugadores/{id}/historial   Partidas terminadas del jugador
 * </pre>
 */
public class ControladorJugadores extends ControladorBase {

    private final GestorJugadores gestorJugadores;
    private final GestorPartidas gestorPartidas;

    public ControladorJugadores(GestorJugadores gestorJugadores, GestorPartidas gestorPartidas) {
        this.gestorJugadores = gestorJugadores;
        this.gestorPartidas = gestorPartidas;
    }

    @Override
    protected Respuesta atender(Peticion p) throws Exception {
        List<String> s = p.segmentos();
        if (s.size() == 1) {
            return switch (p.metodo()) {
                case "GET" -> listar(p);
                case "POST" -> registrar(p);
                default -> throw metodoNoPermitido(p);
            };
        }
        if (s.size() == 2) {
            String id = p.segmento(1);
            return switch (p.metodo()) {
                case "GET" -> Respuesta.ok(dto(gestorJugadores.buscar(id)));
                case "PUT" -> actualizar(p, id);
                case "DELETE" -> Respuesta.ok(dto(gestorJugadores.eliminar(id)));
                default -> throw metodoNoPermitido(p);
            };
        }
        if (s.size() == 3 && s.get(2).equals("historial")) {
            if (!p.metodo().equals("GET")) {
                throw metodoNoPermitido(p);
            }
            Jugador jugador = gestorJugadores.buscar(p.segmento(1));
            return Respuesta.ok(gestorPartidas.historialDe(jugador.getNombre()).stream()
                    .map(r -> r.sinRondas())
                    .toList());
        }
        throw rutaNoEncontrada(p);
    }

    private Respuesta listar(Peticion p) {
        boolean soloConectados = Boolean.parseBoolean(p.parametros().getOrDefault("conectados", "false"));
        return Respuesta.ok(gestorJugadores.listar().stream()
                .filter(j -> !soloConectados || gestorJugadores.estaConectado(j.getNombre()))
                .map(this::dto)
                .toList());
    }

    /** POST /jugadores: 201 Created con la cabecera Location del jugador nuevo. */
    private Respuesta registrar(Peticion p) throws Exception {
        RegistroJugadorDTO datos = p.cuerpo(RegistroJugadorDTO.class);
        Jugador nuevo = gestorJugadores.registrar(datos.nombre(), datos.email());
        String location = "/jugadores/" + URLEncoder.encode(nuevo.getNombre(), StandardCharsets.UTF_8);
        return Respuesta.creado(dto(nuevo), location);
    }

    /** PUT /jugadores/{id}: solo se puede cambiar el email (el nombre identifica al jugador). */
    private Respuesta actualizar(Peticion p, String id) throws Exception {
        RegistroJugadorDTO datos = p.cuerpo(RegistroJugadorDTO.class);
        Jugador jugador = gestorJugadores.buscar(id);
        if (datos.nombre() != null && !datos.nombre().equalsIgnoreCase(jugador.getNombre())) {
            throw ExcepcionJuego.peticionIncorrecta("No se puede cambiar el nombre de un jugador");
        }
        return Respuesta.ok(dto(gestorJugadores.actualizarEmail(id, datos.email())));
    }

    private JugadorDTO dto(Jugador j) {
        return j.aDTO(gestorJugadores.estaConectado(j.getNombre()),
                gestorPartidas.idPartidaDe(j.getNombre()).orElse(null));
    }
}
