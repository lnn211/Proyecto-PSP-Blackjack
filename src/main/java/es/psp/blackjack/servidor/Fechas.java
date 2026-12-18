package es.psp.blackjack.servidor;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Formato común de fechas del servidor (texto legible y ordenable: 2026-12-18 17:30:05). */
public final class Fechas {

    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Fechas() {
    }

    /** Fecha y hora actuales como texto. */
    public static String ahora() {
        return LocalDateTime.now().format(FORMATO);
    }
}
