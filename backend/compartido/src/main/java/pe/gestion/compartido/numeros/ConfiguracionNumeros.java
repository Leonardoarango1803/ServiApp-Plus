package pe.gestion.compartido.numeros;

import java.math.BigDecimal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.module.SimpleModule;

/**
 * Aplica {@link NumerosAcotados} a los decimales de los cuerpos JSON (Spring Boot registra el módulo en el
 * {@code ObjectMapper} de la aplicación) y a los parámetros de consulta y de ruta de Spring MVC.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionNumeros implements WebMvcConfigurer {

    @Bean
    public Module moduloNumerosAcotados() {
        return new SimpleModule("NumerosAcotados").addDeserializer(BigDecimal.class, new DeserializadorDecimalAcotado());
    }

    @Override
    public void addFormatters(FormatterRegistry registry) {
        // El par exacto String → BigDecimal tiene prioridad sobre el genérico String → Number de Spring.
        registry.addConverter(new DecimalDesdeTexto());
    }

    /** Conversor de parámetros; una clase y no una lambda, para que Spring conozca los tipos. */
    static final class DecimalDesdeTexto implements Converter<String, BigDecimal> {
        @Override
        public BigDecimal convert(String texto) {
            return texto.isBlank() ? null : NumerosAcotados.leer(texto);
        }
    }
}
