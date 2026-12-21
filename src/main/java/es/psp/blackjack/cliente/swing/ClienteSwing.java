package es.psp.blackjack.cliente.swing;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Cliente gráfico (Swing) del Blackjack (ampliación).
 * Uso: {@code java -jar blackjack.jar swing}
 */
public final class ClienteSwing {

    private ClienteSwing() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            usarAspectoNimbus();
            new VentanaPrincipal().setVisible(true);
        });
    }

    private static void usarAspectoNimbus() {
        try {
            for (UIManager.LookAndFeelInfo aspecto : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(aspecto.getName())) {
                    UIManager.setLookAndFeel(aspecto.getClassName());
                    return;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
            // Se queda el aspecto por defecto
        }
    }
}
