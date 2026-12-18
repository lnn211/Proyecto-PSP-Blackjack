package es.psp.blackjack.servidor.gestion;

import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.servidor.persistencia.RegistroJugador;

/**
 * Jugador registrado en la plataforma y sus estadísticas acumuladas.
 * <p>
 * Las estadísticas se modifican desde el hilo que termina una partida y se leen
 * desde los hilos HTTP, por eso sus métodos están sincronizados. El email es
 * {@code volatile} porque se puede cambiar con PUT /jugadores/{id}.
 */
public class Jugador {

    private final int id;
    private final String nombre;
    private final String fechaRegistro;
    private volatile String email;

    private int partidasJugadas;
    private int partidasGanadas;
    private int partidasAbandonadas;
    private int manosJugadas;
    private int manosGanadas;
    private int manosPerdidas;
    private int manosEmpatadas;
    private int blackjacks;
    private int balanceFichas;

    public Jugador(int id, String nombre, String email, String fechaRegistro) {
        this(new RegistroJugador(id, nombre, email, fechaRegistro, EstadisticasJugadorDTO.vacias()));
    }

    /** Reconstruye un jugador guardado en la base de datos. */
    public Jugador(RegistroJugador registro) {
        this.id = registro.id();
        this.nombre = registro.nombre();
        this.email = registro.email();
        this.fechaRegistro = registro.fechaRegistro();
        EstadisticasJugadorDTO e = registro.estadisticas();
        this.partidasJugadas = e.partidasJugadas();
        this.partidasGanadas = e.partidasGanadas();
        this.partidasAbandonadas = e.partidasAbandonadas();
        this.manosJugadas = e.manosJugadas();
        this.manosGanadas = e.manosGanadas();
        this.manosPerdidas = e.manosPerdidas();
        this.manosEmpatadas = e.manosEmpatadas();
        this.blackjacks = e.blackjacks();
        this.balanceFichas = e.balanceFichas();
    }

    /** Suma a las estadísticas el resultado del jugador en una partida terminada. */
    public synchronized void registrarPartida(ClasificacionDTO resultado, boolean ganador) {
        partidasJugadas++;
        if (ganador) {
            partidasGanadas++;
        }
        if (resultado.abandono()) {
            partidasAbandonadas++;
        }
        manosGanadas += resultado.manosGanadas();
        manosPerdidas += resultado.manosPerdidas();
        manosEmpatadas += resultado.manosEmpatadas();
        manosJugadas += resultado.manosGanadas() + resultado.manosPerdidas() + resultado.manosEmpatadas();
        blackjacks += resultado.blackjacks();
        balanceFichas += resultado.balance();
    }

    public synchronized EstadisticasJugadorDTO estadisticas() {
        return new EstadisticasJugadorDTO(partidasJugadas, partidasGanadas, partidasAbandonadas, manosJugadas,
                manosGanadas, manosPerdidas, manosEmpatadas, blackjacks, balanceFichas);
    }

    /** Vista pública del jugador para las respuestas HTTP y el mensaje IDENTIFICADO. */
    public JugadorDTO aDTO(boolean conectado, Integer partidaActual) {
        return new JugadorDTO(id, nombre, emailOculto(), fechaRegistro, conectado, partidaActual, estadisticas());
    }

    /** Copia inmutable para guardarla en la base de datos. */
    public RegistroJugador aRegistro() {
        return new RegistroJugador(id, nombre, email, fechaRegistro, estadisticas());
    }

    /** Email con parte del usuario oculta (an***@ejemplo.com) para no publicarlo entero por HTTP. */
    public String emailOculto() {
        String actual = email;
        if (actual == null || actual.isBlank()) {
            return null;
        }
        int arroba = actual.indexOf('@');
        String usuario = actual.substring(0, arroba);
        String visible = usuario.length() <= 2 ? usuario.substring(0, 1) : usuario.substring(0, 2);
        return visible + "***" + actual.substring(arroba);
    }

    public int getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getFechaRegistro() {
        return fechaRegistro;
    }

    public String getEmail() {
        return email;
    }

    void setEmail(String email) {
        this.email = email;
    }
}
