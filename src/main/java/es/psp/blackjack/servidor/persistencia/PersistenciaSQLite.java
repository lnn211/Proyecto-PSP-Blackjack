package es.psp.blackjack.servidor.persistencia;

import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;
import es.psp.blackjack.comun.dto.ManoResueltaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.json.GestorJSON;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistencia en una base de datos SQLite (un único fichero, sin servidor).
 * <p>
 * Usa JDBC con {@link PreparedStatement} (nunca se concatenan valores en el SQL,
 * así se evita la inyección SQL). Hay una sola conexión y todos los métodos son
 * {@code synchronized}: SQLite solo admite un escritor a la vez y así los hilos
 * del servidor (TCP, HTTP y temporizadores) no se pisan.
 *
 * <pre>
 * jugadores     (id, nombre, email, fecha_registro, estadísticas...)
 * partidas      (id, nombre, anfitrion, fecha_inicio, fecha_fin, rondas_jugadas, rondas_previstas)
 * participantes (partida_id, posicion, jugador, fichas, manos..., abandono, ganador)
 * rondas        (partida_id, ronda, cartas_crupier, valor_crupier)
 * manos         (partida_id, ronda, jugador, numero_mano, cartas, valor, apuesta, resultado, ganancia)
 * </pre>
 * Las cartas se guardan como texto JSON, por ejemplo [{"rango":"AS","palo":"PICAS"}].
 */
public class PersistenciaSQLite implements Persistencia {

    private static final String[] ESQUEMA = {
            """
            CREATE TABLE IF NOT EXISTS jugadores (
                id                   INTEGER PRIMARY KEY,
                nombre               TEXT    NOT NULL UNIQUE COLLATE NOCASE,
                email                TEXT,
                fecha_registro       TEXT    NOT NULL,
                partidas_jugadas     INTEGER NOT NULL DEFAULT 0,
                partidas_ganadas     INTEGER NOT NULL DEFAULT 0,
                partidas_abandonadas INTEGER NOT NULL DEFAULT 0,
                manos_jugadas        INTEGER NOT NULL DEFAULT 0,
                manos_ganadas        INTEGER NOT NULL DEFAULT 0,
                manos_perdidas       INTEGER NOT NULL DEFAULT 0,
                manos_empatadas      INTEGER NOT NULL DEFAULT 0,
                blackjacks           INTEGER NOT NULL DEFAULT 0,
                balance_fichas       INTEGER NOT NULL DEFAULT 0
            )""",
            """
            CREATE TABLE IF NOT EXISTS partidas (
                id               INTEGER PRIMARY KEY,
                nombre           TEXT    NOT NULL,
                anfitrion        TEXT,
                fecha_inicio     TEXT,
                fecha_fin        TEXT,
                rondas_jugadas   INTEGER NOT NULL,
                rondas_previstas INTEGER NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS participantes (
                partida_id       INTEGER NOT NULL REFERENCES partidas(id) ON DELETE CASCADE,
                posicion         INTEGER NOT NULL,
                jugador          TEXT    NOT NULL,
                fichas_iniciales INTEGER NOT NULL,
                fichas_finales   INTEGER NOT NULL,
                manos_ganadas    INTEGER NOT NULL,
                manos_perdidas   INTEGER NOT NULL,
                manos_empatadas  INTEGER NOT NULL,
                blackjacks       INTEGER NOT NULL,
                abandono         INTEGER NOT NULL,
                ganador          INTEGER NOT NULL,
                PRIMARY KEY (partida_id, jugador)
            )""",
            """
            CREATE TABLE IF NOT EXISTS rondas (
                partida_id     INTEGER NOT NULL REFERENCES partidas(id) ON DELETE CASCADE,
                ronda          INTEGER NOT NULL,
                cartas_crupier TEXT    NOT NULL,
                valor_crupier  INTEGER NOT NULL,
                PRIMARY KEY (partida_id, ronda)
            )""",
            """
            CREATE TABLE IF NOT EXISTS manos (
                partida_id  INTEGER NOT NULL,
                ronda       INTEGER NOT NULL,
                jugador     TEXT    NOT NULL,
                numero_mano INTEGER NOT NULL,
                cartas      TEXT    NOT NULL,
                valor       INTEGER NOT NULL,
                apuesta     INTEGER NOT NULL,
                resultado   TEXT    NOT NULL,
                ganancia    INTEGER NOT NULL,
                PRIMARY KEY (partida_id, ronda, jugador, numero_mano),
                FOREIGN KEY (partida_id, ronda) REFERENCES rondas(partida_id, ronda) ON DELETE CASCADE
            )"""
    };

    private final String fichero;
    private final Connection conexion;

    /** Abre (o crea) el fichero de la base de datos y crea las tablas si no existen. */
    public PersistenciaSQLite(String fichero) throws ExcepcionPersistencia {
        this.fichero = fichero;
        try {
            conexion = DriverManager.getConnection("jdbc:sqlite:" + fichero);
            try (Statement st = conexion.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
                for (String sql : ESQUEMA) {
                    st.execute(sql);
                }
            }
        } catch (SQLException e) {
            throw new ExcepcionPersistencia("No se pudo abrir la base de datos " + fichero, e);
        }
    }

    @Override
    public String descripcion() {
        return "SQLite (" + fichero + ")";
    }

    // ------------------------------------------------------------------
    // Jugadores
    // ------------------------------------------------------------------

    @Override
    public synchronized List<RegistroJugador> cargarJugadores() throws ExcepcionPersistencia {
        List<RegistroJugador> jugadores = new ArrayList<>();
        String sql = "SELECT * FROM jugadores ORDER BY id";
        try (Statement st = conexion.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                EstadisticasJugadorDTO estadisticas = new EstadisticasJugadorDTO(
                        rs.getInt("partidas_jugadas"), rs.getInt("partidas_ganadas"),
                        rs.getInt("partidas_abandonadas"), rs.getInt("manos_jugadas"), rs.getInt("manos_ganadas"),
                        rs.getInt("manos_perdidas"), rs.getInt("manos_empatadas"), rs.getInt("blackjacks"),
                        rs.getInt("balance_fichas"));
                jugadores.add(new RegistroJugador(rs.getInt("id"), rs.getString("nombre"), rs.getString("email"),
                        rs.getString("fecha_registro"), estadisticas));
            }
            return jugadores;
        } catch (SQLException e) {
            throw new ExcepcionPersistencia("No se pudieron cargar los jugadores", e);
        }
    }

    @Override
    public synchronized void insertarJugador(RegistroJugador jugador) throws ExcepcionPersistencia {
        String sql = "INSERT INTO jugadores (id, nombre, email, fecha_registro) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setInt(1, jugador.id());
            ps.setString(2, jugador.nombre());
            ps.setString(3, jugador.email());
            ps.setString(4, jugador.fechaRegistro());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ExcepcionPersistencia("No se pudo guardar el jugador " + jugador.nombre(), e);
        }
    }

    @Override
    public synchronized void actualizarJugador(RegistroJugador jugador) throws ExcepcionPersistencia {
        try (PreparedStatement ps = conexion.prepareStatement(SQL_ACTUALIZAR_JUGADOR)) {
            rellenarActualizacion(ps, jugador);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ExcepcionPersistencia("No se pudo actualizar el jugador " + jugador.nombre(), e);
        }
    }

    @Override
    public synchronized void eliminarJugador(int id) throws ExcepcionPersistencia {
        try (PreparedStatement ps = conexion.prepareStatement("DELETE FROM jugadores WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ExcepcionPersistencia("No se pudo eliminar el jugador " + id, e);
        }
    }

    private static final String SQL_ACTUALIZAR_JUGADOR = """
            UPDATE jugadores SET email = ?, partidas_jugadas = ?, partidas_ganadas = ?, partidas_abandonadas = ?,
                   manos_jugadas = ?, manos_ganadas = ?, manos_perdidas = ?, manos_empatadas = ?, blackjacks = ?,
                   balance_fichas = ?
            WHERE id = ?""";

    private static void rellenarActualizacion(PreparedStatement ps, RegistroJugador j) throws SQLException {
        EstadisticasJugadorDTO e = j.estadisticas();
        ps.setString(1, j.email());
        ps.setInt(2, e.partidasJugadas());
        ps.setInt(3, e.partidasGanadas());
        ps.setInt(4, e.partidasAbandonadas());
        ps.setInt(5, e.manosJugadas());
        ps.setInt(6, e.manosGanadas());
        ps.setInt(7, e.manosPerdidas());
        ps.setInt(8, e.manosEmpatadas());
        ps.setInt(9, e.blackjacks());
        ps.setInt(10, e.balanceFichas());
        ps.setInt(11, j.id());
    }

    // ------------------------------------------------------------------
    // Historial de partidas
    // ------------------------------------------------------------------

    @Override
    public synchronized void guardarPartida(ResultadoPartidaDTO r, List<RegistroJugador> jugadores)
            throws ExcepcionPersistencia {
        try {
            conexion.setAutoCommit(false);
            try (PreparedStatement psPartida = conexion.prepareStatement(
                    "INSERT INTO partidas VALUES (?, ?, ?, ?, ?, ?, ?)");
                 PreparedStatement psParticipante = conexion.prepareStatement(
                         "INSERT INTO participantes VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
                 PreparedStatement psRonda = conexion.prepareStatement(
                         "INSERT INTO rondas VALUES (?, ?, ?, ?)");
                 PreparedStatement psMano = conexion.prepareStatement(
                         "INSERT INTO manos VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)");
                 PreparedStatement psJugador = conexion.prepareStatement(SQL_ACTUALIZAR_JUGADOR)) {

                psPartida.setInt(1, r.id());
                psPartida.setString(2, r.nombre());
                psPartida.setString(3, r.anfitrion());
                psPartida.setString(4, r.fechaInicio());
                psPartida.setString(5, r.fechaFin());
                psPartida.setInt(6, r.rondasJugadas());
                psPartida.setInt(7, r.rondasPrevistas());
                psPartida.executeUpdate();

                for (ClasificacionDTO c : r.clasificacion()) {
                    psParticipante.setInt(1, r.id());
                    psParticipante.setInt(2, c.posicion());
                    psParticipante.setString(3, c.jugador());
                    psParticipante.setInt(4, c.fichasIniciales());
                    psParticipante.setInt(5, c.fichasFinales());
                    psParticipante.setInt(6, c.manosGanadas());
                    psParticipante.setInt(7, c.manosPerdidas());
                    psParticipante.setInt(8, c.manosEmpatadas());
                    psParticipante.setInt(9, c.blackjacks());
                    psParticipante.setInt(10, c.abandono() ? 1 : 0);
                    psParticipante.setInt(11, r.ganadores().contains(c.jugador()) ? 1 : 0);
                    psParticipante.addBatch();
                }
                psParticipante.executeBatch();

                for (ResumenRondaDTO ronda : r.rondas()) {
                    psRonda.setInt(1, r.id());
                    psRonda.setInt(2, ronda.ronda());
                    psRonda.setString(3, GestorJSON.aJson(ronda.cartasCrupier()));
                    psRonda.setInt(4, ronda.valorCrupier());
                    psRonda.addBatch();
                    for (ManoResueltaDTO mano : ronda.manos()) {
                        psMano.setInt(1, r.id());
                        psMano.setInt(2, ronda.ronda());
                        psMano.setString(3, mano.jugador());
                        psMano.setInt(4, mano.numeroMano());
                        psMano.setString(5, GestorJSON.aJson(mano.cartas()));
                        psMano.setInt(6, mano.valor());
                        psMano.setInt(7, mano.apuesta());
                        psMano.setString(8, mano.resultado().name());
                        psMano.setInt(9, mano.ganancia());
                        psMano.addBatch();
                    }
                }
                psRonda.executeBatch();
                psMano.executeBatch();

                for (RegistroJugador jugador : jugadores) {
                    rellenarActualizacion(psJugador, jugador);
                    psJugador.addBatch();
                }
                psJugador.executeBatch();
            }
            conexion.commit();
        } catch (SQLException e) {
            deshacer();
            throw new ExcepcionPersistencia("No se pudo guardar la partida " + r.id(), e);
        } finally {
            restaurarAutoCommit();
        }
    }

    @Override
    public synchronized List<ResultadoPartidaDTO> cargarHistorial() throws ExcepcionPersistencia {
        try {
            Map<Integer, List<ClasificacionDTO>> clasificaciones = new HashMap<>();
            Map<Integer, List<String>> ganadores = new HashMap<>();
            try (Statement st = conexion.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM participantes ORDER BY partida_id, posicion")) {
                while (rs.next()) {
                    int partida = rs.getInt("partida_id");
                    String jugador = rs.getString("jugador");
                    int iniciales = rs.getInt("fichas_iniciales");
                    int finales = rs.getInt("fichas_finales");
                    clasificaciones.computeIfAbsent(partida, k -> new ArrayList<>()).add(new ClasificacionDTO(
                            rs.getInt("posicion"), jugador, iniciales, finales, finales - iniciales,
                            rs.getInt("manos_ganadas"), rs.getInt("manos_perdidas"), rs.getInt("manos_empatadas"),
                            rs.getInt("blackjacks"), rs.getInt("abandono") == 1));
                    if (rs.getInt("ganador") == 1) {
                        ganadores.computeIfAbsent(partida, k -> new ArrayList<>()).add(jugador);
                    }
                }
            }

            Map<String, List<ManoResueltaDTO>> manosPorRonda = new HashMap<>();
            try (Statement st = conexion.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM manos ORDER BY partida_id, ronda, rowid")) {
                while (rs.next()) {
                    String clave = rs.getInt("partida_id") + "/" + rs.getInt("ronda");
                    manosPorRonda.computeIfAbsent(clave, k -> new ArrayList<>()).add(new ManoResueltaDTO(
                            rs.getString("jugador"), rs.getInt("numero_mano"), cartas(rs.getString("cartas")),
                            rs.getInt("valor"), rs.getInt("apuesta"), ResultadoMano.valueOf(rs.getString("resultado")),
                            rs.getInt("ganancia")));
                }
            }

            Map<Integer, List<ResumenRondaDTO>> rondas = new HashMap<>();
            try (Statement st = conexion.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM rondas ORDER BY partida_id, ronda")) {
                while (rs.next()) {
                    int partida = rs.getInt("partida_id");
                    int ronda = rs.getInt("ronda");
                    rondas.computeIfAbsent(partida, k -> new ArrayList<>()).add(new ResumenRondaDTO(ronda,
                            cartas(rs.getString("cartas_crupier")), rs.getInt("valor_crupier"),
                            List.copyOf(manosPorRonda.getOrDefault(partida + "/" + ronda, List.of()))));
                }
            }

            Map<Integer, ResultadoPartidaDTO> historial = new LinkedHashMap<>();
            try (Statement st = conexion.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM partidas ORDER BY id")) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    historial.put(id, new ResultadoPartidaDTO(id, rs.getString("nombre"), rs.getString("anfitrion"),
                            rs.getString("fecha_inicio"), rs.getString("fecha_fin"), rs.getInt("rondas_jugadas"),
                            rs.getInt("rondas_previstas"), List.copyOf(ganadores.getOrDefault(id, List.of())),
                            List.copyOf(clasificaciones.getOrDefault(id, List.of())),
                            List.copyOf(rondas.getOrDefault(id, List.of()))));
                }
            }
            return new ArrayList<>(historial.values());
        } catch (SQLException | IllegalArgumentException e) {
            throw new ExcepcionPersistencia("No se pudo cargar el historial de partidas", e);
        }
    }

    private static List<Carta> cartas(String json) throws SQLException {
        try {
            return GestorJSON.listaDesdeJson(json, Carta.class);
        } catch (ExcepcionJSON e) {
            throw new SQLException("Cartas guardadas con formato incorrecto: " + json, e);
        }
    }

    private void deshacer() {
        try {
            conexion.rollback();
        } catch (SQLException ignorada) {
            // Si ni siquiera se puede deshacer, el error original es el que interesa
        }
    }

    private void restaurarAutoCommit() {
        try {
            conexion.setAutoCommit(true);
        } catch (SQLException ignorada) {
            // La conexión está rota; el siguiente uso informará del error
        }
    }

    @Override
    public synchronized void close() {
        try {
            conexion.close();
        } catch (SQLException ignorada) {
            // Se está cerrando el servidor
        }
    }
}
