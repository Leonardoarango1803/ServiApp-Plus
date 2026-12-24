package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;
import static pe.gestion.simuladores.SimuladoresCalculoTest.d;
import static pe.gestion.simuladores.SimuladoresCalculoTest.lineas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;

import pe.gestion.simuladores.calculo.SimuladorCampana;
import pe.gestion.simuladores.calculo.SimuladorPromocion;

/** Cambio promociones-por-canal, tarea 4.1: tope por cupo y simulación de una campaña, con fechas fijas. */
class SimuladorCampanaCalculoTest {

    static final LocalDate INICIO = LocalDate.of(2027, 5, 3);

    static BiFunction<BigDecimal, BigDecimal, BigDecimal> porcentaje(String p) {
        return (c, precio) -> c.multiply(precio).multiply(d(p)).setScale(2, RoundingMode.HALF_UP);
    }

    static final BiFunction<BigDecimal, BigDecimal, BigDecimal> TRES_POR_DOS =
            (c, p) -> BigDecimal.valueOf(c.intValue() / 3).multiply(p);

    static List<LocalDate> dias(int n) {
        List<LocalDate> r = new ArrayList<>();
        for (int i = 0; i < n; i++) r.add(INICIO.plusDays(i));
        return r;
    }

    @Test
    void cupoAgotadoElQuintoDia() {
        // 10 polos por día en el período base, oferta de 7 días con cupo de 50.
        var polo = new SimuladorPromocion.Producto(UUID.randomUUID(), "POLO", "Polo", d("40.00"), d("22.00"), d("70"),
                lineas(1, 70));
        var r = SimuladorPromocion.simular(List.of(polo), 7, 7, BigDecimal.ZERO, porcentaje("0.20"));
        assertThat(r.total().conPromocion().unidades()).isEqualByComparingTo("70");
        assertThat(r.total().conPromocion().descuento()).isEqualByComparingTo("560.00");

        var conCupo = SimuladorPromocion.limitarCupo(r, d("50"), dias(7));
        var cupo = conCupo.cupo();
        assertThat(cupo.agotado()).isTrue();
        assertThat(cupo.unidadesEstimadas()).isEqualByComparingTo("70");
        assertThat(cupo.unidadesConOferta()).isEqualByComparingTo("50");
        assertThat(cupo.diaAgotamiento()).isEqualTo(5);
        assertThat(cupo.fechaAgotamiento()).isEqualTo(INICIO.plusDays(4));
        // Solo 50 llevan el 20 %: 400 de descuento; las otras 20 se venden a precio normal.
        var con = conCupo.resultado().total().conPromocion();
        assertThat(con.unidades()).isEqualByComparingTo("70");
        assertThat(con.descuento()).isEqualByComparingTo("400.00");
        assertThat(con.ventaNeta()).isEqualByComparingTo("2400.00");
        assertThat(conCupo.resultado().productos().get(0).conPromocion().descuento()).isEqualByComparingTo("400.00");

        // Con cupo de sobra no se agota.
        var holgado = SimuladorPromocion.limitarCupo(r, d("100"), dias(7)).cupo();
        assertThat(holgado.agotado()).isFalse();
        assertThat(holgado.diaAgotamiento()).isNull();
        assertThat(SimuladorPromocion.limitarCupo(r, null, dias(7)).cupo()).isNull();
    }

    @Test
    void campanaConDosPromocionesYCanales() {
        UUID poloId = UUID.randomUUID(), tarjetaId = UUID.randomUUID();
        Map<String, BigDecimal> poloCanales = new LinkedHashMap<>();
        poloCanales.put("WHATSAPP", d("7"));
        poloCanales.put("MOSTRADOR", d("14"));
        var polo = new SimuladorCampana.Producto(poloId, "POLO", "Polo", d("40.00"), d("22.00"), poloCanales,
                lineas(1, 21));
        var tarjeta = new SimuladorCampana.Producto(tarjetaId, "TARJETA", "Tarjeta", d("5.00"), d("2.00"),
                Map.of("MOSTRADOR", d("21")), lineas(3, 7));
        UUID regalos = UUID.randomUUID(), tarjetas = UUID.randomUUID(), relampago = UUID.randomUUID();
        var promociones = List.of(
                new SimuladorCampana.Promocion(regalos, "Regalos", f -> true, Set.of(poloId), Set.of(),
                        porcentaje("0.15"), null),
                new SimuladorCampana.Promocion(tarjetas, "Tarjetas", f -> true, Set.of(tarjetaId), Set.of(),
                        TRES_POR_DOS, null),
                // Mejor descuento, pero solo por WhatsApp.
                new SimuladorCampana.Promocion(relampago, "Relámpago", f -> true, Set.of(poloId), Set.of("WHATSAPP"),
                        porcentaje("0.25"), null));

        var r = SimuladorCampana.simular(List.of(polo, tarjeta), promociones, dias(7), 7, BigDecimal.ZERO);
        Map<UUID, SimuladorCampana.PorPromocion> porPromocion = new LinkedHashMap<>();
        r.promociones().forEach(p -> porPromocion.put(p.promocionId(), p));
        // Polo en el mostrador: 15 % (6 por unidad); por WhatsApp gana el 25 % (10 por unidad).
        assertThat(porPromocion.get(regalos).conPromocion().unidades()).isEqualByComparingTo("14");
        assertThat(porPromocion.get(regalos).conPromocion().descuento()).isEqualByComparingTo("84.00");
        assertThat(porPromocion.get(relampago).conPromocion().unidades()).isEqualByComparingTo("7");
        assertThat(porPromocion.get(relampago).conPromocion().descuento()).isEqualByComparingTo("70.00");
        assertThat(porPromocion.get(tarjetas).conPromocion().unidades()).isEqualByComparingTo("21");
        assertThat(porPromocion.get(tarjetas).conPromocion().descuento()).isEqualByComparingTo("35.00");

        assertThat(r.porCanal().get("WHATSAPP").descuento()).isEqualByComparingTo("70.00");
        assertThat(r.porCanal().get("MOSTRADOR").unidades()).isEqualByComparingTo("35");
        assertThat(r.porCanal().get("MOSTRADOR").descuento()).isEqualByComparingTo("119.00");

        var con = r.conPromociones();
        assertThat(con.unidades()).isEqualByComparingTo("42");
        assertThat(con.ventaBruta()).isEqualByComparingTo("945.00");
        assertThat(con.descuento()).isEqualByComparingTo("189.00");
        assertThat(con.ventaNeta()).isEqualByComparingTo("756.00");
        assertThat(con.costo()).isEqualByComparingTo("504.00");
        assertThat(con.margen()).isEqualByComparingTo("252.00");
        assertThat(r.sinPromociones().margen()).isEqualByComparingTo("441.00");
        assertThat(r.diferenciaMargen()).isEqualByComparingTo("-189.00");

        // Con cupo de 5 en la oferta de WhatsApp, solo 5 de los 7 polos la llevan.
        var conCupo = List.of(promociones.get(0), promociones.get(1), new SimuladorCampana.Promocion(relampago,
                "Relámpago", f -> true, Set.of(poloId), Set.of("WHATSAPP"), porcentaje("0.25"), d("5")));
        var limitado = SimuladorCampana.simular(List.of(polo, tarjeta), conCupo, dias(7), 7, BigDecimal.ZERO);
        var oferta = limitado.promociones().stream().filter(p -> p.promocionId().equals(relampago)).findFirst()
                .orElseThrow();
        assertThat(oferta.cupoAgotado()).isTrue();
        assertThat(oferta.conPromocion().descuento()).isEqualByComparingTo("50.00");
        assertThat(limitado.conPromociones().descuento()).isEqualByComparingTo("169.00");
    }
}
