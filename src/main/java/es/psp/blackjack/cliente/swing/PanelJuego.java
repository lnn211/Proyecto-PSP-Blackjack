package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.dto.ClasificacionDTO;
import es.psp.blackjack.comun.dto.ManoResueltaDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.dto.NuevaRondaDTO;
import es.psp.blackjack.comun.dto.ResultadoPartidaDTO;
import es.psp.blackjack.comun.dto.ResumenRondaDTO;
import es.psp.blackjack.comun.dto.TurnoDTO;
import es.psp.blackjack.comun.json.ExcepcionJSON;
import es.psp.blackjack.comun.modelo.Accion;
import es.psp.blackjack.comun.modelo.EstadoPartida;
import es.psp.blackjack.comun.protocolo.Mensaje;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;

/**
 * Pestaña "Mesa": el dibujo de la mesa, los botones de juego y el registro de
 * sucesos. Los botones solo se activan cuando la jugada tiene sentido según el
 * último estado recibido, pero quien valida de verdad es el servidor.
 */
class PanelJuego extends JPanel {

    private final VentanaPrincipal ventana;
    private final PanelMesa panelMesa = new PanelMesa();
    private final JTextArea sucesos = new JTextArea();
    private final JButton iniciar = new JButton("Iniciar partida");
    private final SpinnerNumberModel modeloApuesta = new SpinnerNumberModel(10, 10, 500, 10);
    private final JSpinner apuesta = new JSpinner(modeloApuesta);
    private final JButton apostar = new JButton("Apostar");
    private final JButton pedir = new JButton("Pedir");
    private final JButton plantarse = new JButton("Plantarse");
    private final JButton doblar = new JButton("Doblar");
    private final JButton dividir = new JButton("Dividir");
    private final JButton abandonar = new JButton("Abandonar");
    private final Timer reloj;

    private MesaDTO mesa;
    private int segundos = -1;

    PanelJuego(VentanaPrincipal ventana) {
        super(new BorderLayout());
        this.ventana = ventana;

        sucesos.setEditable(false);
        sucesos.setLineWrap(true);
        sucesos.setWrapStyleWord(true);
        sucesos.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane desplazamiento = new JScrollPane(sucesos);
        desplazamiento.setBorder(BorderFactory.createTitledBorder("Sucesos de la partida"));
        desplazamiento.setPreferredSize(new Dimension(330, 200));

        JPanel controles = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 6));
        controles.add(iniciar);
        controles.add(new JLabel("   Fichas:"));
        apuesta.setPreferredSize(new Dimension(80, apuesta.getPreferredSize().height));
        controles.add(apuesta);
        controles.add(apostar);
        controles.add(new JLabel("   "));
        controles.add(pedir);
        controles.add(plantarse);
        controles.add(doblar);
        controles.add(dividir);
        controles.add(new JLabel("   "));
        controles.add(abandonar);

        add(panelMesa, BorderLayout.CENTER);
        add(desplazamiento, BorderLayout.EAST);
        add(controles, BorderLayout.SOUTH);

        iniciar.addActionListener(e -> ventana.enviarTCP(c -> c.iniciarPartida()));
        apostar.addActionListener(e -> {
            int fichas = (Integer) apuesta.getValue();
            ventana.enviarTCP(c -> c.apostar(fichas));
        });
        pedir.addActionListener(e -> jugar(Accion.PEDIR));
        plantarse.addActionListener(e -> jugar(Accion.PLANTARSE));
        doblar.addActionListener(e -> jugar(Accion.DOBLAR));
        dividir.addActionListener(e -> jugar(Accion.DIVIDIR));
        abandonar.addActionListener(e -> {
            if (ventana.confirmar("¿Seguro que quieres abandonar la partida? Perderás lo que tengas apostado.")) {
                ventana.enviarTCP(c -> c.abandonarPartida());
            }
        });

        reloj = new Timer(1000, e -> {
            if (segundos > 0) {
                segundos--;
                panelMesa.setSegundos(segundos);
            }
        });
        actualizarControles();
    }

    private void jugar(Accion accion) {
        ventana.enviarTCP(c -> c.jugar(accion));
    }

    /** Procesa un mensaje del servidor (siempre en el hilo de Swing). */
    void procesar(Mensaje m) throws ExcepcionJSON {
        String yo = ventana.yo();
        switch (m.getTipo()) {
            case ESTADO_PARTIDA, PARTIDA_CREADA, CARTAS_REPARTIDAS -> mostrar(m.datosComo(MesaDTO.class));
            case NUEVA_RONDA -> iniciarCuentaAtras(m.datosComo(NuevaRondaDTO.class).segundos());
            case TURNO -> iniciarCuentaAtras(m.datosComo(TurnoDTO.class).segundos());
            case TURNO_CRUPIER, RESULTADO_RONDA, FIN_PARTIDA -> iniciarCuentaAtras(-1);
            case PARTIDA_CANCELADA -> limpiar();
            case JUGADOR_ABANDONA -> {
                if (m.getJugador() != null && m.getJugador().equalsIgnoreCase(yo)) {
                    limpiar();
                }
            }
            default -> {
                // Los demás mensajes solo se anotan
            }
        }
        anotar(m);
        actualizarControles();
    }

    private void mostrar(MesaDTO nueva) {
        mesa = nueva;
        panelMesa.mostrar(nueva, ventana.yo());
    }

    void limpiar() {
        mesa = null;
        iniciarCuentaAtras(-1);
        panelMesa.mostrar(null, null);
        actualizarControles();
    }

    private void iniciarCuentaAtras(int total) {
        segundos = total;
        panelMesa.setSegundos(total);
        if (total >= 0) {
            reloj.restart();
        } else {
            reloj.stop();
        }
    }

    /** Escribe en el registro de sucesos lo que acaba de pasar (en formato corto, el panel es estrecho). */
    private void anotar(Mensaje m) throws ExcepcionJSON {
        String texto = switch (m.getTipo()) {
            case ESTADO_PARTIDA -> null;
            case RESULTADO_RONDA -> resumenRonda(m.datosComo(ResumenRondaDTO.class));
            case FIN_PARTIDA -> resumenFinal(m.datosComo(ResultadoPartidaDTO.class));
            case ERROR -> "[ERROR " + m.getCodigo() + "] " + m.getMensaje();
            default -> m.getMensaje();
        };
        if (texto != null) {
            sucesos.append(texto + "\n");
            sucesos.setCaretPosition(sucesos.getDocument().getLength());
        }
    }

    private static String resumenRonda(ResumenRondaDTO r) {
        StringBuilder texto = new StringBuilder("== Resultado de la ronda " + r.ronda() + " (crupier "
                + r.valorCrupier() + (r.valorCrupier() > 21 ? ", se pasa" : "") + ")");
        for (ManoResueltaDTO mano : r.manos()) {
            texto.append("\n   ").append(mano.jugador()).append(": ").append(mano.valor()).append(" -> ")
                    .append(mano.resultado()).append(' ').append(conSigno(mano.ganancia()));
        }
        return texto.toString();
    }

    private static String resumenFinal(ResultadoPartidaDTO r) {
        StringBuilder texto = new StringBuilder("== FIN DE LA PARTIDA " + r.id() + " ==");
        for (ClasificacionDTO c : r.clasificacion()) {
            texto.append("\n   ").append(c.posicion()).append(". ").append(c.jugador()).append(": ")
                    .append(c.fichasFinales()).append(" fichas (").append(conSigno(c.balance())).append(')')
                    .append(c.abandono() ? " abandonó" : "");
        }
        texto.append("\n   ").append(r.ganadores().isEmpty() ? "Gana la banca"
                : "Ganador(es): " + String.join(", ", r.ganadores()));
        return texto.toString();
    }

    private static String conSigno(int numero) {
        return numero > 0 ? "+" + numero : String.valueOf(numero);
    }

    /** Activa solo los botones que tienen sentido con el estado actual de la mesa. */
    private void actualizarControles() {
        String yo = ventana.yo();
        AsientoDTO mio = mesa == null || yo == null ? null : mesa.asientoDe(yo);
        boolean enMesa = mio != null && !mio.abandonado() && !mesa.estado().terminada();
        EstadoPartida estado = mesa == null ? null : mesa.estado();

        iniciar.setEnabled(enMesa && estado == EstadoPartida.ESPERANDO_JUGADORES && yo.equalsIgnoreCase(mesa.anfitrion()));

        boolean puedeApostar = enMesa && estado == EstadoPartida.APUESTAS && !mio.haApostado()
                && mio.fichas() >= mesa.apuestaMinima();
        if (puedeApostar) {
            int maximo = Math.min(mesa.apuestaMaxima(), mio.fichas());
            int valor = Math.max(mesa.apuestaMinima(), Math.min(maximo, (Integer) apuesta.getValue()));
            modeloApuesta.setMinimum(mesa.apuestaMinima());
            modeloApuesta.setMaximum(maximo);
            modeloApuesta.setValue(valor);
        }
        apuesta.setEnabled(puedeApostar);
        apostar.setEnabled(puedeApostar);

        boolean miTurno = enMesa && estado == EstadoPartida.TURNO_JUGADORES && yo.equalsIgnoreCase(mesa.turnoDe());
        List<Accion> acciones = miTurno ? mesa.accionesPosibles() : List.of();
        pedir.setEnabled(acciones.contains(Accion.PEDIR));
        plantarse.setEnabled(acciones.contains(Accion.PLANTARSE));
        doblar.setEnabled(acciones.contains(Accion.DOBLAR));
        dividir.setEnabled(acciones.contains(Accion.DIVIDIR));
        abandonar.setEnabled(enMesa);
    }
}
