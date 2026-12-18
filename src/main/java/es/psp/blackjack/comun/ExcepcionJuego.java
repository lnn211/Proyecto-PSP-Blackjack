package es.psp.blackjack.comun;

/**
 * Error de la aplicación con un código numérico.
 * <p>
 * Los códigos coinciden con los de HTTP para que el significado sea el mismo en
 * los dos servicios: el servidor TCP los envía dentro de un mensaje {@code ERROR}
 * y el servidor HTTP los usa como código de estado de la respuesta. El cliente
 * también la usa para informar de los errores que le devuelve el servidor.
 */
public class ExcepcionJuego extends Exception {

    public static final int PETICION_INCORRECTA = 400;
    public static final int NO_IDENTIFICADO = 401;
    public static final int PROHIBIDO = 403;
    public static final int NO_ENCONTRADO = 404;
    public static final int METODO_NO_PERMITIDO = 405;
    public static final int CONFLICTO = 409;
    public static final int ERROR_INTERNO = 500;
    public static final int NO_DISPONIBLE = 503;

    private final int codigo;

    public ExcepcionJuego(int codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public ExcepcionJuego(int codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = codigo;
    }

    public int getCodigo() {
        return codigo;
    }

    /** 400: la petición tiene datos que no son válidos. */
    public static ExcepcionJuego peticionIncorrecta(String mensaje) {
        return new ExcepcionJuego(PETICION_INCORRECTA, mensaje);
    }

    /** 403: la acción existe pero este jugador no puede hacerla ahora (por ejemplo, no es su turno). */
    public static ExcepcionJuego prohibido(String mensaje) {
        return new ExcepcionJuego(PROHIBIDO, mensaje);
    }

    /** 404: el jugador o la partida no existen. */
    public static ExcepcionJuego noEncontrado(String mensaje) {
        return new ExcepcionJuego(NO_ENCONTRADO, mensaje);
    }

    /** 409: la petición choca con el estado actual (nombre repetido, partida llena...). */
    public static ExcepcionJuego conflicto(String mensaje) {
        return new ExcepcionJuego(CONFLICTO, mensaje);
    }
}
