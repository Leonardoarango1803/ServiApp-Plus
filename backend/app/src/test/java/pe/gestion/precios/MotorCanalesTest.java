package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.precios.promociones.MotorCupones;
import pe.gestion.precios.promociones.MotorPromociones;
import pe.gestion.precios.promociones.MotorPromociones.Contexto;
import pe.gestion.precios.promociones.MotorPromociones.Entrada;
import pe.gestion.precios.promociones.MotorPromociones.Regla;
import pe.gestion.precios.promociones.MotorPromociones.Salida;

/** Cambio promociones-por-canal, tareas 1.2 a 1.4: canal, horario, precio de oferta, cupo y máximo en el motor. */
class MotorCanalesTest {

    private static final UUID SEDE = UUID.randomUUID();
    private static final UUID POLOS = UUID.randomUUID();
    private static final UUID POLO = UUID.randomUUID();
    private static final LocalDate HOY = LocalDate.of(2027, 5, 4);
    private static final Map<UUID, UUID> PADRES = new HashMap<>();

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static Regla regla(String tipo, BigDecimal porcentaje, BigDecimal precioOferta, Set<String> canales,
                               LocalTime desde, LocalTime hasta, BigDecimal cupo, BigDecimal max) {
        return new Regla(UUID.randomUUID(), tipo, tipo, porcentaje, null, null, null, HOY.minusDays(3), HOY.plusDays(3),
                null, MotorPromociones.ACTIVA, Set.of(POLO), Set.of(POLOS), Set.of(), List.of(), OffsetDateTime.now(),
                Set.of(), canales, desde, hasta, cupo, max, precioOferta);
    }

    private static Entrada polo(String cantidad) {
        return new Entrada(POLO, POLOS, d(cantidad), d("40.00"), null, null, null);
    }

    private static List<Salida> resolver(List<Entrada> lineas, Regla r, String canal, LocalTime hora,
                                         Map<UUID, BigDecimal> restante) {
        return MotorPromociones.resolver(lineas, List.of(r), new Contexto(SEDE, HOY, hora, canal, restante), PADRES);
    }

    @Test
    void ofertaSoloPorWhatsapp() {
        Regla martes = regla("DESCUENTO", d("20"), null, Set.of("WHATSAPP"), null, null, null, null);
        Salida mostrador = resolver(List.of(polo("1")), martes, "MOSTRADOR", null, null).get(0);
        assertThat(mostrador.promocion()).isNull();
        assertThat(mostrador.origen()).isEqualTo(PromocionesVenta.ORIGEN_NINGUNO);
        Salida whatsapp = resolver(List.of(polo("1")), martes, "WHATSAPP", null, null).get(0);
        assertThat(whatsapp.descuento()).isEqualByComparingTo("8.00");
        // Sin canal en el cálculo (por ejemplo, el simulador sin canales) no se filtra.
        assertThat(resolver(List.of(polo("1")), martes, null, null, null).get(0).promocion()).isNotNull();
    }

    @Test
    void precioDeOferta() {
        Regla oferta = regla("PRECIO_OFERTA", null, d("29.90"), Set.of(), null, null, null, null);
        Salida s = resolver(List.of(polo("2")), oferta, "MOSTRADOR", null, null).get(0);
        assertThat(s.descuento()).isEqualByComparingTo("20.20");
        assertThat(d("80.00").subtract(s.descuento())).isEqualByComparingTo("59.80");
        // Un precio de oferta que no es menor que el base no se aplica.
        Regla cara = regla("PRECIO_OFERTA", null, d("45.00"), Set.of(), null, null, null, null);
        assertThat(resolver(List.of(polo("2")), cara, "MOSTRADOR", null, null).get(0).promocion()).isNull();
    }

    @Test
    void horarioDeMediodia() {
        Regla mediodia = regla("DESCUENTO", d("10"), null, Set.of(), LocalTime.of(12, 0), LocalTime.of(14, 0), null,
                null);
        assertThat(resolver(List.of(polo("1")), mediodia, "MOSTRADOR", LocalTime.of(14, 5), null).get(0).promocion())
                .isNull();
        assertThat(resolver(List.of(polo("1")), mediodia, "MOSTRADOR", LocalTime.of(14, 0), null).get(0).promocion())
                .isNull();
        assertThat(resolver(List.of(polo("1")), mediodia, "MOSTRADOR", LocalTime.of(12, 0), null).get(0).promocion())
                .isNotNull();
        assertThat(resolver(List.of(polo("1")), mediodia, "MOSTRADOR", LocalTime.of(11, 59), null).get(0).promocion())
                .isNull();
    }

    @Test
    void cupoQueSeAgotaYMaximoPorPedido() {
        Regla relampago = regla("PRECIO_OFERTA", null, d("29.90"), Set.of(), null, null, d("50"), null);
        // Quedan 2 del cupo de 50 y el pedido lleva 3: solo 2 con la oferta.
        Salida s = resolver(List.of(polo("3")), relampago, "WEB", null, Map.of(relampago.id(), d("2"))).get(0);
        assertThat(s.unidades()).isEqualByComparingTo("2");
        assertThat(s.descuento()).isEqualByComparingTo("20.20");
        // Agotado: sin promoción.
        assertThat(resolver(List.of(polo("3")), relampago, "WEB", null, Map.of(relampago.id(), BigDecimal.ZERO))
                .get(0).promocion()).isNull();
        // Sin dato de lo usado, rige el cupo entero.
        assertThat(resolver(List.of(polo("3")), relampago, "WEB", null, Map.of()).get(0).unidades())
                .isEqualByComparingTo("3");

        Regla maximo = regla("PRECIO_OFERTA", null, d("29.90"), Set.of(), null, null, null, d("2"));
        Salida cinco = resolver(List.of(polo("5")), maximo, "WEB", null, null).get(0);
        assertThat(cinco.unidades()).isEqualByComparingTo("2");
        assertThat(cinco.descuento()).isEqualByComparingTo("20.20");
        // El máximo es por pedido: dos líneas del mismo producto se reparten las 2 unidades.
        List<Salida> dos = resolver(List.of(polo("1"), polo("3")), maximo, "WEB", null, null);
        assertThat(dos.get(0).unidades()).isEqualByComparingTo("1");
        assertThat(dos.get(1).unidades()).isEqualByComparingTo("1");
        List<Salida> agotado = resolver(List.of(polo("2"), polo("3")), maximo, "WEB", null, null);
        assertThat(agotado.get(1).promocion()).isNull();
    }

    @Test
    void lineaPartidaPorElCupo() {
        PromocionesVenta.Linea linea = new PromocionesVenta.Linea(POLO, d("3"), d("40.00"), null, null, null);
        PromocionesVenta.Resultado r = new PromocionesVenta.Resultado(List.of(new PromocionesVenta.LineaResultado(
                d("20.20"), UUID.randomUUID(), "Relámpago", PromocionesVenta.ORIGEN_PROMOCION, d("2"))), null);
        List<PromocionesVenta.Parte> partes = PromocionesVenta.partir(List.of(linea), r);
        assertThat(partes).hasSize(2);
        assertThat(partes.get(0).linea().cantidad()).isEqualByComparingTo("2");
        assertThat(partes.get(0).resultado().descuento()).isEqualByComparingTo("20.20");
        assertThat(partes.get(1).linea().cantidad()).isEqualByComparingTo("1");
        assertThat(partes.get(1).resultado().descuento()).isEqualByComparingTo("0");
        assertThat(partes.get(1).resultado().origen()).isEqualTo(PromocionesVenta.ORIGEN_NINGUNO);
    }

    @Test
    void cuponSoloWeb() {
        MotorCupones.Regla web10 = new MotorCupones.Regla(UUID.randomUUID(), "WEB10", "PORCENTAJE", d("10"), null,
                null, null, true, HOY.minusDays(1), HOY.plusDays(1), true, Set.of("WEB"));
        List<MotorCupones.Linea> lineas = List.of(new MotorCupones.Linea(d("100.00"), false));
        MotorCupones.Resultado porWhatsapp = MotorCupones.aplicar(web10, 0, HOY, "WHATSAPP", lineas);
        assertThat(porWhatsapp.valido()).isFalse();
        assertThat(porWhatsapp.motivo()).isEqualTo(MotorCupones.CANAL);
        assertThat(MotorCupones.aplicar(web10, 0, HOY, "WEB", lineas).descuento()).isEqualByComparingTo("10.00");
    }
}
