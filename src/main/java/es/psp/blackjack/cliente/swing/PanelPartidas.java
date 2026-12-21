package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.dto.PartidaResumenDTO;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Optional;

/**
 * Pestaña "Partidas": lista de partidas (consultada por HTTP) y acciones para
 * crear una o unirse (por TCP), ver su detalle o cancelarla (por HTTP).
 */
class PanelPartidas extends JPanel {

    private static final String[] FILTROS = {"Todas", "Disponibles", "Activas", "Finalizadas"};

    private final VentanaPrincipal ventana;
    private final DefaultTableModel modelo = new ModeloSoloLectura(
            "Id", "Nombre", "Estado", "Anfitrión", "Jugadores", "Plazas", "Ronda", "Ganador(es)");
    private final JTable tabla = new JTable(modelo);
    private final JComboBox<String> filtro = new JComboBox<>(FILTROS);

    PanelPartidas(VentanaPrincipal ventana) {
        super(new BorderLayout());
        this.ventana = ventana;
        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.setRowHeight(24);
        tabla.getColumnModel().getColumn(0).setMaxWidth(50);
        tabla.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    verDetalle();
                }
            }
        });

        JButton actualizar = new JButton("Actualizar");
        JButton crear = new JButton("Crear partida...");
        JButton unirse = new JButton("Unirse");
        JButton detalle = new JButton("Ver detalle");
        JButton cancelar = new JButton("Cancelar partida");
        actualizar.addActionListener(e -> refrescar());
        filtro.addActionListener(e -> refrescar());
        crear.addActionListener(e -> crearPartida());
        unirse.addActionListener(e -> seleccionada("unirte").ifPresent(id -> ventana.enviarTCP(c -> c.unirse(id))));
        detalle.addActionListener(e -> verDetalle());
        cancelar.addActionListener(e -> cancelar());

        JPanel barra = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        barra.add(new JLabel("Mostrar:"));
        barra.add(filtro);
        barra.add(actualizar);
        barra.add(new JLabel("   "));
        barra.add(crear);
        barra.add(unirse);
        barra.add(detalle);
        barra.add(cancelar);

        JLabel ayuda = new JLabel("  Crear y unirse usan el servidor TCP; la lista, el detalle y cancelar usan la API HTTP.");
        ayuda.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
        add(barra, BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        add(ayuda, BorderLayout.SOUTH);
    }

    /** Pide la lista al servidor HTTP (en segundo plano) y la muestra. */
    void refrescar() {
        String elegido = (String) filtro.getSelectedItem();
        ventana.enSegundoPlano(() -> switch (elegido == null ? "Todas" : elegido) {
            case "Disponibles" -> ventana.http().partidas("disponibles");
            case "Activas" -> ventana.http().partidas("activas");
            case "Finalizadas" -> ventana.http().partidasEnEstado("FINALIZADA");
            default -> ventana.http().partidas(null);
        }, this::rellenar);
    }

    private void rellenar(List<PartidaResumenDTO> partidas) {
        modelo.setRowCount(0);
        for (PartidaResumenDTO p : partidas) {
            modelo.addRow(new Object[]{p.id(), p.nombre(), p.estado().getDescripcion(), p.anfitrion(),
                    String.join(", ", p.jugadores()), p.jugadores().size() + "/" + p.maxJugadores(),
                    p.ronda() + "/" + p.rondasTotales(), p.ganadores().isEmpty() ? "" : String.join(", ", p.ganadores())});
        }
    }

    private void crearPartida() {
        JTextField nombre = new JTextField("Mesa de " + ventana.yo());
        JSpinner rondas = new JSpinner(new SpinnerNumberModel(5, 1, 20, 1));
        JSpinner plazas = new JSpinner(new SpinnerNumberModel(5, 1, 8, 1));
        JPanel formulario = new JPanel(new GridLayout(0, 2, 8, 8));
        formulario.add(new JLabel("Nombre de la mesa:"));
        formulario.add(nombre);
        formulario.add(new JLabel("Rondas:"));
        formulario.add(rondas);
        formulario.add(new JLabel("Plazas (jugadores):"));
        formulario.add(plazas);
        int opcion = JOptionPane.showConfirmDialog(this, formulario, "Crear partida",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (opcion == JOptionPane.OK_OPTION) {
            String texto = nombre.getText().trim();
            int numeroRondas = (Integer) rondas.getValue();
            int numeroPlazas = (Integer) plazas.getValue();
            ventana.enviarTCP(c -> c.crearPartida(texto.isEmpty() ? null : texto, numeroRondas, numeroPlazas));
        }
    }

    private void verDetalle() {
        seleccionada("ver").ifPresent(id -> ventana.enSegundoPlano(() -> ventana.http().partida(id),
                detalle -> ventana.mostrarTexto("Partida " + id, ventana.formato().detallePartida(detalle, ventana.yo()))));
    }

    private void cancelar() {
        seleccionada("cancelar").ifPresent(id -> {
            if (ventana.confirmar("¿Cancelar la partida " + id + "? Solo se puede si todavía no ha empezado.")) {
                ventana.enSegundoPlano(() -> ventana.http().cancelarPartida(id), r -> refrescar());
            }
        });
    }

    private Optional<Integer> seleccionada(String para) {
        int fila = tabla.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona primero una partida de la lista para " + para + ".");
            return Optional.empty();
        }
        return Optional.of((Integer) modelo.getValueAt(tabla.convertRowIndexToModel(fila), 0));
    }

    /** Modelo de tabla que no deja editar las celdas. */
    static class ModeloSoloLectura extends DefaultTableModel {
        ModeloSoloLectura(String... columnas) {
            super(columnas, 0);
        }

        @Override
        public boolean isCellEditable(int fila, int columna) {
            return false;
        }
    }
}
