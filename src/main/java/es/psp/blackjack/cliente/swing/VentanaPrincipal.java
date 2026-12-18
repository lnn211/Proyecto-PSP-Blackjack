package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.cliente.FormatoTexto;
import es.psp.blackjack.cliente.red.ClienteHTTP;
import es.psp.blackjack.cliente.red.ConexionJuego;
import es.psp.blackjack.comun.ExcepcionJuego;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.protocolo.Mensaje;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Ventana del cliente gráfico.
 *
 * <h2>Hilos en Swing</h2>
 * Los componentes de Swing solo se pueden tocar desde el hilo de eventos (EDT).
 * <ul>
 *   <li>Los mensajes del servidor llegan por el hilo lector de {@link ConexionJuego}:
 *       se pasan al EDT con {@link SwingUtilities#invokeLater}.</li>
 *   <li>Las peticiones HTTP se hacen en segundo plano con {@link SwingWorker} para que la
 *       ventana no se congele mientras se espera la respuesta.</li>
 *   <li>Los envíos TCP van por un hilo propio, en orden.</li>
 * </ul>
 */
public final class VentanaPrincipal extends JFrame implements ConexionJuego.Oyente {

    private static final String TARJETA_CONEXION = "conexion";
    private static final String TARJETA_PRINCIPAL = "principal";

    private final FormatoTexto formato = new FormatoTexto(false);
    private final CardLayout tarjetas = new CardLayout();
    private final JPanel contenido = new JPanel(tarjetas);
    private final JTabbedPane pestanas = new JTabbedPane();
    private final JLabel barraEstado = new JLabel(" ");
    private final PanelConexion panelConexion;
    private final PanelJuego panelJuego;
    private final PanelPartidas panelPartidas;
    private final PanelJugadores panelJugadores;
    private final PanelHistorial panelHistorial;
    private final ExecutorService envios = Executors.newSingleThreadExecutor(tarea -> {
        Thread hilo = new Thread(tarea, "envios-tcp");
        hilo.setDaemon(true);
        return hilo;
    });

    private volatile ConexionJuego conexion;
    private volatile ClienteHTTP http;

    /** Operación que se envía por TCP. */
    interface OperacionTCP {
        void ejecutar(ConexionJuego conexion) throws IOException;
    }

    public VentanaPrincipal() {
        super("Blackjack Online");
        panelConexion = new PanelConexion(this);
        panelJuego = new PanelJuego(this);
        panelPartidas = new PanelPartidas(this);
        panelJugadores = new PanelJugadores(this);
        panelHistorial = new PanelHistorial(this);

        pestanas.addTab("Mesa", panelJuego);
        pestanas.addTab("Partidas", panelPartidas);
        pestanas.addTab("Jugadores y estadísticas", panelJugadores);
        pestanas.addTab("Historial", panelHistorial);
        pestanas.addChangeListener(e -> refrescarPestanaVisible());

        JButton desconectar = new JButton("Desconectar");
        desconectar.addActionListener(e -> desconectar());
        JPanel cabecera = new JPanel(new BorderLayout());
        cabecera.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        barraEstado.setFont(barraEstado.getFont().deriveFont(Font.BOLD));
        cabecera.add(barraEstado, BorderLayout.CENTER);
        cabecera.add(desconectar, BorderLayout.EAST);

        JPanel principal = new JPanel(new BorderLayout());
        principal.add(cabecera, BorderLayout.NORTH);
        principal.add(pestanas, BorderLayout.CENTER);

        contenido.add(panelConexion, TARJETA_CONEXION);
        contenido.add(principal, TARJETA_PRINCIPAL);
        setContentPane(contenido);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                salir();
            }
        });
        setMinimumSize(new Dimension(1000, 680));
        setSize(1200, 780);
        setLocationRelativeTo(null);
    }

    // =====================================================================
    // Conexión
    // =====================================================================

    /** Se llama (en el EDT) cuando el jugador se ha identificado correctamente. */
    void conectado(ConexionJuego nuevaConexion, ClienteHTTP nuevoHttp) {
        this.conexion = nuevaConexion;
        this.http = nuevoHttp;
        setTitle("Blackjack Online - " + nuevaConexion.getJugador());
        barraEstado.setText("Conectado como " + nuevaConexion.getJugador() + "   |   TCP: partidas en tiempo real   |   HTTP: "
                + nuevoHttp.getBase());
        panelJuego.limpiar();
        tarjetas.show(contenido, TARJETA_PRINCIPAL);
        pestanas.setSelectedComponent(panelPartidas);
        refrescarPestanaVisible();
    }

    private void desconectar() {
        ConexionJuego c = conexion;
        if (c != null) {
            c.close();       // el hilo lector avisará con conexionCerrada()
        }
    }

    private void salir() {
        ConexionJuego c = conexion;
        if (c != null) {
            c.close();
        }
        dispose();
        System.exit(0);
    }

    // =====================================================================
    // Mensajes del servidor (llegan por el hilo lector de la conexión TCP)
    // =====================================================================

    @Override
    public void mensajeRecibido(Mensaje mensaje) {
        SwingUtilities.invokeLater(() -> procesar(mensaje));
    }

    @Override
    public void conexionCerrada(String motivo) {
        SwingUtilities.invokeLater(() -> {
            conexion = null;
            panelJuego.limpiar();
            setTitle("Blackjack Online");
            tarjetas.show(contenido, TARJETA_CONEXION);
            panelConexion.mostrarMensaje(motivo, false);
        });
    }

    private void procesar(Mensaje m) {
        try {
            panelJuego.procesar(m);
            switch (m.getTipo()) {
                case PARTIDA_CREADA -> pestanas.setSelectedComponent(panelJuego);
                case JUGADOR_UNIDO -> {
                    if (m.getJugador() != null && m.getJugador().equalsIgnoreCase(yo())) {
                        pestanas.setSelectedComponent(panelJuego);
                    }
                }
                case FIN_PARTIDA -> mostrarTexto("Fin de la partida " + m.getPartida(),
                        formato.finPartida(m.datosComo(ResultadoPartidaDTO.class)));
                case PARTIDA_CANCELADA -> JOptionPane.showMessageDialog(this,
                        "La partida " + m.getPartida() + " se ha cancelado: " + m.getMensaje());
                case ERROR -> barraEstado.setText("Error " + m.getCodigo() + ": " + m.getMensaje());
                default -> {
                    // Nada más que hacer
                }
            }
        } catch (ExcepcionJSON e) {
            barraEstado.setText("Mensaje del servidor con formato inesperado: " + m.getTipo());
        }
    }

    private void refrescarPestanaVisible() {
        if (http == null) {
            return;
        }
        if (pestanas.getSelectedComponent() == panelPartidas) {
            panelPartidas.refrescar();
        } else if (pestanas.getSelectedComponent() == panelJugadores) {
            panelJugadores.refrescar();
        } else if (pestanas.getSelectedComponent() == panelHistorial) {
            panelHistorial.refrescar();
        }
    }

    // =====================================================================
    // Utilidades para los paneles
    // =====================================================================

    /** Envía una petición TCP en el hilo de envíos (sin bloquear la ventana). */
    void enviarTCP(OperacionTCP operacion) {
        ConexionJuego c = conexion;
        if (c == null) {
            mostrarError(new IOException("No estás conectado al servidor de partidas"));
            return;
        }
        envios.execute(() -> {
            try {
                operacion.ejecutar(c);
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> mostrarError(e));
            }
        });
    }

    /** Ejecuta una tarea (normalmente una petición HTTP) fuera del EDT y entrega el resultado en el EDT. */
    <T> void enSegundoPlano(Callable<T> tarea, Consumer<T> alTerminar) {
        enSegundoPlano(tarea, alTerminar, error -> {
        });
    }

    <T> void enSegundoPlano(Callable<T> tarea, Consumer<T> alTerminar, Consumer<Throwable> siFalla) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return tarea.call();
            }

            @Override
            protected void done() {
                try {
                    alTerminar.accept(get());
                } catch (ExecutionException e) {
                    mostrarError(e.getCause());
                    siFalla.accept(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    void mostrarError(Throwable error) {
        String texto = error instanceof ExcepcionJuego e
                ? "Error " + e.getCodigo() + ": " + e.getMessage()
                : error.getMessage() == null ? error.toString() : error.getMessage();
        JOptionPane.showMessageDialog(this, texto, "Blackjack Online", JOptionPane.ERROR_MESSAGE);
    }

    boolean confirmar(String pregunta) {
        return JOptionPane.showConfirmDialog(this, pregunta, "Blackjack Online",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    /** Muestra un texto largo (resultados, detalles) con letra de ancho fijo. */
    void mostrarTexto(String titulo, String texto) {
        JTextArea area = new JTextArea(texto);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane desplazamiento = new JScrollPane(area);
        desplazamiento.setPreferredSize(new Dimension(760, Math.min(520, 40 + 17 * texto.split("\n").length)));
        JOptionPane.showMessageDialog(this, desplazamiento, titulo, JOptionPane.PLAIN_MESSAGE);
    }

    ClienteHTTP http() {
        return http;
    }

    String yo() {
        ConexionJuego c = conexion;
        return c == null ? null : c.getJugador();
    }

    FormatoTexto formato() {
        return formato;
    }
}
