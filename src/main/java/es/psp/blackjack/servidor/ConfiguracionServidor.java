package es.psp.blackjack.servidor;

import es.psp.blackjack.servidor.correo.ConfiguracionSMTP;
import es.psp.blackjack.servidor.juego.ReglasPartida;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * Configuración del servidor, leída de un fichero de propiedades (por defecto
 * servidor.properties en la carpeta desde la que se lanza el servidor).
 * <p>
 * Cualquier clave se puede sobrescribir al arrancar con -Dclave=valor, por
 * ejemplo {@code -Dpuerto.tcp=60001}. Si falta una clave se usa su valor por defecto.
 *
 * @param origen de dónde se ha leído la configuración (para el registro)
 */
public record ConfiguracionServidor(int puertoTcp, int puertoHttp, int maxConexiones, int hilosHttp,
                                    int maxPartidasActivas, int maxRondas, ReglasPartida reglas,
                                    boolean persistenciaActivada, String ficheroBaseDatos, ConfiguracionSMTP smtp,
                                    String origen) {

    public static final String FICHERO_POR_DEFECTO = "servidor.properties";
    public static final String VARIABLE_CONTRASENA_SMTP = "BLACKJACK_SMTP_CONTRASENA";

    /**
     * Lee la configuración.
     *
     * @param ruta fichero de propiedades; si es null se usa servidor.properties
     * @throws IllegalArgumentException si algún valor no es válido
     */
    public static ConfiguracionServidor cargar(String ruta) throws IOException {
        Path fichero = Path.of(ruta == null ? FICHERO_POR_DEFECTO : ruta);
        Properties p = new Properties();
        String origen;
        if (Files.isRegularFile(fichero)) {
            try (Reader lector = Files.newBufferedReader(fichero, StandardCharsets.UTF_8)) {
                p.load(lector);
            }
            origen = fichero.toAbsolutePath().normalize().toString();
        } else if (ruta != null) {
            throw new IOException("No existe el fichero de configuración " + fichero.toAbsolutePath());
        } else {
            origen = "valores por defecto (no hay " + FICHERO_POR_DEFECTO + " en " + Path.of("").toAbsolutePath() + ")";
        }
        // Las propiedades del sistema (-Dclave=valor) tienen prioridad sobre el fichero
        for (String clave : System.getProperties().stringPropertyNames()) {
            if (clave.startsWith("puerto.") || clave.startsWith("servidor.") || clave.startsWith("http.")
                    || clave.startsWith("partida") || clave.startsWith("bd.") || clave.startsWith("smtp.")) {
                p.setProperty(clave, System.getProperty(clave));
            }
        }

        ReglasPartida reglas = new ReglasPartida(
                entero(p, "partida.max.jugadores", 5),
                entero(p, "partida.rondas", 5),
                entero(p, "partida.fichas.iniciales", 1000),
                entero(p, "partida.apuesta.minima", 10),
                entero(p, "partida.apuesta.maxima", 500),
                entero(p, "partida.mazos", 6),
                entero(p, "partida.segundos.apuesta", 30),
                entero(p, "partida.segundos.turno", 30),
                entero(p, "partida.pausa.entre.rondas.ms", 4000));

        String contrasenaEntorno = System.getenv(VARIABLE_CONTRASENA_SMTP);
        ConfiguracionSMTP smtp = new ConfiguracionSMTP(
                booleano(p, "smtp.activado", false),
                texto(p, "smtp.servidor", "smtp.gmail.com"),
                entero(p, "smtp.puerto", 587),
                texto(p, "smtp.usuario", ""),
                contrasenaEntorno != null && !contrasenaEntorno.isBlank() ? contrasenaEntorno
                        : texto(p, "smtp.contrasena", ""),
                seguridad(texto(p, "smtp.seguridad", "STARTTLS")),
                texto(p, "smtp.remitente", texto(p, "smtp.usuario", "")));

        ConfiguracionServidor config = new ConfiguracionServidor(
                entero(p, "puerto.tcp", 60000),
                entero(p, "puerto.http", 8080),
                entero(p, "servidor.max.conexiones", 50),
                entero(p, "http.hilos", 8),
                entero(p, "partidas.max.activas", 5),
                entero(p, "partida.rondas.maximo", 20),
                reglas,
                booleano(p, "bd.activada", true),
                texto(p, "bd.fichero", "blackjack.db"),
                smtp,
                origen);
        config.validar();
        return config;
    }

    private void validar() {
        validarPuerto(puertoTcp, "puerto.tcp");
        validarPuerto(puertoHttp, "puerto.http");
        if (puertoTcp == puertoHttp) {
            throw new IllegalArgumentException("Los puertos TCP y HTTP deben ser distintos");
        }
        if (maxConexiones < 1 || hilosHttp < 1 || maxPartidasActivas < 1) {
            throw new IllegalArgumentException("servidor.max.conexiones, http.hilos y partidas.max.activas deben ser >= 1");
        }
        if (maxRondas < reglas.rondas()) {
            throw new IllegalArgumentException("partida.rondas.maximo no puede ser menor que partida.rondas");
        }
        if (smtp.activado() && (smtp.servidor().isBlank() || smtp.remitente().isBlank())) {
            throw new IllegalArgumentException("Con smtp.activado=true hay que indicar smtp.servidor y smtp.remitente");
        }
    }

    private static void validarPuerto(int puerto, String clave) {
        if (puerto < 1 || puerto > 65535) {
            throw new IllegalArgumentException(clave + " debe estar entre 1 y 65535");
        }
    }

    private static String texto(Properties p, String clave, String porDefecto) {
        return p.getProperty(clave, porDefecto).trim();
    }

    private static int entero(Properties p, String clave, int porDefecto) {
        String valor = p.getProperty(clave);
        if (valor == null || valor.isBlank()) {
            return porDefecto;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("El valor de '" + clave + "' no es un número entero: " + valor);
        }
    }

    private static boolean booleano(Properties p, String clave, boolean porDefecto) {
        String valor = p.getProperty(clave);
        return valor == null || valor.isBlank() ? porDefecto : Boolean.parseBoolean(valor.trim());
    }

    private static ConfiguracionSMTP.Seguridad seguridad(String valor) {
        try {
            return ConfiguracionSMTP.Seguridad.valueOf(valor.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("smtp.seguridad debe ser NINGUNA, STARTTLS o SSL (es '" + valor + "')");
        }
    }
}
