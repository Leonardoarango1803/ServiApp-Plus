package pe.gestion.compartido.numeros;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;

/**
 * Cambio acotar-numeros-en-solicitudes, tarea 1.5: límite común de los números decimales (30 dígitos, escala entre -30
 * y 30, 100 caracteres) y su deserializador para Jackson.
 */
class NumerosAcotadosTest {

    record Linea(BigDecimal precio) {}

    record Cuerpo(List<Linea> lineas) {}

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new ConfiguracionNumeros().moduloNumerosAcotados());

    @Test
    void bordesDePrecisionYEscala() {
        assertThat(NumerosAcotados.admite(new BigDecimal("0." + "1".repeat(30)))).isTrue();
        assertThat(NumerosAcotados.admite(new BigDecimal("0." + "1".repeat(31)))).isFalse();
        assertThat(NumerosAcotados.admite(new BigDecimal("1E+31"))).isFalse();
        assertThat(NumerosAcotados.admite(new BigDecimal("1E-30"))).isTrue();
        assertThat(NumerosAcotados.admite(new BigDecimal("1E-31"))).isFalse();
        assertThat(NumerosAcotados.admite(null)).isTrue();
    }

    /** Cambio maximo-numeros-en-solicitudes: valor absoluto menor que 10 000 000 000. */
    @Test
    void topeDeValor() {
        assertThat(NumerosAcotados.admite(new BigDecimal("9999999999.999"))).isTrue();
        assertThat(NumerosAcotados.admite(new BigDecimal("-9999999999.999"))).isTrue();
        assertThat(NumerosAcotados.admite(new BigDecimal("10000000000"))).isFalse();
        assertThat(NumerosAcotados.admite(new BigDecimal("-1E+12"))).isFalse();
        assertThat(NumerosAcotados.admite(new BigDecimal("1E+20"))).isFalse();
        assertThat(NumerosAcotados.admite(new BigDecimal("1".repeat(30)))).isFalse();
        assertThatThrownBy(() -> NumerosAcotados.leer("1E+15")).isInstanceOf(NumeroFueraDeLimite.class);
    }

    @Test
    void largoDelTexto() {
        // 100 caracteres caben: ceros a la izquierda no suman precisión.
        String cien = "0".repeat(95) + "12.50";
        assertThat(cien).hasSize(100);
        assertThat(NumerosAcotados.leer(cien)).isEqualByComparingTo("12.50");
        assertThatThrownBy(() -> NumerosAcotados.leer("0" + cien)).isInstanceOf(NumeroFueraDeLimite.class);
        // El texto se mide sin los espacios de alrededor.
        assertThat(NumerosAcotados.leer(" ".repeat(96) + "12.50")).isEqualByComparingTo("12.50");
        // Un texto enorme se rechaza antes de convertirlo, sin el costo cuadrático de BigDecimal.
        long inicio = System.nanoTime();
        assertThatThrownBy(() -> NumerosAcotados.leer("9".repeat(5_000_000))).isInstanceOf(NumeroFueraDeLimite.class);
        assertThat(System.nanoTime() - inicio).isLessThan(100_000_000L);
    }

    @Test
    void exponentesEnormesSeRechazanEnElActo() {
        long inicio = System.nanoTime();
        assertThatThrownBy(() -> NumerosAcotados.leer("1E+999999999")).isInstanceOf(NumeroFueraDeLimite.class);
        assertThatThrownBy(() -> NumerosAcotados.leer("1E-999999999")).isInstanceOf(NumeroFueraDeLimite.class);
        assertThat(System.nanoTime() - inicio).isLessThan(100_000_000L);
    }

    @Test
    void numerosValidos() {
        assertThat(NumerosAcotados.leer("1E+3")).isEqualByComparingTo("1000");
        assertThat(NumerosAcotados.leer(" 12.50 ")).isEqualByComparingTo("12.50");
        assertThat(NumerosAcotados.leer("0")).isEqualByComparingTo("0");
        assertThat(NumerosAcotados.leer("-0.18")).isEqualByComparingTo("-0.18");
    }

    @Test
    void textoQueNoEsNumero() {
        assertThatThrownBy(() -> NumerosAcotados.leer("abc"))
                .isInstanceOf(NumberFormatException.class).isNotInstanceOf(NumeroFueraDeLimite.class);
        assertThatThrownBy(() -> NumerosAcotados.leer(null))
                .isInstanceOf(NumberFormatException.class).isNotInstanceOf(NumeroFueraDeLimite.class);
    }

    @Test
    void mensajeSinElValor() {
        assertThatThrownBy(() -> NumerosAcotados.leer("1E+999999999"))
                .hasMessage(NumeroFueraDeLimite.MENSAJE)
                .hasMessageNotContaining("999999999");
        assertThat(NumeroFueraDeLimite.MENSAJE)
                .isEqualTo("El número excede el límite de 30 dígitos o 30 decimales, o no es menor que 10000000000");
    }

    @Test
    void jacksonRechazaConLaRutaDelCampo() {
        for (String valor : List.of("1E+999999999", "1E-999999999", "\"1E+999999999\"", "1" + "0".repeat(40), "1E+20")) {
            String json = "{\"lineas\":[{\"precio\":" + valor + "}]}";
            assertThatThrownBy(() -> mapper.readValue(json, Cuerpo.class))
                    .as(valor)
                    .isInstanceOfSatisfying(InvalidFormatException.class, e -> {
                        assertThat(e.getCause()).isInstanceOf(NumeroFueraDeLimite.class);
                        assertThat(e.getPath()).hasSize(3);
                        assertThat(e.getPath().get(0).getFieldName()).isEqualTo("lineas");
                        assertThat(e.getPath().get(1).getIndex()).isZero();
                        assertThat(e.getPath().get(2).getFieldName()).isEqualTo("precio");
                        assertThat(e.getValue()).isNull();
                    });
        }
    }

    @Test
    void jacksonAceptaLosNumerosDeSiempre() throws Exception {
        assertThat(mapper.readValue("{\"precio\":12.50}", Linea.class).precio()).isEqualByComparingTo("12.50");
        assertThat(mapper.readValue("{\"precio\":\"1E+3\"}", Linea.class).precio()).isEqualByComparingTo("1000");
        assertThat(mapper.readValue("{\"precio\":7}", Linea.class).precio()).isEqualByComparingTo("7");
        assertThat(mapper.readValue("{\"precio\":null}", Linea.class).precio()).isNull();
        assertThat(mapper.readValue("{}", Linea.class).precio()).isNull();
    }

    @Test
    void convertValueDesdeUnMapaConDouble() {
        // Los simuladores reciben Map<String, Object>, donde los números son Double, y lo convierten al tipo final.
        assertThatThrownBy(() -> mapper.convertValue(java.util.Map.of("precio", 1e-300), Linea.class))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(mapper.convertValue(java.util.Map.of("precio", 12.5), Linea.class).precio())
                .isEqualByComparingTo("12.5");
    }
}
