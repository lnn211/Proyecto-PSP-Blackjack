package es.psp.blackjack.servidor.tcp;

import es.psp.blackjack.comun.json.GestorJSON;
import es.psp.blackjack.comun.protocolo.Mensaje;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conexiones TCP de los jugadores identificados: nombre del jugador -> su manejador.
 * Permite enviar un mensaje a un jugador concreto o a todos los de una partida.
 */
public class GestorSesiones {

    private final ConcurrentHashMap<String, ManejadorJugador> sesiones = new ConcurrentHashMap<>();

    void registrar(String jugador, ManejadorJugador manejador) {
        sesiones.put(clave(jugador), manejador);
    }

    /** Elimina la sesión solo si sigue siendo la de ese manejador. */
    void eliminar(String jugador, ManejadorJugador manejador) {
        sesiones.remove(clave(jugador), manejador);
    }

    /** Envía un mensaje a un jugador si está conectado. */
    public void enviarA(String jugador, Mensaje mensaje) {
        ManejadorJugador sesion = sesiones.get(clave(jugador));
        if (sesion != null) {
            sesion.enviarJson(GestorJSON.escribirMensaje(mensaje));
        }
    }

    /** Envía el mismo mensaje a varios jugadores (se convierte a JSON una sola vez). */
    public void difundir(Collection<String> jugadores, Mensaje mensaje) {
        String json = GestorJSON.escribirMensaje(mensaje);
        for (String jugador : jugadores) {
            ManejadorJugador sesion = sesiones.get(clave(jugador));
            if (sesion != null) {
                sesion.enviarJson(json);
            }
        }
    }

    public List<String> jugadoresConectados() {
        return sesiones.values().stream().map(ManejadorJugador::getJugador).sorted().toList();
    }

    private static String clave(String jugador) {
        return jugador.trim().toLowerCase(Locale.ROOT);
    }
}
