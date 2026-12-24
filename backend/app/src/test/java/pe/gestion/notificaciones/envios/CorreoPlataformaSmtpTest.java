package pe.gestion.notificaciones.envios;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Cambio corregir-hallazgos-altos-seguridad, tarea 3.2: cuándo el correo de la plataforma está configurado. */
class CorreoPlataformaSmtpTest {

    private static CorreoPlataformaSmtp correo(boolean conServidor, String remitente) {
        StaticListableBeanFactory fabrica = new StaticListableBeanFactory();
        if (conServidor) fabrica.addBean("correo", new JavaMailSenderImpl());
        return new CorreoPlataformaSmtp(fabrica.getBeanProvider(JavaMailSender.class), remitente);
    }

    @Test
    void configuradoConServidorYRemitente() {
        assertThat(correo(true, "avisos@plataforma.test").configurado()).isTrue();
        assertThat(correo(true, "").configurado()).isFalse();
        assertThat(correo(true, null).configurado()).isFalse();
        assertThat(correo(false, "avisos@plataforma.test").configurado()).isFalse();
    }
}
