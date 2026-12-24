package pe.gestion.notificaciones.envios;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import pe.gestion.notificaciones.avisos.AvisosServicio.AvisoVista;

/**
 * Resumen por correo desde el remitente de la plataforma: lista cada aviso con su monto (hasta 50) en texto y HTML
 * simple. Lo configuran {@code spring.mail.*} y {@code app.notificaciones.correo.remitente}.
 */
@Component
@Order(1)
public class CanalCorreo implements CanalEnvio {

    static final int MAXIMO_AVISOS = 50;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;
    private final String urlApp;

    CanalCorreo(ObjectProvider<JavaMailSender> correo,
                @Value("${app.notificaciones.correo.remitente:}") String remitente,
                @Value("${app.notificaciones.url-app:}") String urlApp) {
        this.correo = correo;
        this.remitente = remitente;
        this.urlApp = urlApp;
    }

    @Override public String canal() { return CORREO; }

    @Override
    public boolean configurado() {
        return correo.getIfAvailable() != null && remitente != null && !remitente.isBlank();
    }

    @Override
    public String origen() {
        return Enmascarado.correo(remitente);
    }

    public static String asunto(Resumen r) {
        return "Avisos de " + r.empresa() + ": " + r.vencidos() + " vencido" + (r.vencidos() == 1 ? "" : "s")
                + " y " + r.porVencer() + " por vencer";
    }

    @Override
    public void enviar(Destino destino, Resumen resumen) {
        JavaMailSender sender = correo.getIfAvailable();
        if (sender == null) throw new IllegalStateException("Correo no configurado");
        try {
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
            h.setFrom(remitente);
            h.setTo(destino.direccion());
            h.setSubject(asunto(resumen));
            h.setText(texto(destino, resumen), html(destino, resumen));
            sender.send(m);
        } catch (MessagingException e) {
            throw new IllegalStateException("Correo inválido: " + e.getMessage(), e);
        }
    }

    public String texto(Destino d, Resumen r) {
        StringBuilder s = new StringBuilder();
        s.append("Hola ").append(d.nombre()).append(",\n\n");
        s.append("Estos son tus avisos de ").append(r.empresa()).append(" al ").append(r.fecha().format(FECHA))
                .append(":\n\n");
        List<AvisoVista> lista = r.avisos();
        lista.stream().limit(MAXIMO_AVISOS).forEach(a -> s.append("- ").append(linea(a)).append('\n'));
        if (lista.size() > MAXIMO_AVISOS) s.append("y ").append(lista.size() - MAXIMO_AVISOS).append(" más\n");
        if (urlApp != null && !urlApp.isBlank()) s.append("\nRevísalos en ").append(urlApp).append('\n');
        return s.toString();
    }

    public String html(Destino d, Resumen r) {
        StringBuilder s = new StringBuilder("<html><body>");
        s.append("<p>Hola ").append(e(d.nombre())).append(",</p>");
        s.append("<p>Estos son tus avisos de <strong>").append(e(r.empresa())).append("</strong> al ")
                .append(r.fecha().format(FECHA)).append(":</p><ul>");
        List<AvisoVista> lista = r.avisos();
        lista.stream().limit(MAXIMO_AVISOS).forEach(a -> s.append("<li>").append(e(linea(a))).append("</li>"));
        s.append("</ul>");
        if (lista.size() > MAXIMO_AVISOS) s.append("<p>y ").append(lista.size() - MAXIMO_AVISOS).append(" más</p>");
        if (urlApp != null && !urlApp.isBlank()) {
            s.append("<p><a href=\"").append(e(urlApp)).append("\">Ver la bandeja de avisos</a></p>");
        }
        return s.append("</body></html>").toString();
    }

    static String linea(AvisoVista a) {
        StringBuilder s = new StringBuilder();
        s.append(a.vencido() ? "VENCIDO " : "Vence ").append(a.vencimiento().format(FECHA)).append(": ")
                .append(a.titulo());
        if (a.contraparte() != null) s.append(" (").append(a.contraparte()).append(')');
        if (a.monto() != null) s.append(" — S/ ").append(monto(a.monto()));
        return s.toString();
    }

    private static String monto(BigDecimal m) {
        return m.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String e(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
