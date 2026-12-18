package es.psp.blackjack.cliente;

import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.EstadisticasDTO;
import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;
import es.psp.blackjack.comun.dto.JugadaRealizadaDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.ManoResueltaDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.dto.PartidaDetalleDTO;
import es.psp.blackjack.comun.dto.PartidaResumenDTO;
import es.psp.blackjack.comun.dto.RankingDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.EstadoMano;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Convierte los datos que llegan del servidor en texto (lo usan la consola y los
 * detalles de la interfaz Swing, así el formato está en un único sitio).
 * Con {@code ascii} las cartas se escriben como "A-P" en lugar de "A♠", para
 * consolas que no muestran los símbolos de los palos.
 */
public final class FormatoTexto {

    private static final String LINEA = "-".repeat(72);

    private final boolean ascii;

    public FormatoTexto(boolean ascii) {
        this.ascii = ascii;
    }

    public String carta(Carta carta) {
        return "[" + carta.texto(ascii) + "]";
    }

    public String cartas(List<Carta> cartas) {
        return cartas.isEmpty() ? "(sin cartas)" : cartas.stream().map(this::carta).collect(Collectors.joining(" "));
    }

    /** Cartas, puntos y situación de una mano. */
    public String mano(ManoDTO mano) {
        StringBuilder texto = new StringBuilder(cartas(mano.cartas()));
        texto.append(" [??]".repeat(mano.cartasOcultas()));
        if (mano.cartas().isEmpty()) {
            return texto.toString();
        }
        texto.append(" = ").append(mano.valor());
        if (mano.estado() == EstadoMano.PASADA) {
            texto.append(" ¡SE PASA!");
        } else if (mano.estado() == EstadoMano.BLACKJACK) {
            texto.append(" BLACKJACK");
        } else if (mano.doblada()) {
            texto.append(" (doblada)");
        } else if (mano.estado() == EstadoMano.PLANTADA && mano.apuesta() > 0) {
            texto.append(" (plantada)");
        }
        if (mano.resultado() != null) {
            texto.append("  -> ").append(mano.resultado()).append(' ').append(conSigno(mano.ganancia()));
        }
        return texto.toString();
    }

    /** Dibujo de la mesa completa. */
    public String mesa(MesaDTO m, String yo) {
        StringBuilder t = new StringBuilder();
        t.append(LINEA).append('\n')
                .append(String.format(" Partida %d: %s | Ronda %d/%d | %s%n", m.id(), m.nombre(), m.ronda(),
                        m.rondasTotales(), m.estado().getDescripcion()))
                .append(" Crupier: ").append(m.crupier().cartas().isEmpty() && m.crupier().cartasOcultas() == 0
                        ? "(esperando)" : mano(m.crupier())).append('\n');
        for (AsientoDTO a : m.jugadores()) {
            boolean tieneTurno = a.jugador().equalsIgnoreCase(m.turnoDe());
            String nombre = a.jugador() + (a.jugador().equalsIgnoreCase(yo) ? " (tú)" : "")
                    + (a.anfitrion() ? " *" : "");
            t.append(tieneTurno ? " > " : "   ").append(String.format("%-18s %5d fichas", nombre, a.fichas()));
            if (a.abandonado()) {
                t.append("  [abandonó]");
            } else if (a.manos().isEmpty() || a.manos().get(0).apuesta() == 0) {
                t.append(a.sinFichas() ? "  [sin fichas]" : "  (sin apuesta)");
            } else {
                for (int i = 0; i < a.manos().size(); i++) {
                    ManoDTO mano = a.manos().get(i);
                    t.append(i == 0 ? "  | " : "\n" + " ".repeat(33) + "| ")
                            .append("apuesta ").append(mano.apuesta()).append(": ").append(mano(mano));
                }
            }
            t.append('\n');
        }
        t.append(LINEA);
        return t.toString();
    }

    /** Aviso de que es mi turno, con mis cartas y las jugadas posibles. */
    public String miTurno(TurnoDTO turno) {
        String mano = turno.totalManos() > 1 ? " (mano " + turno.numeroMano() + " de " + turno.totalManos() + ")" : "";
        String acciones = turno.acciones().stream().map(a -> a.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" | "));
        return ">>> ES TU TURNO" + mano + ": " + cartas(turno.cartas()) + " = " + turno.valor()
                + "   (el crupier muestra " + carta(turno.cartaCrupier()) + ")\n"
                + "    Escribe: " + acciones + "   (tienes " + turno.segundos() + " s)";
    }

    public String jugada(JugadaRealizadaDTO j) {
        String texto = switch (j.accion()) {
            case PEDIR -> j.jugador() + " pide carta: " + cartas(j.cartasNuevas());
            case PLANTARSE -> j.jugador() + " se planta";
            case DOBLAR -> j.jugador() + " dobla (apuesta " + j.apuesta() + ") y recibe " + cartas(j.cartasNuevas());
            case DIVIDIR -> j.jugador() + " divide la pareja y recibe " + cartas(j.cartasNuevas());
        };
        return texto + " -> " + cartas(j.cartas()) + " = " + j.valor() + (j.pasada() ? "  ¡SE PASA!" : "");
    }

    public String crupier(ManoDTO mano) {
        return "Crupier: " + mano(mano);
    }

    public String resultadoRonda(ResumenRondaDTO r, String yo) {
        StringBuilder t = new StringBuilder("---- Resultado de la ronda " + r.ronda() + " ----\n");
        t.append(" Crupier: ").append(cartas(r.cartasCrupier())).append(" = ").append(r.valorCrupier())
                .append(r.valorCrupier() > 21 ? " (se pasa)" : "").append('\n');
        for (ManoResueltaDTO m : r.manos()) {
            String nombre = m.jugador() + (m.jugador().equalsIgnoreCase(yo) ? " (tú)" : "");
            t.append(String.format(" %-16s %-36s apuesta %4d  %-9s %s%n", nombre,
                    cartas(m.cartas()) + " = " + m.valor(), m.apuesta(), m.resultado(), conSigno(m.ganancia())));
        }
        return t.toString().stripTrailing();
    }

    public String finPartida(ResultadoPartidaDTO r) {
        StringBuilder t = new StringBuilder("==== FIN DE LA PARTIDA " + r.id() + " (" + r.nombre() + ") ====\n");
        for (ClasificacionDTO c : r.clasificacion()) {
            t.append(String.format(" %d. %-16s %6d fichas (%s)%s%n", c.posicion(), c.jugador(), c.fichasFinales(),
                    conSigno(c.balance()), c.abandono() ? "  [abandonó]" : ""));
        }
        t.append(r.ganadores().isEmpty() ? " Gana la banca: nadie ha terminado con más fichas de las iniciales"
                : " Ganador(es): " + String.join(", ", r.ganadores()));
        return t.toString();
    }

    public String jugador(JugadorDTO j) {
        EstadisticasJugadorDTO e = j.estadisticas();
        return String.format("#%d %s%s | email: %s | registrado: %s%n"
                        + "   Partidas: %d jugadas, %d ganadas, %d abandonadas | Manos: %d (%d G / %d P / %d E, %.1f%% ganadas)%n"
                        + "   Blackjacks: %d | Balance total: %s fichas%s",
                j.id(), j.nombre(), j.conectado() ? " [conectado]" : "", j.email() == null ? "-" : j.email(),
                j.fechaRegistro(), e.partidasJugadas(), e.partidasGanadas(), e.partidasAbandonadas(), e.manosJugadas(),
                e.manosGanadas(), e.manosPerdidas(), e.manosEmpatadas(), e.porcentajeVictorias(), e.blackjacks(),
                conSigno(e.balanceFichas()), j.partidaActual() == null ? "" : " | En la partida " + j.partidaActual());
    }

    public String jugadores(List<JugadorDTO> lista) {
        if (lista.isEmpty()) {
            return "No hay jugadores.";
        }
        StringBuilder t = new StringBuilder(String.format(" %-4s %-20s %-10s %8s %8s %10s%n", "id", "nombre",
                "estado", "partidas", "ganadas", "balance"));
        for (JugadorDTO j : lista) {
            t.append(String.format(" %-4d %-20s %-10s %8d %8d %10s%n", j.id(), j.nombre(),
                    j.conectado() ? "conectado" : "-", j.estadisticas().partidasJugadas(),
                    j.estadisticas().partidasGanadas(), conSigno(j.estadisticas().balanceFichas())));
        }
        return t.toString().stripTrailing();
    }

    public String partidas(List<PartidaResumenDTO> lista) {
        if (lista.isEmpty()) {
            return "No hay partidas.";
        }
        StringBuilder t = new StringBuilder(String.format(" %-4s %-22s %-22s %-8s %-8s %s%n", "id", "nombre",
                "estado", "plazas", "ronda", "jugadores"));
        for (PartidaResumenDTO p : lista) {
            t.append(String.format(" %-4d %-22s %-22s %-8s %-8s %s%n", p.id(), recortar(p.nombre(), 22),
                    p.estado().getDescripcion(), p.jugadores().size() + "/" + p.maxJugadores(),
                    p.ronda() + "/" + p.rondasTotales(), String.join(", ", p.jugadores())));
        }
        return t.toString().stripTrailing();
    }

    public String detallePartida(PartidaDetalleDTO d, String yo) {
        if (d.resultado() != null) {
            return resultadoCompleto(d.resultado());
        }
        return mesa(d.mesa(), yo);
    }

    public String resultadoCompleto(ResultadoPartidaDTO r) {
        StringBuilder t = new StringBuilder();
        t.append(String.format("Partida %d \"%s\" | anfitrión %s | %s -> %s | %d de %d rondas%n", r.id(), r.nombre(),
                r.anfitrion(), r.fechaInicio(), r.fechaFin(), r.rondasJugadas(), r.rondasPrevistas()));
        for (ResumenRondaDTO ronda : r.rondas()) {
            t.append(resultadoRonda(ronda, null)).append('\n');
        }
        t.append(finPartida(r));
        return t.toString();
    }

    public String historial(List<ResultadoPartidaDTO> lista) {
        if (lista.isEmpty()) {
            return "Todavía no hay partidas terminadas.";
        }
        StringBuilder t = new StringBuilder(String.format(" %-4s %-22s %-19s %-7s %s%n", "id", "nombre", "fin",
                "rondas", "ganador(es)"));
        for (ResultadoPartidaDTO r : lista) {
            t.append(String.format(" %-4d %-22s %-19s %-7s %s%n", r.id(), recortar(r.nombre(), 22), r.fechaFin(),
                    r.rondasJugadas() + "/" + r.rondasPrevistas(),
                    r.ganadores().isEmpty() ? "la banca" : String.join(", ", r.ganadores())));
        }
        return t.toString().stripTrailing();
    }

    public String estadisticas(EstadisticasDTO e) {
        StringBuilder t = new StringBuilder();
        t.append(String.format(" Jugadores: %d registrados, %d conectados%n", e.jugadoresRegistrados(),
                        e.jugadoresConectados()))
                .append(String.format(" Partidas: %d en espera, %d en curso, %d terminadas (%d rondas)%n",
                        e.partidasEnEspera(), e.partidasEnCurso(), e.partidasFinalizadas(), e.rondasJugadas()))
                .append(String.format(" Manos: %d jugadas | jugadores ganan %d, banca gana %d (%.1f%%), empates %d | blackjacks %d%n",
                        e.manosJugadas(), e.manosGanadasJugadores(), e.manosGanadasBanca(),
                        e.porcentajeVictoriasBanca(), e.manosEmpatadas(), e.blackjacks()))
                .append(" Clasificación:\n");
        if (e.ranking().isEmpty()) {
            t.append("   (nadie ha terminado una partida todavía)");
        }
        for (RankingDTO r : e.ranking()) {
            t.append(String.format("   %d. %-18s %d ganadas de %d | balance %s%n", r.posicion(), r.jugador(),
                    r.partidasGanadas(), r.partidasJugadas(), conSigno(r.balanceFichas())));
        }
        return t.toString().stripTrailing();
    }

    private static String conSigno(int numero) {
        return numero > 0 ? "+" + numero : String.valueOf(numero);
    }

    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 3) + "...";
    }
}
