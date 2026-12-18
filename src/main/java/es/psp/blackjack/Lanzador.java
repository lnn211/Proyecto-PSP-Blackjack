package es.psp.blackjack;

import es.psp.blackjack.cliente.consola.ClienteJuego;
import es.psp.blackjack.cliente.swing.ClienteSwing;
import es.psp.blackjack.servidor.ServidorBlackjack;

import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.Locale;

/**
 * Punto de entrada del JAR: elige qué aplicación arrancar.
 * <pre>
 * java -jar blackjack.jar servidor [fichero.properties]
 * java -jar blackjack.jar consola [--ascii]
 * java -jar blackjack.jar swing
 * </pre>
 * Sin argumentos abre el cliente gráfico (por ejemplo, al hacer doble clic en el JAR).
 */
public final class Lanzador {

    private Lanzador() {
    }

    public static void main(String[] args) {
        String modo = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        String[] resto = args.length == 0 ? args : Arrays.copyOfRange(args, 1, args.length);
        switch (modo) {
            case "servidor" -> ServidorBlackjack.main(resto);
            case "consola", "cliente" -> ClienteJuego.main(resto);
            case "swing", "grafico" -> ClienteSwing.main(resto);
            case "" -> {
                if (GraphicsEnvironment.isHeadless()) {
                    mostrarUso();
                } else {
                    ClienteSwing.main(resto);
                }
            }
            default -> {
                mostrarUso();
                System.exit(1);
            }
        }
    }

    private static void mostrarUso() {
        System.out.println("""
                Uso:
                  java -jar blackjack.jar servidor [fichero.properties]   Servidor TCP (60000) + HTTP (8080)
                  java -jar blackjack.jar consola [--ascii]              Cliente de consola
                  java -jar blackjack.jar swing                          Cliente gráfico""");
    }
}
