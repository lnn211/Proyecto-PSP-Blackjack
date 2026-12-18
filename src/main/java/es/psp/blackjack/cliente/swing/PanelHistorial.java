package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;

/**
 * Pestaña "Historial" (ampliación): partidas terminadas (GET /historial o
 * GET /jugadores/{id}/historial) y, al seleccionar una, su resultado completo
 * con todas las rondas y manos (GET /historial/{id}).
 */
class PanelHistorial extends JPanel {

    private final VentanaPrincipal ventana;
    private final DefaultTableModel modelo = new PanelPartidas.ModeloSoloLectura(
            "Id", "Nombre", "Anfitrión", "Inicio", "Fin", "Rondas", "Ganador(es)");
    private final JTable tabla = new JTable(modelo);
    private final JCheckBox soloMias = new JCheckBox("Solo mis partidas");
    private final JTextArea detalle = new JTextArea();

    PanelHistorial(VentanaPrincipal ventana) {
        super(new BorderLayout());
        this.ventana = ventana;
        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.setRowHeight(24);
        tabla.getColumnModel().getColumn(0).setMaxWidth(50);
        tabla.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                mostrarDetalle();
            }
        });
        detalle.setEditable(false);
        detalle.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JButton actualizar = new JButton("Actualizar");
        actualizar.addActionListener(e -> refrescar());
        soloMias.addActionListener(e -> refrescar());
        JPanel barra = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        barra.add(actualizar);
        barra.add(soloMias);

        JScrollPane panelTabla = new JScrollPane(tabla);
        panelTabla.setBorder(BorderFactory.createTitledBorder("Partidas terminadas"));
        panelTabla.setPreferredSize(new Dimension(900, 220));
        JScrollPane panelDetalle = new JScrollPane(detalle);
        panelDetalle.setBorder(BorderFactory.createTitledBorder("Resultado de la partida seleccionada"));
        panelDetalle.setPreferredSize(new Dimension(900, 400));
        JSplitPane division = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panelTabla, panelDetalle);
        division.setResizeWeight(0.35);
        add(barra, BorderLayout.NORTH);
        add(division, BorderLayout.CENTER);
    }

    void refrescar() {
        boolean mias = soloMias.isSelected();
        ventana.enSegundoPlano(() -> mias ? ventana.http().historialDe(ventana.yo()) : ventana.http().historial(null),
                this::rellenar);
    }

    private void rellenar(List<ResultadoPartidaDTO> historial) {
        modelo.setRowCount(0);
        detalle.setText("");
        for (ResultadoPartidaDTO r : historial) {
            modelo.addRow(new Object[]{r.id(), r.nombre(), r.anfitrion(), r.fechaInicio(), r.fechaFin(),
                    r.rondasJugadas() + "/" + r.rondasPrevistas(),
                    r.ganadores().isEmpty() ? "la banca" : String.join(", ", r.ganadores())});
        }
    }

    private void mostrarDetalle() {
        int fila = tabla.getSelectedRow();
        if (fila < 0) {
            return;
        }
        int id = (Integer) modelo.getValueAt(tabla.convertRowIndexToModel(fila), 0);
        ventana.enSegundoPlano(() -> ventana.http().resultado(id), resultado -> {
            detalle.setText(ventana.formato().resultadoCompleto(resultado));
            detalle.setCaretPosition(0);
        });
    }
}
