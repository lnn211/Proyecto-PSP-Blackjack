package es.psp.blackjack.servidor.persistencia;

import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;

import java.util.List;

/**
 * Persistencia vacía: no guarda nada. Los datos viven solo en las colecciones
 * en memoria de los gestores y se pierden al cerrar el servidor.
 */
public class PersistenciaMemoria implements Persistencia {

    @Override
    public String descripcion() {
        return "solo en memoria (sin base de datos)";
    }

    @Override
    public List<RegistroJugador> cargarJugadores() {
        return List.of();
    }

    @Override
    public void insertarJugador(RegistroJugador jugador) {
        // Nada que guardar
    }

    @Override
    public void actualizarJugador(RegistroJugador jugador) {
        // Nada que guardar
    }

    @Override
    public void eliminarJugador(int id) {
        // Nada que guardar
    }

    @Override
    public List<ResultadoPartidaDTO> cargarHistorial() {
        return List.of();
    }

    @Override
    public void guardarPartida(ResultadoPartidaDTO resultado, List<RegistroJugador> jugadores) {
        // Nada que guardar
    }

    @Override
    public void close() {
        // Nada que cerrar
    }
}
