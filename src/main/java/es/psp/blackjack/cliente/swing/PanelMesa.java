package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.dto.AsientoDTO;
import es.psp.blackjack.comun.dto.ManoDTO;
import es.psp.blackjack.comun.dto.MesaDTO;
import es.psp.blackjack.comun.modelo.Carta;
import es.psp.blackjack.comun.modelo.EstadoMano;
import es.psp.blackjack.comun.modelo.EstadoPartida;
import es.psp.blackjack.comun.modelo.ResultadoMano;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Dibujo de la mesa: tapete, crupier arriba y los asientos de los jugadores abajo.
 * Solo pinta lo que dice el último {@link MesaDTO} recibido del servidor; no
 * decide nada del juego (el servidor es la autoridad).
 */
class PanelMesa extends JComponent {

    private static final Color TEXTO = new Color(245, 245, 240);
    private static final Color TEXTO_SUAVE = new Color(210, 230, 215);
    private static final Color DORADO = new Color(255, 214, 90);
    private static final Color VERDE_OK = new Color(110, 235, 120);
    private static final Color ROJO_KO = new Color(255, 110, 110);
    private static final Font TITULO = new Font(Font.SANS_SERIF, Font.BOLD, 17);
    private static final Font NORMAL = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font NEGRITA = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font LEYENDA = new Font(Font.SERIF, Font.BOLD | Font.ITALIC, 16);

    private MesaDTO mesa;
    private String yo;
    private int segundos = -1;

    PanelMesa() {
        setPreferredSize(new Dimension(820, 560));
        setMinimumSize(new Dimension(600, 460));
    }

    void mostrar(MesaDTO mesa, String yo) {
        this.mesa = mesa;
        this.yo = yo;
        repaint();
    }

    /** Cuenta atrás visible (-1 la oculta). */
    void setSegundos(int segundos) {
        this.segundos = segundos;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int ancho = getWidth();
        int alto = getHeight();
        pintarTapete(g, ancho, alto);
        if (mesa == null) {
            g.setColor(TEXTO);
            g.setFont(TITULO);
            centrado(g, "No estás en ninguna partida", ancho / 2, alto / 2 - 12);
            g.setFont(NORMAL);
            centrado(g, "Ve a la pestaña «Partidas» para crear una o unirte a una existente", ancho / 2, alto / 2 + 14);
        } else {
            pintarCabecera(g, ancho);
            pintarCrupier(g, ancho);
            pintarJugadores(g, ancho, alto);
        }
        g.dispose();
    }

    private void pintarTapete(Graphics2D g, int ancho, int alto) {
        float radio = Math.max(ancho, alto);
        g.setPaint(new RadialGradientPaint(ancho / 2f, alto * 0.35f, radio,
                new float[]{0f, 1f}, new Color[]{new Color(28, 128, 70), new Color(8, 60, 32)}));
        g.fillRect(0, 0, ancho, alto);
        g.setColor(new Color(255, 230, 160, 70));
        g.setStroke(new BasicStroke(2f));
        g.drawArc(ancho / 2 - ancho / 3, -alto / 2, 2 * ancho / 3, (int) (alto * 1.05), 200, 140);
        g.setFont(LEYENDA);
        centrado(g, "BLACKJACK PAGA 3 A 2", ancho / 2, (int) (alto * 0.47));
        g.setFont(NORMAL);
        centrado(g, "El crupier pide con 16 y se planta con 17", ancho / 2, (int) (alto * 0.47) + 18);
    }

    private void pintarCabecera(Graphics2D g, int ancho) {
        g.setColor(TEXTO);
        g.setFont(TITULO);
        g.drawString("Partida " + mesa.id() + " · " + mesa.nombre(), 16, 26);
        g.setFont(NORMAL);
        g.setColor(TEXTO_SUAVE);
        String ronda = mesa.ronda() == 0 ? "Sin empezar" : "Ronda " + mesa.ronda() + " de " + mesa.rondasTotales();
        g.drawString(ronda + " · " + mesa.estado().getDescripcion() + " · Apuestas de " + mesa.apuestaMinima()
                + " a " + mesa.apuestaMaxima(), 16, 46);
        if (segundos >= 0 && (mesa.estado() == EstadoPartida.APUESTAS || mesa.estado() == EstadoPartida.TURNO_JUGADORES)) {
            String texto = "Tiempo: " + segundos + " s";
            g.setFont(NEGRITA);
            int w = g.getFontMetrics().stringWidth(texto) + 20;
            g.setColor(segundos <= 5 ? new Color(190, 40, 40) : new Color(0, 0, 0, 110));
            g.fillRoundRect(ancho - w - 14, 12, w, 26, 14, 14);
            g.setColor(TEXTO);
            g.drawString(texto, ancho - w - 4, 30);
        }
    }

    private void pintarCrupier(Graphics2D g, int ancho) {
        ManoDTO crupier = mesa.crupier();
        int y = 78;
        g.setFont(NEGRITA);
        g.setColor(DORADO);
        centrado(g, "CRUPIER", ancho / 2, y - 8);
        int numero = crupier.cartas().size() + crupier.cartasOcultas();
        if (numero == 0) {
            g.setFont(NORMAL);
            g.setColor(TEXTO_SUAVE);
            centrado(g, mesa.estado() == EstadoPartida.ESPERANDO_JUGADORES ? "Esperando a que empiece la partida"
                    : "Esperando las apuestas", ancho / 2, y + 40);
            return;
        }
        int anchoMano = DibujoCartas.ANCHO + (numero - 1) * DibujoCartas.SOLAPE;
        int x = ancho / 2 - anchoMano / 2;
        pintarCartas(g, crupier.cartas(), crupier.cartasOcultas(), x, y);
        String valor = crupier.cartasOcultas() > 0 ? String.valueOf(crupier.valor()) + " + ?" : String.valueOf(crupier.valor());
        pintarPastilla(g, valor, x + anchoMano + 10, y + DibujoCartas.ALTO / 2 - 11,
                crupier.estado() == EstadoMano.PASADA ? new Color(170, 30, 30) : new Color(0, 0, 0, 150));
        if (crupier.estado() == EstadoMano.PASADA) {
            g.setColor(ROJO_KO);
            g.setFont(NEGRITA);
            centrado(g, "¡SE PASA!", ancho / 2, y + DibujoCartas.ALTO + 18);
        } else if (crupier.estado() == EstadoMano.BLACKJACK) {
            g.setColor(DORADO);
            g.setFont(NEGRITA);
            centrado(g, "BLACKJACK", ancho / 2, y + DibujoCartas.ALTO + 18);
        }
    }

    private void pintarJugadores(Graphics2D g, int ancho, int alto) {
        List<AsientoDTO> jugadores = mesa.jugadores();
        int n = Math.max(1, jugadores.size());
        int anchoAsiento = (ancho - 20) / n;
        int arriba = Math.max(250, alto - 300);
        for (int i = 0; i < jugadores.size(); i++) {
            pintarAsiento(g, jugadores.get(i), 10 + i * anchoAsiento, arriba, anchoAsiento, alto - arriba - 10);
        }
    }

    private void pintarAsiento(Graphics2D g, AsientoDTO a, int x, int y, int ancho, int alto) {
        boolean tieneTurno = a.jugador().equalsIgnoreCase(mesa.turnoDe());
        boolean soyYo = a.jugador().equalsIgnoreCase(yo);
        g.setColor(soyYo ? new Color(10, 40, 80, 120) : new Color(0, 0, 0, 80));
        g.fillRoundRect(x + 5, y, ancho - 10, alto, 18, 18);
        g.setStroke(new BasicStroke(tieneTurno ? 3f : 1f));
        g.setColor(tieneTurno ? DORADO : new Color(255, 255, 255, 60));
        g.drawRoundRect(x + 5, y, ancho - 10, alto, 18, 18);

        int centro = x + ancho / 2;
        g.setFont(NEGRITA);
        g.setColor(tieneTurno ? DORADO : TEXTO);
        centrado(g, a.jugador() + (soyYo ? " (tú)" : "") + (a.anfitrion() ? " ★" : ""), centro, y + 22);
        g.setFont(NORMAL);
        g.setColor(TEXTO_SUAVE);
        centrado(g, "Fichas: " + a.fichas(), centro, y + 40);

        String situacion = situacion(a);
        if (situacion != null) {
            g.setColor(a.abandonado() ? ROJO_KO : TEXTO_SUAVE);
            centrado(g, situacion, centro, y + 90);
            return;
        }
        int filaY = y + 52;
        for (int i = 0; i < a.manos().size(); i++) {
            ManoDTO mano = a.manos().get(i);
            boolean manoActiva = tieneTurno && mesa.manoEnJuego() == i + 1;
            pintarMano(g, mano, centro, filaY, manoActiva && a.manos().size() > 1);
            filaY += DibujoCartas.ALTO + 40;
        }
    }

    /** Texto en lugar de las cartas cuando el jugador no tiene mano en esta ronda. */
    private String situacion(AsientoDTO a) {
        if (a.abandonado()) {
            return "Ha abandonado la partida";
        }
        if (!a.manos().isEmpty() && a.manos().get(0).apuesta() > 0 && !a.manos().get(0).cartas().isEmpty()) {
            return null;
        }
        if (a.sinFichas()) {
            return "Sin fichas";
        }
        return switch (mesa.estado()) {
            case ESPERANDO_JUGADORES -> "Esperando el inicio";
            case APUESTAS -> a.haApostado() ? "Apuesta: " + a.manos().get(0).apuesta() : "Pensando su apuesta...";
            case TURNO_JUGADORES, FIN_RONDA -> "No juega esta ronda";
            default -> "";
        };
    }

    private void pintarMano(Graphics2D g, ManoDTO mano, int centro, int y, boolean resaltar) {
        int numero = mano.cartas().size();
        int anchoMano = DibujoCartas.ANCHO + Math.max(0, numero - 1) * DibujoCartas.SOLAPE;
        int x = centro - anchoMano / 2 - 14;
        if (resaltar) {
            g.setColor(DORADO);
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(x - 5, y - 4, anchoMano + 10, DibujoCartas.ALTO + 8, 12, 12);
        }
        pintarCartas(g, mano.cartas(), 0, x, y);
        Color fondo = switch (mano.estado()) {
            case PASADA -> new Color(170, 30, 30);
            case BLACKJACK -> new Color(160, 120, 10);
            default -> new Color(0, 0, 0, 150);
        };
        pintarPastilla(g, String.valueOf(mano.valor()), x + anchoMano + 8, y + DibujoCartas.ALTO / 2 - 11, fondo);

        String pie = "Apuesta " + mano.apuesta() + (mano.doblada() ? " (doblada)" : "");
        g.setFont(NORMAL);
        g.setColor(TEXTO_SUAVE);
        centrado(g, pie, centro, y + DibujoCartas.ALTO + 16);
        String etiqueta = etiqueta(mano);
        if (etiqueta != null) {
            g.setFont(NEGRITA);
            g.setColor(colorResultado(mano));
            centrado(g, etiqueta, centro, y + DibujoCartas.ALTO + 32);
        }
    }

    private static String etiqueta(ManoDTO mano) {
        if (mano.resultado() != null) {
            String ganancia = mano.ganancia() > 0 ? " +" + mano.ganancia() : mano.ganancia() < 0 ? " " + mano.ganancia() : "";
            return mano.resultado() + ganancia;
        }
        return switch (mano.estado()) {
            case PASADA -> "¡SE PASA!";
            case BLACKJACK -> "BLACKJACK";
            case PLANTADA -> "Plantada";
            default -> null;
        };
    }

    private static Color colorResultado(ManoDTO mano) {
        ResultadoMano r = mano.resultado();
        if (r == null) {
            return mano.estado() == EstadoMano.PASADA ? ROJO_KO
                    : mano.estado() == EstadoMano.BLACKJACK ? DORADO : TEXTO_SUAVE;
        }
        return switch (r) {
            case BLACKJACK -> DORADO;
            case GANA -> VERDE_OK;
            case EMPATE -> TEXTO;
            case PIERDE, ABANDONO -> ROJO_KO;
        };
    }

    private static void pintarCartas(Graphics2D g, List<Carta> cartas, int ocultas, int x, int y) {
        int posicion = x;
        for (Carta carta : cartas) {
            DibujoCartas.anverso(g, carta, posicion, y);
            posicion += DibujoCartas.SOLAPE;
        }
        for (int i = 0; i < ocultas; i++) {
            DibujoCartas.reverso(g, posicion, y);
            posicion += DibujoCartas.SOLAPE;
        }
    }

    private static void pintarPastilla(Graphics2D g, String texto, int x, int y, Color fondo) {
        g.setFont(NEGRITA);
        FontMetrics fm = g.getFontMetrics();
        int w = Math.max(28, fm.stringWidth(texto) + 14);
        g.setColor(fondo);
        g.fillRoundRect(x, y, w, 22, 22, 22);
        g.setColor(Color.WHITE);
        g.drawString(texto, x + (w - fm.stringWidth(texto)) / 2, y + 16);
    }

    private static void centrado(Graphics2D g, String texto, int centroX, int baseY) {
        g.drawString(texto, centroX - g.getFontMetrics().stringWidth(texto) / 2, baseY);
    }
}
