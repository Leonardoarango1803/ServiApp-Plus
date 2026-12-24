package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.ventas.servicio.Prorrateo;

/** Cambio simuladores, tarea 1.3: reparto del cupón entre las líneas de una venta. */
class ProrrateoTest {

    static BigDecimal d(String v) { return new BigDecimal(v); }

    @Test
    void cuponEntreDosLineas() {
        assertThat(Prorrateo.repartir(d("10.00"), List.of(d("68.00"), d("32.00"))))
                .usingElementComparator(BigDecimal::compareTo).containsExactly(d("6.80"), d("3.20"));
    }

    @Test
    void redondeoQuedaEnLaLineaMayor() {
        List<BigDecimal> partes = Prorrateo.repartir(d("10.00"), List.of(d("10"), d("10"), d("10")));
        assertThat(partes).usingElementComparator(BigDecimal::compareTo).containsExactly(d("3.34"), d("3.33"), d("3.33"));
        assertThat(partes.stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("10.00");
        assertThat(Prorrateo.repartir(d("1.00"), List.of(d("5"), d("20"), d("5"))))
                .usingElementComparator(BigDecimal::compareTo).containsExactly(d("0.17"), d("0.66"), d("0.17"));
    }

    @Test
    void sinCuponOSinImportes() {
        assertThat(Prorrateo.repartir(BigDecimal.ZERO, List.of(d("10"))).get(0)).isEqualByComparingTo("0");
        assertThat(Prorrateo.repartir(d("5"), List.of(d("0"), d("0")))).allMatch(p -> p.signum() == 0);
    }
}
