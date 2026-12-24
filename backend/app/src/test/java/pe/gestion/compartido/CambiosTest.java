package pe.gestion.compartido;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambio;
import pe.gestion.compartido.auditoria.Cambios;

/** Cambio auditoria-y-observabilidad, tarea 2.1: solo se registran los campos que cambiaron y los secretos sin valores. */
class CambiosTest {

    @Test
    void soloAgregaLosCamposQueCambiaron() {
        List<Cambio> c = Cambios.nuevos()
                .de("precio", new BigDecimal("10.00"), new BigDecimal("12.50"))
                .de("costo", new BigDecimal("10.0"), new BigDecimal("10.00"))
                .de("nombre", "Arroz", "Arroz")
                .de("roles", List.of("B", "A"), Set.of("A", "B"))
                .de("activo", true, false)
                .lista();
        assertThat(c).extracting(Cambio::campo).containsExactly("precio", "activo");
        assertThat(c.get(0).antes()).isEqualTo(new BigDecimal("10.00"));
        assertThat(c.get(0).despues()).isEqualTo(new BigDecimal("12.50"));
    }

    @Test
    void lasColeccionesSeGuardanOrdenadas() {
        List<Cambio> c = Cambios.nuevos().de("roles", List.of("Vendedor"), List.of("Vendedor", "Cajero")).lista();
        assertThat(c.get(0).despues()).isEqualTo(List.of("Cajero", "Vendedor"));
    }

    @Test
    void unSecretoNoGuardaValores() {
        List<Cambio> c = Cambios.nuevos().secreto("claveSecreta", true).secreto("token", false).lista();
        assertThat(c).hasSize(1);
        assertThat(c.get(0).secreto()).isTrue();
        assertThat(c.get(0).antes()).isNull();
        assertThat(c.get(0).despues()).isNull();
        assertThat(c.get(0).toString()).doesNotContain("sk_");
    }

    @Test
    void laAccionEsInmutable() {
        Accion a = Accion.de("PRECIOS", "PRECIOS.PRECIO_CAMBIADO", "PRODUCTO", 7).detalle("motivo", "ajuste")
                .detalle("nulo", null);
        assertThat(a.recursoId()).isEqualTo("7");
        assertThat(a.detalle()).containsOnlyKeys("motivo");
        assertThat(Cambios.nuevos().vacio()).isTrue();
    }
}
