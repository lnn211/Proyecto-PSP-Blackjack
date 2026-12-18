package es.psp.blackjack.comun.protocolo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;

/**
 * Mensaje del protocolo TCP entre el cliente y el servidor de partidas.
 * <p>
 * Sigue la estructura propuesta en el enunciado: un campo {@code tipo} que
 * identifica la operación y campos opcionales según el tipo. Los campos nulos no
 * se escriben en el JSON. Ejemplos:
 * <pre>
 * {"tipo":"UNIR_PARTIDA","jugador":"ana","partida":3}
 * {"tipo":"JUGADA","jugador":"ana","partida":3,"datos":{"accion":"PEDIR"}}
 * {"tipo":"JUGADA_ACEPTADA","jugador":"ana","partida":3,"siguienteTurno":"pedro","datos":{...}}
 * {"tipo":"ERROR","codigo":403,"mensaje":"No es tu turno. Ahora juega pedro"}
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Mensaje {

    private TipoMensaje tipo;
    private String jugador;
    private Integer partida;
    private String siguienteTurno;
    private Integer codigo;
    private String mensaje;
    private JsonNode datos;

    /** Constructor vacío necesario para que Jackson pueda crear el objeto al leer JSON. */
    public Mensaje() {
    }

    public Mensaje(TipoMensaje tipo) {
        this.tipo = tipo;
    }

    /** Crea un mensaje del tipo indicado; el resto de campos se añaden con los métodos con...(). */
    public static Mensaje de(TipoMensaje tipo) {
        return new Mensaje(tipo);
    }

    /** Crea un mensaje de error con su código (los mismos que en HTTP: 400, 403, 404, 409...). */
    public static Mensaje error(int codigo, String texto) {
        Mensaje m = new Mensaje(TipoMensaje.ERROR);
        m.codigo = codigo;
        m.mensaje = texto;
        return m;
    }

    // ------------------------------------------------------------------
    // Métodos encadenables para construir mensajes de forma legible
    // ------------------------------------------------------------------

    public Mensaje conJugador(String jugador) {
        this.jugador = jugador;
        return this;
    }

    public Mensaje conPartida(Integer partida) {
        this.partida = partida;
        return this;
    }

    public Mensaje conSiguienteTurno(String siguienteTurno) {
        this.siguienteTurno = siguienteTurno;
        return this;
    }

    public Mensaje conMensaje(String mensaje) {
        this.mensaje = mensaje;
        return this;
    }

    /** Guarda cualquier objeto (normalmente un record DTO) como campo "datos". */
    public Mensaje conDatos(Object datos) {
        this.datos = GestorJSON.aNodo(datos);
        return this;
    }

    /** Convierte el campo "datos" en un objeto de la clase indicada (null si no hay datos). */
    public <T> T datosComo(Class<T> clase) throws ExcepcionJSON {
        return GestorJSON.desdeNodo(datos, clase);
    }

    // ------------------------------------------------------------------
    // Getters y setters (los usa Jackson)
    // ------------------------------------------------------------------

    public TipoMensaje getTipo() {
        return tipo;
    }

    public void setTipo(TipoMensaje tipo) {
        this.tipo = tipo;
    }

    public String getJugador() {
        return jugador;
    }

    public void setJugador(String jugador) {
        this.jugador = jugador;
    }

    public Integer getPartida() {
        return partida;
    }

    public void setPartida(Integer partida) {
        this.partida = partida;
    }

    public String getSiguienteTurno() {
        return siguienteTurno;
    }

    public void setSiguienteTurno(String siguienteTurno) {
        this.siguienteTurno = siguienteTurno;
    }

    public Integer getCodigo() {
        return codigo;
    }

    public void setCodigo(Integer codigo) {
        this.codigo = codigo;
    }

    public String getMensaje() {
        return mensaje;
    }

    public void setMensaje(String mensaje) {
        this.mensaje = mensaje;
    }

    public JsonNode getDatos() {
        return datos;
    }

    public void setDatos(JsonNode datos) {
        this.datos = datos;
    }

    @Override
    public String toString() {
        return GestorJSON.escribirMensaje(this);
    }
}
