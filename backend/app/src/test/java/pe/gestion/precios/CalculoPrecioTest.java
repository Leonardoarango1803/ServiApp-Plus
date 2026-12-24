package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.precios.servicio.CalculoPrecio;
import pe.gestion.precios.servicio.Tarifario;

/** Cambio precios-y-promociones, tarea 2.2: margen objetivo y precio sugerido, sin base de datos. */
class CalculoPrecioTest {

    static final UUID FERRETERIA = UUID.randomUUID();
    static final UUID MARTILLOS = UUID.randomUUID();
    static final List<CategoriaInfo> CATEGORIAS = List.of(new CategoriaInfo(FERRETERIA, "Ferretería", null, true),
            new CategoriaInfo(MARTILLOS, "Martillos", FERRETERIA, true));

    static ProductoInfo producto(UUID id, String costo, String precio, UUID categoria) {
        return new ProductoInfo(id, "MART-01", "Martillo", "UND", new BigDecimal(costo), new BigDecimal(precio),
                BigDecimal.ZERO, true, categoria);
    }

    static Tarifario tarifario(String base, String redondeo, Map<UUID, BigDecimal> porCategoria,
                               Map<UUID, BigDecimal> porProducto, Map<UUID, BigDecimal> ultimos) {
        return new Tarifario(BigDecimal.valueOf(30), base, redondeo, CATEGORIAS, porCategoria, porProducto, ultimos);
    }

    @Test
    void margenDeLaCategoria() {
        UUID id = UUID.randomUUID();
        Tarifario.Calculo c = tarifario("PROMEDIO", "0.10", Map.of(FERRETERIA, BigDecimal.valueOf(40)), Map.of(), Map.of())
                .calcular(producto(id, "18.0000", "25.00", FERRETERIA));
        assertThat(c.precioSugerido()).isEqualByComparingTo("25.20");
        assertThat(c.origenMargen()).isEqualTo("CATEGORIA");
        assertThat(c.origenMargenId()).isEqualTo(FERRETERIA);
    }

    @Test
    void margenDelProductoGanaAlDeLaCategoria() {
        UUID id = UUID.randomUUID();
        Tarifario.Calculo c = tarifario("PROMEDIO", "0.10", Map.of(FERRETERIA, BigDecimal.valueOf(40)),
                Map.of(id, BigDecimal.valueOf(50)), Map.of()).calcular(producto(id, "18", "25", FERRETERIA));
        assertThat(c.precioSugerido()).isEqualByComparingTo("27.00");
        assertThat(c.origenMargen()).isEqualTo("PRODUCTO");
    }

    @Test
    void subcategoriaHeredaDelPadreYSinMargenUsaElDeLaEmpresa() {
        UUID id = UUID.randomUUID();
        Tarifario t = tarifario("PROMEDIO", "0.10", Map.of(FERRETERIA, BigDecimal.valueOf(40)), Map.of(), Map.of());
        Tarifario.Calculo heredado = t.calcular(producto(id, "18", "25", MARTILLOS));
        assertThat(heredado.margenObjetivo()).isEqualByComparingTo("40");
        assertThat(heredado.origenMargenId()).isEqualTo(FERRETERIA);

        Tarifario.Calculo empresa = tarifario("PROMEDIO", "0.10", Map.of(), Map.of(), Map.of())
                .calcular(producto(id, "18", "25", MARTILLOS));
        assertThat(empresa.margenObjetivo()).isEqualByComparingTo("30");
        assertThat(empresa.origenMargen()).isEqualTo("EMPRESA");
        assertThat(empresa.precioSugerido()).isEqualByComparingTo("23.40");
    }

    @Test
    void ultimoCostoDeCompraYPromedioSinIngresos() {
        UUID id = UUID.randomUUID();
        Map<UUID, BigDecimal> margen = Map.of(FERRETERIA, BigDecimal.valueOf(40));
        Tarifario.Calculo ultimo = tarifario("ULTIMA_COMPRA", "0.10", margen, Map.of(), Map.of(id, new BigDecimal("20")))
                .calcular(producto(id, "18", "25", FERRETERIA));
        assertThat(ultimo.costoBase()).isEqualByComparingTo("20");
        assertThat(ultimo.precioSugerido()).isEqualByComparingTo("28.00");

        Tarifario.Calculo sinIngresos = tarifario("ULTIMA_COMPRA", "0.10", margen, Map.of(), Map.of())
                .calcular(producto(id, "18", "25", FERRETERIA));
        assertThat(sinIngresos.costoBase()).isEqualByComparingTo("18");
    }

    @Test
    void redondeoHaciaArriba() {
        assertThat(CalculoPrecio.sugerido(new BigDecimal("18"), BigDecimal.valueOf(40), "0.50")).isEqualByComparingTo("25.50");
        assertThat(CalculoPrecio.sugerido(new BigDecimal("18"), BigDecimal.valueOf(40), "1.00")).isEqualByComparingTo("26.00");
        assertThat(CalculoPrecio.sugerido(new BigDecimal("18.3333"), BigDecimal.valueOf(40), "0.10")).isEqualByComparingTo("25.70");
        assertThat(CalculoPrecio.sugerido(new BigDecimal("18.3333"), BigDecimal.valueOf(40), "NINGUNO")).isEqualByComparingTo("25.67");
        assertThat(CalculoPrecio.conPorcentaje(new BigDecimal("28"), BigDecimal.valueOf(8), "0.10")).isEqualByComparingTo("30.30");
    }

    @Test
    void productoSinCostoNoTieneSugerido() {
        Tarifario.Calculo c = tarifario("PROMEDIO", "0.10", Map.of(), Map.of(), Map.of())
                .calcular(producto(UUID.randomUUID(), "0", "5", null));
        assertThat(c.precioSugerido()).isNull();
        assertThat(c.motivoSinSugerido()).isEqualTo("SIN_COSTO");
        assertThat(c.margenReal()).isNull();
    }

    @Test
    void margenReal() {
        assertThat(CalculoPrecio.margen(new BigDecimal("28"), new BigDecimal("22"))).isEqualByComparingTo("27.27");
    }
}
