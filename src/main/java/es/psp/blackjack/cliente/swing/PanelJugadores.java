package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.dto.EstadisticasDTO;
import es.psp.blackjack.comun.dto.EstadisticasJugadorDTO;
import es.psp.blackjack.comun.dto.JugadorDTO;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;

/**
 * Pestaña "Jugadores y estadísticas": jugadores registrados (GET /jugadores) y
 * estadísticas globales con la clasificación (GET /estadisticas). Permite cambiar
 * el email propio (PUT /jugadores/{id}).
 */
class PanelJugadores extends JPanel {

    private final VentanaPrincipal ventana;
    private final DefaultTableModel modelo = new PanelPartidas.ModeloSoloLectura(
            "Id", "Nombre", "Conectado", "Partidas", "Ganadas", "Abandonadas", "Manos", "% manos ganadas",
            "Blackjacks", "Balance");
    private final JCheckBox soloConectados = new JCheckBox("Solo conectados");
    private final JTextArea estadisticas = new JTextArea();

    PanelJugadores(VentanaPrincipal ventana) {
        super(new BorderLayout());
        this.ventana = ventana;
        JTable tabla = new JTable(modelo);
        tabla.setRowHeight(24);
        tabla.getColumnModel().getColumn(0).setMaxWidth(50);
        estadisticas.setEditable(false);
        estadisticas.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JButton actualizar = new JButton("Actualizar");
        JButton email = new JButton("Cambiar mi email...");
        actualizar.addActionListener(e -> refrescar());
        soloConectados.addActionListener(e -> refrescar());
        email.addActionListener(e -> cambiarEmail());
        JPanel barra = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        barra.add(actualizar);
        barra.add(soloConectados);
        barra.add(email);

        JScrollPane panelTabla = new JScrollPane(tabla);
        panelTabla.setBorder(BorderFactory.createTitledBorder("Jugadores registrados"));
        panelTabla.setPreferredSize(new Dimension(900, 280));
        JScrollPane panelEstadisticas = new JScrollPane(estadisticas);
        panelEstadisticas.setBorder(BorderFactory.createTitledBorder("Estadísticas de la plataforma"));
        panelEstadisticas.setPreferredSize(new Dimension(900, 320));
        JSplitPane division = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panelTabla, panelEstadisticas);
        division.setResizeWeight(0.5);
        add(barra, BorderLayout.NORTH);
        add(division, BorderLayout.CENTER);
    }

    /** Pide jugadores y estadísticas al servidor HTTP. */
    void refrescar() {
        boolean solo = soloConectados.isSelected();
        ventana.enSegundoPlano(() -> new Datos(ventana.http().jugadores(solo), ventana.http().estadisticas()),
                this::rellenar);
    }

    private record Datos(List<JugadorDTO> jugadores, EstadisticasDTO estadisticas) {
    }

    private void rellenar(Datos datos) {
        modelo.setRowCount(0);
        for (JugadorDTO j : datos.jugadores()) {
            EstadisticasJugadorDTO e = j.estadisticas();
            modelo.addRow(new Object[]{j.id(), j.nombre(), j.conectado() ? "Sí" : "No", e.partidasJugadas(),
                    e.partidasGanadas(), e.partidasAbandonadas(), e.manosJugadas(), e.porcentajeVictorias() + " %",
                    e.blackjacks(), e.balanceFichas()});
        }
        estadisticas.setText(ventana.formato().estadisticas(datos.estadisticas()));
        estadisticas.setCaretPosition(0);
    }

    private void cambiarEmail() {
        String nuevo = JOptionPane.showInputDialog(this, "Nuevo email (vacío para borrarlo):", "Cambiar email",
                JOptionPane.QUESTION_MESSAGE);
        if (nuevo != null) {
            ventana.enSegundoPlano(() -> ventana.http().actualizarEmail(ventana.yo(), nuevo.isBlank() ? null : nuevo.trim()),
                    jugador -> {
                        JOptionPane.showMessageDialog(this, "Email actualizado (HTTP PUT): "
                                + (jugador.email() == null ? "sin email" : jugador.email()));
                        refrescar();
                    });
        }
    }
}
