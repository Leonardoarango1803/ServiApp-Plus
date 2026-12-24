package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;

import pe.gestion.simuladores.calculo.AprendizajeAumento;
import pe.gestion.simuladores.calculo.AprendizajeAumento.PromocionPasada;
import pe.gestion.simuladores.calculo.SimuladorPrecio;
import pe.gestion.simuladores.calculo.SimuladorPromocion;

/** Cambio simuladores, tarea 3.1: cálculos puros de los simuladores con fechas fijas. */
class SimuladoresCalculoTest {

    static BigDecimal d(String v) { return new BigDecimal(v); }

    static final BiFunction<BigDecimal, BigDecimal, BigDecimal> QUINCE =
            (c, p) -> c.multiply(p).multiply(d("0.15")).setScale(2, RoundingMode.HALF_UP);
    /** 3x2: una unidad gratis por cada 3. */
    static final BiFunction<BigDecimal, BigDecimal, BigDecimal> TRES_POR_DOS =
            (c, p) -> BigDecimal.valueOf(c.intValue() / 3).multiply(p);

    static List<BigDecimal> lineas(int cantidad, int veces) {
        return Collections.nCopies(veces, BigDecimal.valueOf(cantidad));
    }

    @Test
    void poloAlQuince() {
        var polo = new SimuladorPromocion.Producto(UUID.randomUUID(), "POLO", "Polo", d("40.00"), d("22.00"), d("56"),
                lineas(2, 28));
        var r = SimuladorPromocion.simular(List.of(polo), 28, 10, d("60"), QUINCE);
        var p = r.productos().get(0);
        assertThat(p.sinPromocion().unidades()).isEqualByComparingTo("20");
        assertThat(p.sinPromocion().margen()).isEqualByComparingTo("360.00");
        assertThat(p.conPromocion().unidades()).isEqualByComparingTo("32");
        assertThat(p.conPromocion().ventaBruta()).isEqualByComparingTo("1280.00");
        assertThat(p.conPromocion().descuento()).isEqualByComparingTo("192.00");
        assertThat(p.conPromocion().ventaNeta()).isEqualByComparingTo("1088.00");
        assertThat(p.conPromocion().costo()).isEqualByComparingTo("704.00");
        assertThat(p.conPromocion().margen()).isEqualByComparingTo("384.00");
        assertThat(p.diferenciaMargen()).isEqualByComparingTo("24.00");
        // Equilibrio del polo: 18 por unidad sin promoción y 12 con el 15 %.
        assertThat(p.aumentoEquilibrio()).isEqualByComparingTo("50.00");
        assertThat(r.total().aumentoEquilibrio()).isEqualByComparingTo("50.00");
        assertThat(r.total().diferenciaMargen()).isEqualByComparingTo("24.00");
    }

    @Test
    void soloLosMartes() {
        LocalDate desde = LocalDate.of(2027, 7, 1); // jueves
        int dias = SimuladorPromocion.diasQueRige(desde, desde.plusDays(13),
                f -> f.getDayOfWeek() == DayOfWeek.TUESDAY);
        assertThat(dias).isEqualTo(2);
        var polo = new SimuladorPromocion.Producto(UUID.randomUUID(), "POLO", "Polo", d("40"), d("22"), d("56"),
                lineas(2, 28));
        assertThat(SimuladorPromocion.simular(List.of(polo), 28, dias, d("0"), QUINCE).productos().get(0)
                .sinPromocion().unidades()).isEqualByComparingTo("4");
    }

    @Test
    void tresPorDosEnJabon() {
        var jabon = new SimuladorPromocion.Producto(UUID.randomUUID(), "JABON", "Jabón", d("4.50"), d("2.50"), d("84"),
                lineas(3, 28));
        var p = SimuladorPromocion.simular(List.of(jabon), 28, 14, d("50"), TRES_POR_DOS).productos().get(0);
        assertThat(p.descuentoPorUnidad()).isEqualByComparingTo("1.50");
        assertThat(p.sinPromocion().unidades()).isEqualByComparingTo("42");
        assertThat(p.sinPromocion().margen()).isEqualByComparingTo("84.00");
        assertThat(p.conPromocion().unidades()).isEqualByComparingTo("63");
        assertThat(p.conPromocion().descuento()).isEqualByComparingTo("94.50");
        assertThat(p.conPromocion().margen()).isEqualByComparingTo("31.50");
    }

    @Test
    void clientesQueNoLleganALaPromocion() {
        var jabon = new SimuladorPromocion.Producto(UUID.randomUUID(), "JABON", "Jabón", d("4.50"), d("2.50"), d("84"),
                lineas(1, 84));
        var p = SimuladorPromocion.simular(List.of(jabon), 28, 14, d("50"), TRES_POR_DOS).productos().get(0);
        assertThat(p.descuentoPorUnidad()).isEqualByComparingTo("0");
        assertThat(p.conPromocion().descuento()).isEqualByComparingTo("0");
        assertThat(p.conPromocion().margen()).isEqualByComparingTo("126.00");
        assertThat(p.aumentoEquilibrio()).isEqualByComparingTo("0");
    }

    @Test
    void promocionQueNoSeCompensa() {
        var caro = new SimuladorPromocion.Producto(UUID.randomUUID(), "X", "X", d("4.50"), d("4.00"), d("84"),
                lineas(3, 28));
        var r = SimuladorPromocion.simular(List.of(caro), 28, 14, d("50"), TRES_POR_DOS);
        assertThat(r.productos().get(0).aumentoEquilibrio()).isNull();
        assertThat(r.productos().get(0).sinEquilibrio()).isTrue();
        assertThat(r.total().sinEquilibrio()).isTrue();
        // Producto sin costo: sin margen ni equilibrio, pero sin marcarlo como que no se compensa.
        var sinCosto = new SimuladorPromocion.Producto(UUID.randomUUID(), "Y", "Y", d("10"), null, d("0"), List.of());
        var s = SimuladorPromocion.simular(List.of(sinCosto), 28, 14, d("0"), QUINCE).productos().get(0);
        assertThat(s.sinCosto()).isTrue();
        assertThat(s.sinHistorialVentas()).isTrue();
        assertThat(s.sinEquilibrio()).isFalse();
        assertThat(s.conPromocion().margen()).isNull();
    }

    // ---------- Aprendizaje ----------

    static final LocalDate HOY = LocalDate.of(2027, 7, 20);

    /** Ventas por día: {@code antes} por día en los 28 días previos y {@code durante} por día en la campaña. */
    static Map<LocalDate, BigDecimal> ventas(LocalDate inicio, int diasCampana, int antes, int durante) {
        Map<LocalDate, BigDecimal> m = new HashMap<>();
        for (int i = 1; i <= 28; i++) m.put(inicio.minusDays(i), BigDecimal.valueOf(antes));
        for (int i = 0; i < diasCampana; i++) m.put(inicio.plusDays(i), BigDecimal.valueOf(durante));
        return m;
    }

    @Test
    void aprendidoDeLosMismosProductos() {
        UUID polo = UUID.randomUUID();
        LocalDate inicio = LocalDate.of(2027, 6, 1);
        PromocionPasada p = new PromocionPasada(UUID.randomUUID(), "Polos de junio", inicio, inicio.plusDays(9),
                f -> true, Set.of(polo));
        var a = AprendizajeAumento.aprender(List.of(p), Map.of(polo, ventas(inicio, 10, 2, 3)), Set.of(polo),
                Map.of(), HOY, 28).orElseThrow();
        assertThat(a.aumento()).isEqualByComparingTo("50.00");
        assertThat(a.nivel()).isEqualTo(AprendizajeAumento.PRODUCTO);
        assertThat(a.promociones()).extracting(AprendizajeAumento.Usada::nombre).containsExactly("Polos de junio");
    }

    @Test
    void aprendidoDeLaCategoria() {
        UUID polo = UUID.randomUUID();
        UUID camisa = UUID.randomUUID();
        UUID ropa = UUID.randomUUID();
        LocalDate inicio = LocalDate.of(2027, 6, 1);
        PromocionPasada p = new PromocionPasada(UUID.randomUUID(), "Camisas", inicio, inicio.plusDays(9), f -> true,
                Set.of(camisa));
        var a = AprendizajeAumento.aprender(List.of(p), Map.of(camisa, ventas(inicio, 10, 2, 3)), Set.of(polo),
                Map.of(polo, ropa, camisa, ropa), HOY, 28).orElseThrow();
        assertThat(a.aumento()).isEqualByComparingTo("50.00");
        assertThat(a.nivel()).isEqualTo(AprendizajeAumento.CATEGORIA);
    }

    @Test
    void sinHistorialSuficiente() {
        UUID polo = UUID.randomUUID();
        LocalDate inicio = LocalDate.of(2027, 6, 1);
        // Pocas ventas antes de la promoción (menos de 5 unidades).
        Map<LocalDate, BigDecimal> pocas = new HashMap<>(Map.of(inicio.minusDays(3), d("4"), inicio, d("3")));
        PromocionPasada p = new PromocionPasada(UUID.randomUUID(), "P", inicio, inicio.plusDays(9), f -> true,
                Set.of(polo));
        assertThat(AprendizajeAumento.aprender(List.of(p), Map.of(polo, pocas), Set.of(polo), Map.of(), HOY, 28))
                .isEmpty();
        // Una promoción en curso de menos de 7 días no se usa; una que empieza hoy tampoco.
        PromocionPasada corta = new PromocionPasada(UUID.randomUUID(), "C", HOY.minusDays(3), HOY.plusDays(10),
                f -> true, Set.of(polo));
        assertThat(AprendizajeAumento.aprender(List.of(corta), Map.of(polo, ventas(HOY.minusDays(3), 3, 2, 3)),
                Set.of(polo), Map.of(), HOY, 28)).isEmpty();
    }

    // ---------- Precio ----------

    @Test
    void subirElPolo() {
        var polo = new SimuladorPrecio.Producto(UUID.randomUUID(), "POLO", "Polo", d("40.00"), d("44.00"), d("22.00"),
                d("60"), d("20"));
        var p = SimuladorPrecio.simular(List.of(polo), d("-10")).productos().get(0);
        assertThat(p.margenUnitarioActual()).isEqualByComparingTo("18.00");
        assertThat(p.margenUnitarioNuevo()).isEqualByComparingTo("22.00");
        assertThat(p.margenPeriodoActual()).isEqualByComparingTo("1080.00");
        assertThat(p.unidadesNuevas()).isEqualByComparingTo("54");
        assertThat(p.margenPeriodoNuevo()).isEqualByComparingTo("1188.00");
        assertThat(p.unidadesEquilibrio()).isEqualByComparingTo("49.09");
        assertThat(p.variacionEquilibrio()).isEqualByComparingTo("-18.18");
        assertThat(p.valorStockActual()).isEqualByComparingTo("800.00");
        assertThat(p.valorStockNuevo()).isEqualByComparingTo("880.00");
        assertThat(p.bajoCosto()).isFalse();
    }

    @Test
    void precioPorDebajoDelCosto() {
        var polo = new SimuladorPrecio.Producto(UUID.randomUUID(), "POLO", "Polo", d("40.00"), d("20.00"), d("22.00"),
                d("60"), d("20"));
        var p = SimuladorPrecio.simular(List.of(polo), d("0")).productos().get(0);
        assertThat(p.bajoCosto()).isTrue();
        assertThat(p.unidadesEquilibrio()).isNull();
    }
}
