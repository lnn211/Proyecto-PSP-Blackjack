package es.psp.blackjack.servidor.correo;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.util.Date;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Envío de correos por SMTP con Jakarta Mail.
 * <p>
 * Los correos se envían en un hilo propio ("envio-correo"): conectar con un
 * servidor SMTP puede tardar segundos o fallar por tiempo de espera, y eso no
 * debe frenar nunca el juego. Si el envío falla, solo se anota en el registro
 * del servidor; la partida y el resto de jugadores no se ven afectados.
 */
public class ServicioCorreo implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ServicioCorreo.class.getName());
    private static final String TIEMPO_ESPERA_MS = "10000";

    private final ConfiguracionSMTP config;
    private final Session sesion;
    private final ExecutorService hiloEnvio = Executors.newSingleThreadExecutor(tarea -> {
        Thread hilo = new Thread(tarea, "envio-correo");
        hilo.setDaemon(true);
        return hilo;
    });

    public ServicioCorreo(ConfiguracionSMTP config) {
        this.config = config;
        this.sesion = config.activado() ? crearSesion(config) : null;
    }

    /** Prepara la sesión de Jakarta Mail con los parámetros de conexión. */
    private static Session crearSesion(ConfiguracionSMTP c) {
        Properties props = new Properties();
        props.put("mail.smtp.host", c.servidor());
        props.put("mail.smtp.port", String.valueOf(c.puerto()));
        props.put("mail.smtp.connectiontimeout", TIEMPO_ESPERA_MS);
        props.put("mail.smtp.timeout", TIEMPO_ESPERA_MS);
        props.put("mail.smtp.writetimeout", TIEMPO_ESPERA_MS);
        boolean conUsuario = c.usuario() != null && !c.usuario().isBlank();
        props.put("mail.smtp.auth", String.valueOf(conUsuario));
        switch (c.seguridad()) {
            case STARTTLS -> {
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.starttls.required", "true");
            }
            case SSL -> props.put("mail.smtp.ssl.enable", "true");
            case NINGUNA -> {
                // Conexión sin cifrar
            }
        }
        Authenticator autenticador = !conUsuario ? null : new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(c.usuario(), c.contrasena());
            }
        };
        return Session.getInstance(props, autenticador);
    }

    public boolean estaActivado() {
        return sesion != null;
    }

    /**
     * Encola un correo para enviarlo en el hilo de correo. Vuelve inmediatamente.
     *
     * @return se completa con true si el correo se envió
     */
    public Future<Boolean> enviarEnSegundoPlano(String destinatario, String asunto, String cuerpo) {
        if (!estaActivado()) {
            return CompletableFuture.completedFuture(false);
        }
        return hiloEnvio.submit(() -> enviar(destinatario, asunto, cuerpo));
    }

    /** Envía el correo (bloquea hasta que el servidor SMTP responde o se agota el tiempo). */
    private boolean enviar(String destinatario, String asunto, String cuerpo) {
        try {
            MimeMessage mensaje = new MimeMessage(sesion);
            mensaje.setFrom(new InternetAddress(config.remitente()));
            mensaje.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destinatario, true));
            mensaje.setSubject(asunto, "UTF-8");
            mensaje.setText(cuerpo, "UTF-8");
            mensaje.setSentDate(new Date());
            Transport.send(mensaje);
            LOG.info(() -> "Correo enviado a " + destinatario + ": " + asunto);
            return true;
        } catch (MessagingException e) {
            LOG.warning(() -> "No se pudo enviar el correo a " + destinatario + " (" + config + "): " + e.getMessage());
            return false;
        }
    }

    @Override
    public void close() {
        hiloEnvio.shutdown();
        try {
            if (!hiloEnvio.awaitTermination(5, TimeUnit.SECONDS)) {
                hiloEnvio.shutdownNow();
            }
        } catch (InterruptedException e) {
            hiloEnvio.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
