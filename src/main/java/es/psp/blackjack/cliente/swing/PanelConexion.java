package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.cliente.red.ClienteHTTP;
import es.psp.blackjack.cliente.red.ConexionJuego;
import es.psp.blackjack.comun.dto.JugadorDTO;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * Pantalla inicial: datos del servidor y del jugador. "Registrarse" llama a
 * POST /jugadores (HTTP) y "Conectar" abre la conexión TCP y envía IDENTIFICAR.
 */
class PanelConexion extends JPanel {

    private final VentanaPrincipal ventana;
    private final JTextField servidor = new JTextField("localhost", 16);
    private final JTextField puertoTcp = new JTextField("60000", 6);
    private final JTextField puertoHttp = new JTextField("8080", 6);
    private final JTextField nombre = new JTextField(16);
    private final JTextField email = new JTextField(16);
    private final JButton registrar = new JButton("Registrarse");
    private final JButton conectar = new JButton("Conectar");
    private final JLabel mensaje = new JLabel(" ", SwingConstants.CENTER);

    /** Resultado de conectarse: la conexión TCP y el cliente HTTP del mismo servidor. */
    private record Conexiones(ConexionJuego tcp, ClienteHTTP http) {
    }

    PanelConexion(VentanaPrincipal ventana) {
        super(new GridBagLayout());
        this.ventana = ventana;
        setBackground(new Color(14, 82, 45));

        JPanel tarjeta = new JPanel(new GridBagLayout());
        tarjeta.setBorder(BorderFactory.createEmptyBorder(24, 32, 24, 32));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 6, 6, 6);
        c.fill = GridBagConstraints.HORIZONTAL;

        JLabel titulo = new JLabel("♠ ♥ Blackjack Online ♦ ♣", SwingConstants.CENTER);
        titulo.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        tarjeta.add(titulo, c);
        JLabel subtitulo = new JLabel("1) Regístrate (HTTP)   2) Conéctate al servidor de partidas (TCP)",
                SwingConstants.CENTER);
        c.gridy++;
        tarjeta.add(subtitulo, c);

        c.gridwidth = 1;
        fila(tarjeta, c, "Servidor (IP):", servidor);
        fila(tarjeta, c, "Puerto TCP (partidas):", puertoTcp);
        fila(tarjeta, c, "Puerto HTTP (plataforma):", puertoHttp);
        fila(tarjeta, c, "Nombre de jugador:", nombre);
        fila(tarjeta, c, "Email (opcional):", email);

        JPanel botones = new JPanel();
        botones.add(registrar);
        botones.add(conectar);
        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        tarjeta.add(botones, c);
        c.gridy++;
        tarjeta.add(mensaje, c);
        add(tarjeta);

        registrar.addActionListener(e -> registrar());
        conectar.addActionListener(e -> conectar());
        nombre.addActionListener(e -> conectar());
    }

    private static void fila(JPanel panel, GridBagConstraints c, String etiqueta, JTextField campo) {
        c.gridy++;
        c.gridx = 0;
        panel.add(new JLabel(etiqueta), c);
        c.gridx = 1;
        panel.add(campo, c);
    }

    /** POST /jugadores con el nombre y el email. */
    private void registrar() {
        if (!datosValidos()) {
            return;
        }
        ClienteHTTP http = new ClienteHTTP(servidor.getText().trim(), Integer.parseInt(puertoHttp.getText().trim()));
        String correo = email.getText().trim();
        bloquear(true);
        ventana.enSegundoPlano(() -> http.registrarJugador(nombre.getText().trim(), correo.isEmpty() ? null : correo),
                (JugadorDTO jugador) -> {
                    bloquear(false);
                    mostrarMensaje("Registrado (HTTP 201): " + jugador.nombre() + " con id " + jugador.id()
                            + ". Ya puedes conectarte.", false);
                },
                error -> bloquear(false));
    }

    /** Abre la conexión TCP e identifica al jugador. */
    private void conectar() {
        if (!datosValidos()) {
            return;
        }
        String host = servidor.getText().trim();
        int tcp = Integer.parseInt(puertoTcp.getText().trim());
        int puertoWeb = Integer.parseInt(puertoHttp.getText().trim());
        String jugador = nombre.getText().trim();
        bloquear(true);
        mostrarMensaje("Conectando con " + host + ":" + tcp + "...", false);
        ventana.enSegundoPlano(() -> new Conexiones(ConexionJuego.conectar(host, tcp, jugador, ventana),
                        new ClienteHTTP(host, puertoWeb)),
                conexiones -> {
                    bloquear(false);
                    mostrarMensaje(" ", false);
                    ventana.conectado(conexiones.tcp(), conexiones.http());
                },
                error -> {
                    bloquear(false);
                    mostrarMensaje(" ", false);
                });
    }

    private boolean datosValidos() {
        try {
            Integer.parseInt(puertoTcp.getText().trim());
            Integer.parseInt(puertoHttp.getText().trim());
        } catch (NumberFormatException e) {
            mostrarMensaje("Los puertos tienen que ser números", true);
            return false;
        }
        if (nombre.getText().isBlank()) {
            mostrarMensaje("Escribe tu nombre de jugador", true);
            return false;
        }
        return true;
    }

    private void bloquear(boolean ocupado) {
        registrar.setEnabled(!ocupado);
        conectar.setEnabled(!ocupado);
    }

    void mostrarMensaje(String texto, boolean error) {
        mensaje.setForeground(error ? new Color(170, 20, 20) : new Color(20, 100, 40));
        mensaje.setText(texto);
    }
}
