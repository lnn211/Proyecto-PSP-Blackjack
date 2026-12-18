package es.psp.blackjack.servidor.persistencia;

/** Error al leer o escribir los datos guardados (base de datos SQLite). */
public class ExcepcionPersistencia extends Exception {

    public ExcepcionPersistencia(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
