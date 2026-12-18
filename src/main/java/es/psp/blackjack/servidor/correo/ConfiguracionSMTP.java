package es.psp.blackjack.servidor.correo;

/**
 * Parámetros del servidor SMTP. Se leen de servidor.properties (claves smtp.*);
 * la contraseña puede darse con la variable de entorno BLACKJACK_SMTP_CONTRASENA
 * para no escribirla nunca en un fichero del proyecto.
 *
 * @param activado   si es false no se envía ningún correo
 * @param servidor   por ejemplo smtp.gmail.com
 * @param puerto     587 con STARTTLS, 465 con SSL, 25 sin cifrado
 * @param usuario    cuenta de correo de prueba creada para el proyecto
 * @param contrasena contraseña de aplicación de esa cuenta
 * @param seguridad  tipo de cifrado de la conexión
 * @param remitente  dirección que aparece como remitente
 */
public record ConfiguracionSMTP(boolean activado, String servidor, int puerto, String usuario, String contrasena,
                                Seguridad seguridad, String remitente) {

    /** Tipo de seguridad de la conexión SMTP. */
    public enum Seguridad {
        /** Sin cifrado (solo para servidores de prueba locales). */
        NINGUNA,
        /** Empieza en claro y se cifra con el comando STARTTLS (puerto 587). */
        STARTTLS,
        /** Conexión cifrada con SSL/TLS desde el principio (puerto 465). */
        SSL
    }

    /** No muestra la contraseña en los registros. */
    @Override
    public String toString() {
        if (!activado) {
            return "desactivado";
        }
        String cuenta = usuario == null || usuario.isBlank() ? "sin autenticación" : "usuario " + usuario;
        return servidor + ":" + puerto + " (" + seguridad + ", " + cuenta + ")";
    }
}
