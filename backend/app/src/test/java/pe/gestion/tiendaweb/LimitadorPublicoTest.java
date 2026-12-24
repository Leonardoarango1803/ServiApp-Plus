package pe.gestion.tiendaweb;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.tiendaweb.proteccion.LimitadorPublico;

/** Cambio corregir-hallazgos-bajos-seguridad, tarea 7.1: intentos de seguimiento y límite de imágenes. */
class LimitadorPublicoTest {

    private static LimitadorPublico limitador(Map<String, Integer> limites) {
        Parametros p = Mockito.mock(Parametros.class, Mockito.CALLS_REAL_METHODS);
        Mockito.doAnswer(i -> Optional.ofNullable(limites.get((String) i.getArgument(0))).map(Object::toString))
                .when(p).valor(ArgumentMatchers.anyString(), ArgumentMatchers.any());
        return new LimitadorPublico(p);
    }

    private static boolean permitido(Runnable accion) {
        try {
            accion.run();
            return true;
        } catch (ErrorNegocio e) {
            assertThat(e.codigo()).isEqualTo("DEMASIADAS_SOLICITUDES");
            return false;
        }
    }

    @Test
    void elIntentoSeDescuentaAntesYSeDevuelveSiElCodigoEsCorrecto() {
        LimitadorPublico l = limitador(Map.of(LimitadorPublico.SEGUIMIENTO_HORA, 3));
        String ip = "198.51.100.20";
        // Códigos correctos: cada intento se devuelve y no se gasta.
        for (int i = 0; i < 20; i++) {
            assertThat(permitido(() -> l.intentoSeguimiento(ip))).isTrue();
            l.devolverIntento(ip);
        }
        // Devolver de más no pasa de la capacidad.
        l.devolverIntento(ip);
        l.devolverIntento(ip);
        for (int i = 0; i < 3; i++) assertThat(permitido(() -> l.intentoSeguimiento(ip))).isTrue();
        assertThat(permitido(() -> l.intentoSeguimiento(ip))).isFalse();
        // Otra IP conserva sus intentos.
        assertThat(permitido(() -> l.intentoSeguimiento("198.51.100.21"))).isTrue();
    }

    @Test
    void lasImagenesNoGastanLasConsultas() {
        LimitadorPublico l = limitador(Map.of(LimitadorPublico.IMAGENES_MINUTO, 5, LimitadorPublico.CONSULTAS_MINUTO, 2));
        String ip = "198.51.100.30";
        for (int i = 0; i < 5; i++) assertThat(permitido(() -> l.imagen(ip))).isTrue();
        assertThat(permitido(() -> l.imagen(ip))).isFalse();
        assertThat(permitido(() -> l.consulta(ip))).isTrue();
        assertThat(permitido(() -> l.consulta(ip))).isTrue();
        assertThat(permitido(() -> l.consulta(ip))).isFalse();
    }

    @Test
    void sinParametroLasImagenesUsan600PorMinuto() {
        LimitadorPublico l = limitador(Map.of());
        String ip = "198.51.100.40";
        for (int i = 0; i < 600; i++) assertThat(permitido(() -> l.imagen(ip))).isTrue();
        assertThat(permitido(() -> l.imagen(ip))).isFalse();
    }
}
