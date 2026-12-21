package es.psp.blackjack.cliente.red;

import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ErrorDTO;
import es.psp.blackjack.comun.dto.EstadisticasDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.comun.dto.PartidaDetalleDTO;
import es.psp.blackjack.comun.dto.PartidaResumenDTO;
import es.psp.blackjack.comun.dto.RegistroJugadorDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * Cliente de la API HTTP de la plataforma con {@link HttpClient} (java.net.http).
 * <p>
 * Cada método hace una petición, comprueba el código de respuesta y convierte el
 * JSON en objetos. Si el servidor responde con un error (4xx/5xx) se lanza una
 * {@link ExcepcionJuego} con ese código y el mensaje que envió el servidor.
 */
public class ClienteHTTP {

    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final String base;
    private volatile Consumer<String> traza;

    public ClienteHTTP(String host, int puerto) {
        this.base = "http://" + host + ":" + puerto;
    }

    // ------------------------------------------------------------------
    // Jugadores
    // ------------------------------------------------------------------

    /** POST /jugadores */
    public JugadorDTO registrarJugador(String nombre, String email) throws ExcepcionJuego {
        HttpRequest peticion = peticion("/jugadores")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        GestorJSON.aJson(new RegistroJugadorDTO(nombre, email)), StandardCharsets.UTF_8))
                .build();
        return objeto(ejecutar(peticion), JugadorDTO.class);
    }

    /** GET /jugadores (o /jugadores?conectados=true) */
    public List<JugadorDTO> jugadores(boolean soloConectados) throws ExcepcionJuego {
        return lista(ejecutar(peticion("/jugadores" + (soloConectados ? "?conectados=true" : "")).GET().build()),
                JugadorDTO.class);
    }

    /** GET /jugadores/{id} */
    public JugadorDTO jugador(String idONombre) throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/jugadores/" + codificar(idONombre)).GET().build()), JugadorDTO.class);
    }

    /** PUT /jugadores/{id} (un email vacío lo borra) */
    public JugadorDTO actualizarEmail(String idONombre, String email) throws ExcepcionJuego {
        HttpRequest peticion = peticion("/jugadores/" + codificar(idONombre))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(
                        GestorJSON.aJson(new RegistroJugadorDTO(null, email)), StandardCharsets.UTF_8))
                .build();
        return objeto(ejecutar(peticion), JugadorDTO.class);
    }

    /** DELETE /jugadores/{id} */
    public JugadorDTO eliminarJugador(String idONombre) throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/jugadores/" + codificar(idONombre)).DELETE().build()), JugadorDTO.class);
    }

    /** GET /jugadores/{id}/historial */
    public List<ResultadoPartidaDTO> historialDe(String idONombre) throws ExcepcionJuego {
        return lista(ejecutar(peticion("/jugadores/" + codificar(idONombre) + "/historial").GET().build()),
                ResultadoPartidaDTO.class);
    }

    // ------------------------------------------------------------------
    // Partidas, estadísticas e historial
    // ------------------------------------------------------------------

    /**
     * GET /partidas, /partidas/disponibles o /partidas/activas.
     *
     * @param filtro null (todas), "disponibles" o "activas"
     */
    public List<PartidaResumenDTO> partidas(String filtro) throws ExcepcionJuego {
        String ruta = filtro == null || filtro.isBlank() ? "/partidas" : "/partidas/" + codificar(filtro);
        return lista(ejecutar(peticion(ruta).GET().build()), PartidaResumenDTO.class);
    }

    /** GET /partidas?estado=... */
    public List<PartidaResumenDTO> partidasEnEstado(String estado) throws ExcepcionJuego {
        return lista(ejecutar(peticion("/partidas?estado=" + codificar(estado)).GET().build()),
                PartidaResumenDTO.class);
    }

    /** GET /partidas/{id} */
    public PartidaDetalleDTO partida(int id) throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/partidas/" + id).GET().build()), PartidaDetalleDTO.class);
    }

    /** DELETE /partidas/{id} */
    public PartidaResumenDTO cancelarPartida(int id) throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/partidas/" + id).DELETE().build()), PartidaResumenDTO.class);
    }

    /** GET /estadisticas */
    public EstadisticasDTO estadisticas() throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/estadisticas").GET().build()), EstadisticasDTO.class);
    }

    /** GET /historial (o /historial?limite=N) */
    public List<ResultadoPartidaDTO> historial(Integer limite) throws ExcepcionJuego {
        String ruta = "/historial" + (limite == null ? "" : "?limite=" + limite);
        return lista(ejecutar(peticion(ruta).GET().build()), ResultadoPartidaDTO.class);
    }

    /** GET /historial/{id} */
    public ResultadoPartidaDTO resultado(int id) throws ExcepcionJuego {
        return objeto(ejecutar(peticion("/historial/" + id).GET().build()), ResultadoPartidaDTO.class);
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    /** Activa (o desactiva con null) la traza de las peticiones: "GET /jugadores -> 200". */
    public void setTraza(Consumer<String> traza) {
        this.traza = traza;
    }

    public String getBase() {
        return base;
    }

    private HttpRequest.Builder peticion(String ruta) {
        return HttpRequest.newBuilder(URI.create(base + ruta))
                .timeout(TIEMPO_MAXIMO)
                .header("Accept", "application/json");
    }

    /** Envía la petición; los fallos de red se convierten en un error 503. */
    private HttpResponse<String> ejecutar(HttpRequest peticion) throws ExcepcionJuego {
        try {
            HttpResponse<String> respuesta = http.send(peticion,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Consumer<String> t = traza;
            if (t != null) {
                t.accept(peticion.method() + " " + peticion.uri() + " -> " + respuesta.statusCode());
            }
            if (respuesta.statusCode() >= 400) {
                throw new ExcepcionJuego(respuesta.statusCode(), mensajeDeError(respuesta));
            }
            return respuesta;
        } catch (IOException e) {
            throw new ExcepcionJuego(ExcepcionJuego.NO_DISPONIBLE,
                    "No se puede conectar con el servidor HTTP " + base + " (" + e.getClass().getSimpleName() + ")");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExcepcionJuego(ExcepcionJuego.NO_DISPONIBLE, "Petición HTTP interrumpida");
        }
    }

    private static String mensajeDeError(HttpResponse<String> respuesta) {
        try {
            ErrorDTO error = GestorJSON.desdeJson(respuesta.body(), ErrorDTO.class);
            return error.mensaje();
        } catch (ExcepcionJSON e) {
            return "Error HTTP " + respuesta.statusCode();
        }
    }

    private static <T> T objeto(HttpResponse<String> respuesta, Class<T> tipo) throws ExcepcionJuego {
        try {
            return GestorJSON.desdeJson(respuesta.body(), tipo);
        } catch (ExcepcionJSON e) {
            throw new ExcepcionJuego(ExcepcionJuego.ERROR_INTERNO, "Respuesta del servidor no válida");
        }
    }

    private static <T> List<T> lista(HttpResponse<String> respuesta, Class<T> tipo) throws ExcepcionJuego {
        try {
            return GestorJSON.listaDesdeJson(respuesta.body(), tipo);
        } catch (ExcepcionJSON e) {
            throw new ExcepcionJuego(ExcepcionJuego.ERROR_INTERNO, "Respuesta del servidor no válida");
        }
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
