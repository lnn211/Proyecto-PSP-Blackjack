package es.psp.blackjack.comun.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.CollectionType;
import es.psp.blackjack.comun.protocolo.Mensaje;

import java.util.List;

/**
 * Serializa y deserializa objetos Java a JSON con Jackson.
 * <p>
 * Es el único punto del proyecto que conoce la biblioteca JSON: si se cambiara
 * Jackson por Gson o Jakarta JSON solo habría que tocar esta clase.
 * El {@link ObjectMapper} es seguro para usarse desde varios hilos a la vez una
 * vez configurado, por eso hay una única instancia compartida.
 */
public final class GestorJSON {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            // Si llega un campo que no conocemos, se ignora en vez de fallar
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // Un "tipo" o "accion" desconocido llega como null y se responde con un error 400
            .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .build();

    private static final ObjectWriter ESCRITOR_LEGIBLE = MAPPER.writerWithDefaultPrettyPrinter();

    private GestorJSON() {
    }

    /**
     * Convierte un objeto en JSON compacto, en una sola línea.
     * Jackson escapa los saltos de línea de los textos (\n), así que el resultado
     * nunca contiene un salto de línea real: es lo que permite usar un mensaje por línea en TCP.
     */
    public static String aJson(Object objeto) {
        try {
            return MAPPER.writeValueAsString(objeto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir a JSON: " + objeto, e);
        }
    }

    /** Convierte un objeto en JSON con sangrías (para las respuestas HTTP, más fáciles de leer). */
    public static String aJsonLegible(Object objeto) {
        try {
            return ESCRITOR_LEGIBLE.writeValueAsString(objeto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir a JSON: " + objeto, e);
        }
    }

    /** Convierte un texto JSON en un objeto de la clase indicada. */
    public static <T> T desdeJson(String json, Class<T> tipo) throws ExcepcionJSON {
        if (json == null || json.isBlank()) {
            throw new ExcepcionJSON("El contenido JSON está vacío", null);
        }
        try {
            return MAPPER.readValue(json, tipo);
        } catch (JsonProcessingException e) {
            throw new ExcepcionJSON("JSON no válido: " + e.getOriginalMessage(), e);
        }
    }

    /** Convierte un array JSON en una lista de objetos de la clase indicada. */
    public static <T> List<T> listaDesdeJson(String json, Class<T> tipoElemento) throws ExcepcionJSON {
        if (json == null || json.isBlank()) {
            throw new ExcepcionJSON("El contenido JSON está vacío", null);
        }
        CollectionType tipoLista = MAPPER.getTypeFactory().constructCollectionType(List.class, tipoElemento);
        try {
            return MAPPER.readValue(json, tipoLista);
        } catch (JsonProcessingException e) {
            throw new ExcepcionJSON("JSON no válido: " + e.getOriginalMessage(), e);
        }
    }

    /** Convierte un objeto en un árbol JSON (se usa para el campo "datos" de los mensajes). */
    public static JsonNode aNodo(Object objeto) {
        return objeto == null ? null : MAPPER.valueToTree(objeto);
    }

    /** Convierte un árbol JSON en un objeto de la clase indicada. Devuelve null si el nodo está vacío. */
    public static <T> T desdeNodo(JsonNode nodo, Class<T> tipo) throws ExcepcionJSON {
        if (nodo == null || nodo.isNull() || nodo.isMissingNode()) {
            return null;
        }
        try {
            return MAPPER.treeToValue(nodo, tipo);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new ExcepcionJSON("Los datos no tienen el formato esperado (" + tipo.getSimpleName() + ")", e);
        }
    }

    /** Lee un mensaje del protocolo TCP a partir de una línea de texto. */
    public static Mensaje leerMensaje(String linea) throws ExcepcionJSON {
        return desdeJson(linea, Mensaje.class);
    }

    /** Escribe un mensaje del protocolo TCP como una línea JSON (sin el salto de línea final). */
    public static String escribirMensaje(Mensaje mensaje) {
        return aJson(mensaje);
    }
}
