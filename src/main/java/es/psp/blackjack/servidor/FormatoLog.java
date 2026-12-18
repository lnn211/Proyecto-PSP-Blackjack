package es.psp.blackjack.servidor;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Registro (log) del servidor en una línea por evento:
 * {@code [17:30:05] INFO    ManejadorJugador     ana (127.0.0.1:51234) -> {"tipo":"JUGADA",...}}
 */
public final class FormatoLog extends Formatter {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public String format(LogRecord registro) {
        String hora = LocalTime.ofInstant(registro.getInstant(), ZoneId.systemDefault()).format(HORA);
        String nombre = registro.getLoggerName() == null ? "" : registro.getLoggerName();
        String clase = nombre.substring(nombre.lastIndexOf('.') + 1);
        StringBuilder linea = new StringBuilder()
                .append('[').append(hora).append("] ")
                .append(String.format("%-7s %-20s ", registro.getLevel().getName(), clase))
                .append(formatMessage(registro))
                .append(System.lineSeparator());
        if (registro.getThrown() != null) {
            StringWriter traza = new StringWriter();
            registro.getThrown().printStackTrace(new PrintWriter(traza));
            linea.append(traza);
        }
        return linea.toString();
    }

    /** Sustituye la configuración de java.util.logging por una salida por consola con este formato. */
    public static void configurar(Level nivel) {
        LogManager.getLogManager().reset();
        Logger raiz = Logger.getLogger("");
        Handler consola = new Handler() {
            @Override
            public void publish(LogRecord registro) {
                if (isLoggable(registro)) {
                    System.out.print(getFormatter().format(registro));   // System.out respeta la codificación de la consola
                }
            }

            @Override
            public void flush() {
                System.out.flush();
            }

            @Override
            public void close() {
                flush();
            }
        };
        consola.setFormatter(new FormatoLog());
        consola.setLevel(nivel);
        raiz.setLevel(nivel);
        raiz.addHandler(consola);
    }
}
