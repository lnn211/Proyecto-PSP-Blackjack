package es.psp.blackjack.servidor.persistencia;

import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;

import java.util.List;

/**
 * Almacenamiento permanente de jugadores e historial de partidas.
 * <p>
 * El servidor trabaja siempre con las colecciones en memoria de los gestores;
 * esta interfaz solo se usa para cargar los datos al arrancar y guardar los
 * cambios. Hay dos implementaciones: {@link PersistenciaSQLite} (ampliación con
 * base de datos) y {@link PersistenciaMemoria} (sin base de datos, como pide el
 * enunciado básico). Se elige en servidor.properties con bd.activada.
 */
public interface Persistencia extends AutoCloseable {

    /** Texto para el registro del servidor (por ejemplo "SQLite (blackjack.db)"). */
    String descripcion();

    List<RegistroJugador> cargarJugadores() throws ExcepcionPersistencia;

    void insertarJugador(RegistroJugador jugador) throws ExcepcionPersistencia;

    void actualizarJugador(RegistroJugador jugador) throws ExcepcionPersistencia;

    void eliminarJugador(int id) throws ExcepcionPersistencia;

    /** Partidas terminadas, con su clasificación y el detalle de cada ronda. */
    List<ResultadoPartidaDTO> cargarHistorial() throws ExcepcionPersistencia;

    /**
     * Guarda una partida terminada y las estadísticas nuevas de sus jugadores
     * en una sola transacción: o se guarda todo o no se guarda nada.
     */
    void guardarPartida(ResultadoPartidaDTO resultado, List<RegistroJugador> jugadores) throws ExcepcionPersistencia;

    @Override
    void close();
}
