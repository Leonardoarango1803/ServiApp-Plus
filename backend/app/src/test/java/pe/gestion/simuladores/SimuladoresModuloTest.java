package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.VentasApi.LineaVendida;

/** Cambio simuladores, tareas 1.1 y 1.3: módulo, permisos, parámetros y APIs de ventas e inventario. */
class SimuladoresModuloTest extends PruebaSimuladores {

    @Autowired
    VentasApi ventas;
    @Autowired
    InventarioApi inventario;
    @Autowired
    Parametros parametros;

    @Test
    void empresaNuevaTieneElModuloSusPermisosYParametros() {
        assertThat(modulos()).anyMatch(m -> m.path("codigo").asText().equals("SIMULADORES")
                && m.path("accesible").asBoolean());
        JsonNode admin = elementos(exigir(get_("/api/v1/roles", e.token()), 200)).stream()
                .filter(r -> r.path("nombre").asText().equals("Administrador")).findFirst().orElseThrow();
        assertThat(elementos(admin.path("permisos"))).extracting(JsonNode::asText)
                .contains("SIMULADORES:VER", "SIMULADORES:SIMULAR");
        ContextoEmpresa.ejecutarComo(e.id(), () -> {
            assertThat(parametros.valor(Parametros.ESTIMACION_PROMOCIONES, null)).contains("MANUAL");
            assertThat(parametros.entero(Parametros.PERIODO_BASE_DIAS, null, 0)).isEqualTo(28);
            return null;
        });
    }

    private List<LineaVendida> lineas(LocalDate desde, LocalDate hasta, List<String> productos) {
        return ContextoEmpresa.ejecutarComo(e.id(), () -> ventas.lineasVendidas(desde, hasta, null,
                productos == null ? null : productos.stream().map(UUID::fromString).toList()));
    }

    @Test
    void lineasVendidasConCuponProrrateadoYSinAnuladas() {
        String polo = producto("POLO", 20, 40, null, 20);
        String gorra = producto("GORRA", 15, 32, null, 20);
        crearCupon("DIEZ", "MONTO", 10, Map.of());
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2, "descuento", 12), linea(gorra, 1)), "DIEZ", 90)),
                201);
        String anulada = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201)
                .path("id").asText();
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        LocalDate hoy = Fechas.hoy();

        List<LineaVendida> todas = lineas(hoy, hoy, null);
        assertThat(todas).hasSize(2);
        // El orden de las líneas dentro de una venta no está garantizado: se buscan por producto.
        LineaVendida lPolo = todas.stream().filter(l -> l.productoId().toString().equals(polo)).findFirst().orElseThrow();
        LineaVendida lGorra = todas.stream().filter(l -> l.productoId().toString().equals(gorra)).findFirst().orElseThrow();
        assertThat(lPolo.bruto()).isEqualByComparingTo("80.00");
        assertThat(lPolo.descuento()).isEqualByComparingTo("12.00");
        assertThat(lPolo.cuponProrrateado()).isEqualByComparingTo("6.80");
        assertThat(lPolo.neto()).isEqualByComparingTo("61.20");
        assertThat(lPolo.movimientoId()).isNotNull();
        assertThat(lGorra.cuponProrrateado()).isEqualByComparingTo("3.20");

        // Filtrar por producto conserva el reparto calculado con toda la venta.
        List<LineaVendida> soloGorra = lineas(hoy, hoy, List.of(gorra));
        assertThat(soloGorra).hasSize(1);
        assertThat(soloGorra.get(0).cuponProrrateado()).isEqualByComparingTo("3.20");
        assertThat(lineas(hoy.minusDays(1), hoy.minusDays(1), null)).isEmpty();
    }

    @Test
    void costoDeSalidaEsElDelMomentoDeLaVenta() {
        String polo = producto("POLO", 20, 40, null, 10);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 5)), null, 200)), 201);
        ingreso(polo, "COMPRA", 5, 29);
        assertThat(precio(polo).path("costoPromedio").decimalValue()).isEqualByComparingTo("24.5");

        LocalDate hoy = Fechas.hoy();
        LineaVendida l = lineas(hoy, hoy, null).get(0);
        Map<UUID, Map<UUID, BigDecimal>> costos = ContextoEmpresa.ejecutarComo(e.id(),
                () -> inventario.costosDeSalida(Set.of(l.movimientoId())));
        assertThat(costos.get(l.movimientoId()).get(UUID.fromString(polo))).isEqualByComparingTo("100.00");
        Map<UUID, BigDecimal> stock = ContextoEmpresa.ejecutarComo(e.id(),
                () -> inventario.stockTotal(List.of(UUID.fromString(polo))));
        assertThat(stock.get(UUID.fromString(polo))).isEqualByComparingTo("10");
    }
}
