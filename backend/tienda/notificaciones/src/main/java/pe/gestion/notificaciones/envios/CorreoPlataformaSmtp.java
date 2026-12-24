package pe.gestion.notificaciones.envios;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import pe.gestion.compartido.api.CorreoPlataforma;

/** Correo de la plataforma por el mismo servidor y remitente que los resúmenes de avisos. */
@Component
public class CorreoPlataformaSmtp implements CorreoPlataforma {

    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;

    CorreoPlataformaSmtp(ObjectProvider<JavaMailSender> correo,
                         @Value("${app.notificaciones.correo.remitente:}") String remitente) {
        this.correo = correo;
        this.remitente = remitente;
    }

    @Override
    public boolean configurado() {
        return correo.getIfAvailable() != null && remitente != null && !remitente.isBlank();
    }

    @Override
    public void enviar(String para, String asunto, String texto, String html) {
        JavaMailSender sender = correo.getIfAvailable();
        if (sender == null || !configurado()) {
            throw new IllegalStateException("Correo de la plataforma no configurado");
        }
        try {
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
            h.setFrom(remitente);
            h.setTo(para);
            h.setSubject(asunto);
            h.setText(texto, html);
            sender.send(m);
        } catch (MessagingException e) {
            throw new IllegalStateException("Correo inválido: " + e.getMessage(), e);
        }
    }
}
