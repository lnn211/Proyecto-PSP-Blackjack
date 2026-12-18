package es.psp.blackjack.servidor.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ErrorDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Base de los controladores HTTP. Se encarga de lo que es igual en todos:
 * leer la ruta y los parámetros, convertir el cuerpo JSON, escribir la respuesta
 * JSON con su código y transformar las excepciones en códigos de error:
 * <ul>
 *   <li>{@link ExcepcionJuego}: su código (400, 404, 409...).</li>
 *   <li>{@link ExcepcionJSON}: 400 Bad Request (el cuerpo no es un JSON válido).</li>
 *   <li>Cualquier otra excepción: 500 Internal Server Error.</li>
 * </ul>
 * Cada subclase solo implementa {@link #atender(Peticion)}.
 */
public abstract class ControladorBase implements HttpHandler {

    private static final Logger LOG = Logger.getLogger(ControladorBase.class.getName());
    private static final int TAMANO_MAXIMO_CUERPO = 16 * 1024;

    /** Datos de la petición ya interpretados. */
    protected record Peticion(String metodo, List<String> segmentos, Map<String, String> parametros,
                              HttpExchange intercambio) {

        /** Segmento de la ruta: en /jugadores/5/historial, segmento(1) es "5". */
        public String segmento(int indice) {
            return segmentos.get(indice);
        }

        /** Convierte el cuerpo JSON de la petición en un objeto. */
        public <T> T cuerpo(Class<T> tipo) throws ExcepcionJSON, ExcepcionJuego, IOException {
            try (InputStream in = intercambio.getRequestBody()) {
                byte[] bytes = in.readNBytes(TAMANO_MAXIMO_CUERPO + 1);
                if (bytes.length > TAMANO_MAXIMO_CUERPO) {
                    throw ExcepcionJuego.peticionIncorrecta("El cuerpo de la petición es demasiado grande");
                }
                T objeto = GestorJSON.desdeJson(new String(bytes, StandardCharsets.UTF_8), tipo);
                if (objeto == null) {
                    throw ExcepcionJuego.peticionIncorrecta("Falta el cuerpo JSON de la petición");
                }
                return objeto;
            }
        }
    }

    /** Respuesta que devuelve cada controlador: código HTTP, objeto a convertir en JSON y cabecera Location opcional. */
    protected record Respuesta(int codigo, Object cuerpo, String location) {

        static Respuesta ok(Object cuerpo) {
            return new Respuesta(200, cuerpo, null);
        }

        static Respuesta creado(Object cuerpo, String location) {
            return new Respuesta(201, cuerpo, location);
        }
    }

    /** Procesa la petición y devuelve la respuesta, o lanza una excepción que se convertirá en un error. */
    protected abstract Respuesta atender(Peticion peticion) throws Exception;

    @Override
    public final void handle(HttpExchange intercambio) throws IOException {
        String metodo = intercambio.getRequestMethod().toUpperCase();
        String ruta = intercambio.getRequestURI().getPath();
        int codigo;
        try {
            Respuesta respuesta = atender(new Peticion(metodo, segmentos(ruta),
                    parametros(intercambio.getRequestURI().getRawQuery()), intercambio));
            codigo = respuesta.codigo();
            if (respuesta.location() != null) {
                intercambio.getResponseHeaders().set("Location", respuesta.location());
            }
            escribir(intercambio, codigo, respuesta.cuerpo());
        } catch (ExcepcionJuego e) {
            codigo = e.getCodigo();
            escribirError(intercambio, codigo, e.getMessage());
        } catch (ExcepcionJSON e) {
            codigo = 400;
            escribirError(intercambio, codigo, "El cuerpo no es un JSON válido: " + e.getMessage());
        } catch (Exception e) {
            codigo = 500;
            LOG.log(Level.SEVERE, "Error al atender " + metodo + " " + ruta, e);
            escribirError(intercambio, codigo, "Error interno del servidor");
        } finally {
            intercambio.close();
        }
        int codigoFinal = codigo;
        LOG.info(() -> "HTTP " + metodo + " " + ruta + consulta(intercambio) + " -> " + codigoFinal);
    }

    /** 405 cuando el recurso existe pero no admite el método. */
    protected static ExcepcionJuego metodoNoPermitido(Peticion p) {
        return new ExcepcionJuego(ExcepcionJuego.METODO_NO_PERMITIDO,
                "El método " + p.metodo() + " no está permitido en " + p.intercambio().getRequestURI().getPath());
    }

    protected static ExcepcionJuego rutaNoEncontrada(Peticion p) {
        return ExcepcionJuego.noEncontrado("No existe el recurso " + p.intercambio().getRequestURI().getPath());
    }

    /** Convierte un segmento de la ruta en número (id de partida) o responde 400. */
    protected static int entero(String texto, String que) throws ExcepcionJuego {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            throw ExcepcionJuego.peticionIncorrecta("El " + que + " debe ser un número: " + texto);
        }
    }

    private static void escribirError(HttpExchange intercambio, int codigo, String mensaje) throws IOException {
        escribir(intercambio, codigo, new ErrorDTO(codigo, textoEstado(codigo), mensaje));
    }

    private static void escribir(HttpExchange intercambio, int codigo, Object cuerpo) throws IOException {
        byte[] bytes = GestorJSON.aJsonLegible(cuerpo).getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        intercambio.sendResponseHeaders(codigo, bytes.length);
        try (OutputStream out = intercambio.getResponseBody()) {
            out.write(bytes);
        }
    }

    /** "/jugadores/5/historial" -> ["jugadores", "5", "historial"] (ya decodificados). */
    private static List<String> segmentos(String ruta) {
        return Arrays.stream(ruta.split("/")).filter(s -> !s.isEmpty()).toList();
    }

    private static Map<String, String> parametros(String consulta) {
        Map<String, String> parametros = new HashMap<>();
        if (consulta == null || consulta.isBlank()) {
            return parametros;
        }
        for (String par : consulta.split("&")) {
            String[] partes = par.split("=", 2);
            String clave = URLDecoder.decode(partes[0], StandardCharsets.UTF_8);
            String valor = partes.length > 1 ? URLDecoder.decode(partes[1], StandardCharsets.UTF_8) : "";
            parametros.put(clave, valor);
        }
        return parametros;
    }

    private static String consulta(HttpExchange intercambio) {
        String q = intercambio.getRequestURI().getRawQuery();
        return q == null ? "" : "?" + q;
    }

    private static String textoEstado(int codigo) {
        return switch (codigo) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 503 -> "Service Unavailable";
            default -> "Internal Server Error";
        };
    }
}
