package es.psp.blackjack.cliente.swing;

import es.psp.blackjack.comun.modelo.Carta;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;

/**
 * Dibuja las cartas con Java2D (sin imágenes): anverso con el valor y el palo,
 * y reverso para la carta tapada del crupier.
 */
final class DibujoCartas {

    static final int ANCHO = 56;
    static final int ALTO = 80;
    /** Desplazamiento horizontal entre cartas de una misma mano (se solapan). */
    static final int SOLAPE = 22;

    private static final Color ROJO = new Color(196, 22, 28);
    private static final Color NEGRO = new Color(25, 25, 25);
    private static final Font FUENTE_VALOR = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    private static final Font FUENTE_PALO_PEQUENO = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font FUENTE_PALO_GRANDE = new Font(Font.SANS_SERIF, Font.PLAIN, 30);

    private DibujoCartas() {
    }

    /** Dibuja una carta boca arriba con la esquina superior izquierda en (x, y). */
    static void anverso(Graphics2D g, Carta carta, int x, int y) {
        Shape forma = new RoundRectangle2D.Float(x, y, ANCHO, ALTO, 9, 9);
        sombra(g, x, y);
        g.setColor(Color.WHITE);
        g.fill(forma);
        g.setColor(new Color(150, 150, 150));
        g.setStroke(new BasicStroke(1f));
        g.draw(forma);

        g.setColor(carta.palo().esRojo() ? ROJO : NEGRO);
        g.setFont(FUENTE_VALOR);
        g.drawString(carta.rango().getSimbolo(), x + 5, y + 17);
        g.setFont(FUENTE_PALO_PEQUENO);
        g.drawString(carta.palo().getSimbolo(), x + 6, y + 31);

        g.setFont(FUENTE_PALO_GRANDE);
        FontMetrics fm = g.getFontMetrics();
        String palo = carta.palo().getSimbolo();
        g.drawString(palo, x + (ANCHO - fm.stringWidth(palo)) / 2 + 6, y + ALTO / 2 + 18);

        g.setFont(FUENTE_VALOR);
        fm = g.getFontMetrics();
        String valor = carta.rango().getSimbolo();
        g.drawString(valor, x + ANCHO - fm.stringWidth(valor) - 5, y + ALTO - 7);
    }

    /** Dibuja una carta boca abajo. */
    static void reverso(Graphics2D g, int x, int y) {
        Shape forma = new RoundRectangle2D.Float(x, y, ANCHO, ALTO, 9, 9);
        sombra(g, x, y);
        g.setPaint(new GradientPaint(x, y, new Color(36, 64, 140), x + ANCHO, y + ALTO, new Color(18, 36, 92)));
        g.fill(forma);
        g.setColor(Color.WHITE);
        g.draw(forma);
        g.setColor(new Color(255, 255, 255, 70));
        g.drawRoundRect(x + 5, y + 5, ANCHO - 10, ALTO - 10, 6, 6);
        Shape clipAnterior = g.getClip();
        g.clipRect(x + 5, y + 5, ANCHO - 10, ALTO - 10);
        for (int d = -ALTO; d < ANCHO + ALTO; d += 8) {
            g.drawLine(x + d, y, x + d + ALTO, y + ALTO);
        }
        g.setClip(clipAnterior);
    }

    private static void sombra(Graphics2D g, int x, int y) {
        g.setColor(new Color(0, 0, 0, 60));
        g.fillRoundRect(x + 2, y + 3, ANCHO, ALTO, 9, 9);
    }
}
