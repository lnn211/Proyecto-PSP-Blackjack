package es.psp.blackjack.comun.json;

/**
 * El texto recibido no es un JSON válido o no encaja con la clase esperada.
 * Envuelve la excepción de la biblioteca para que el resto del código no dependa de Jackson.
 */
public class ExcepcionJSON extends Exception {

    public ExcepcionJSON(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
