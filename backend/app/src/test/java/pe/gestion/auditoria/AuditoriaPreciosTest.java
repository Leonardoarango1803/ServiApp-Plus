package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.servicio.ProgramadosServicio;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.3: precios, precios por sede, lotes, cambios programados y promociones
 * (módulo {@code precios}).
 */
class AuditoriaPreciosTest extends PruebaAuditoria {

    @Autowired ProgramadosServicio programados;

    private static BigDecimal decimal(JsonNode n) {
        return new BigDecimal(n.asText());
    }

    private String urlSede(String producto, String sedeId) {
        return "/api/v1/productos/" + producto + "/precios-sede/" + sedeId;
    }

    @Test
    void cambioDePrecioEnLaSedeCentro() {
        planPro();
        String centro = nuevaSede("CENTRO", "Centro");
        String producto = producto("AUD-P1", 6, new BigDecimal("10.00"), null, null);

        String ruta = urlSede(producto, centro);
        exigir(put_(ruta, e.token(), Map.of("precio", new BigDecimal("12.50"), "motivo", "Local céntrico")), 200);

        Map<String, Object> r = accion("PRECIOS.PRECIO_CAMBIADO");
        assertThat(r.get("tipo")).isEqualTo("ACCION");
        assertThat(r.get("modulo")).isEqualTo("PRECIOS");
        assertThat(r.get("actor")).isEqualTo("USUARIO");
        assertThat(r.get("recurso_tipo")).isEqualTo("PRODUCTO");
        assertThat(r.get("recurso_id")).isEqualTo(producto);
        assertThat(String.valueOf(r.get("sede_id"))).isEqualTo(centro);
        assertThat(decimal(cambio(r, "precio").path("antes"))).isEqualByComparingTo("10.00");
        assertThat(decimal(cambio(r, "precio").path("despues"))).isEqualByComparingTo("12.50");
        assertThat(detalle(r).path("motivo").asText()).isEqualTo("Local céntrico");
        // Sin registro automático de esa solicitud.
        assertThat(solicitudes(ruta)).isEmpty();

        // Precio base: sin sede.
        exigir(put_(PRECIOS + "/productos/" + producto, e.token(), Map.of("precio", 11)), 200);
        Map<String, Object> base = ultima("PRECIOS.PRECIO_CAMBIADO");
        assertThat(base.get("sede_id")).isNull();
        assertThat(decimal(cambio(base, "precio").path("antes"))).isEqualByComparingTo("10.00");
        assertThat(decimal(cambio(base, "precio").path("despues"))).isEqualByComparingTo("11");

        // Quitar el precio de la sede: vuelve a regir el base.
        exigir(delete_(ruta, e.token()), 200);
        Map<String, Object> quitado = accion("PRECIOS.PRECIO_SEDE_QUITADO");
        assertThat(String.valueOf(quitado.get("sede_id"))).isEqualTo(centro);
        assertThat(decimal(cambio(quitado, "precio").path("antes"))).isEqualByComparingTo("12.50");
        assertThat(decimal(cambio(quitado, "precio").path("despues"))).isEqualByComparingTo("11");
    }

    @Test
    void precioProgramadoAplicadoPorElSistema() {
        String producto = producto("AUD-P2", 6, new BigDecimal("10.00"), null, null);
        LocalDate manana = Fechas.hoy().plusDays(1);
        exigir(put_(PRECIOS + "/productos/" + producto, e.token(), Map.of("precio", 15, "desde", manana.toString())),
                200);
        exigir(put_(urlSede(producto, sede), e.token(), Map.of("precio", 14, "desde", manana.toString())), 200);
        List<Map<String, Object>> programadosAuditados = acciones("PRECIOS.PRECIO_PROGRAMADO");
        assertThat(programadosAuditados).hasSize(2);
        assertThat(programadosAuditados.get(0).get("actor")).isEqualTo("USUARIO");
        assertThat(detalle(programadosAuditados.get(0)).path("desde").asText()).isEqualTo(manana.toString());
        assertThat(String.valueOf(programadosAuditados.get(1).get("sede_id"))).isEqualTo(sede);
        assertThat(acciones("PRECIOS.PRECIO_CAMBIADO")).isEmpty();

        assertThat(ContextoEmpresa.ejecutarComo(e.id(), () -> programados.aplicarVencidos(manana))).isEqualTo(2);

        List<Map<String, Object>> aplicados = acciones("PRECIOS.PRECIO_CAMBIADO");
        assertThat(aplicados).hasSize(2);
        for (Map<String, Object> a : aplicados) {
            assertThat(a.get("actor")).isEqualTo("SISTEMA");
            assertThat(a.get("usuario_id")).isNull();
            assertThat(a.get("recurso_id")).isEqualTo(producto);
            assertThat(detalle(a).path("origen").asText()).isEqualTo("PROGRAMADO");
        }
        Map<String, Object> base = aplicados.stream().filter(a -> a.get("sede_id") == null).findFirst().orElseThrow();
        assertThat(decimal(cambio(base, "precio").path("antes"))).isEqualByComparingTo("10.00");
        assertThat(decimal(cambio(base, "precio").path("despues"))).isEqualByComparingTo("15");
        Map<String, Object> deSede = aplicados.stream().filter(a -> a.get("sede_id") != null).findFirst().orElseThrow();
        assertThat(String.valueOf(deSede.get("sede_id"))).isEqualTo(sede);
        assertThat(cambio(deSede, "precio").isMissingNode()).isFalse();
        assertThat(decimal(cambio(deSede, "precio").path("despues"))).isEqualByComparingTo("14");
    }

    @Test
    void lotesProgramadosCanceladosYPromocionesQuedanAuditados() {
        String producto = producto("AUD-P3", 6, 20, null, null);

        // Lote: una acción con sus productos.
        JsonNode lote = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds", List.of(producto),
                "modo", "PORCENTAJE", "porcentaje", 10, "motivo", "Temporada")), 201);
        Map<String, Object> aplicado = accion("PRECIOS.LOTE_APLICADO");
        assertThat(aplicado.get("recurso_id")).isEqualTo(lote.path("loteId").asText());
        JsonNode d = detalle(aplicado);
        assertThat(d.path("cambian").asInt()).isEqualTo(1);
        assertThat(d.path("productos").get(0).path("productoId").asText()).isEqualTo(producto);
        assertThat(decimal(d.path("productos").get(0).path("antes"))).isEqualByComparingTo("20");
        assertThat(decimal(d.path("productos").get(0).path("despues"))).isEqualByComparingTo("22");

        // Cambio programado cancelado.
        String manana = Fechas.hoy().plusDays(1).toString();
        JsonNode precio = exigir(put_(PRECIOS + "/productos/" + producto, e.token(),
                Map.of("precio", 30, "desde", manana)), 200);
        String programado = precio.path("programados").get(0).path("id").asText();
        assertThat(delete_(PRECIOS + "/programados/" + programado, e.token()).estado()).isLessThan(300);
        Map<String, Object> cancelado = accion("PRECIOS.PROGRAMADO_CANCELADO");
        assertThat(cancelado.get("recurso_id")).isEqualTo(programado);
        assertThat(cambio(cancelado, "estado").path("antes").asText()).isEqualTo("PENDIENTE");

        // Promoción: alta, edición y pausa.
        String promocion = crearPromocion("Verano", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(producto), "sedes", List.of(sede)));
        Map<String, Object> creada = accion("PRECIOS.PROMOCION_CREADA");
        assertThat(creada.get("recurso_id")).isEqualTo(promocion);
        assertThat(String.valueOf(creada.get("sede_id"))).isEqualTo(sede);
        assertThat(decimal(cambio(creada, "porcentaje").path("despues"))).isEqualByComparingTo("10");
        exigir(put_(PROMOCIONES + "/" + promocion, e.token(), promocion("Verano 15", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(producto), "sedes", List.of(sede)))), 200);
        Map<String, Object> editada = accion("PRECIOS.PROMOCION_EDITADA");
        assertThat(cambio(editada, "nombre").path("despues").asText()).isEqualTo("Verano 15");
        assertThat(decimal(cambio(editada, "porcentaje").path("antes"))).isEqualByComparingTo("10");
        assertThat(decimal(cambio(editada, "porcentaje").path("despues"))).isEqualByComparingTo("15");
        assertThat(cambio(editada, "productos").isMissingNode()).isTrue();
        exigir(patch_(PROMOCIONES + "/" + promocion + "/estado", e.token(), Map.of("estado", "PAUSADA")), 200);
        Map<String, Object> pausada = accion("PRECIOS.PROMOCION_PAUSADA");
        assertThat(cambio(pausada, "estado").path("despues").asText()).isEqualTo("PAUSADA");

        // Cupón: alta y desactivación.
        String cupon = crearCupon("AUDITA10", "PORCENTAJE", 10, Map.of());
        assertThat(accion("PRECIOS.CUPON_CREADO").get("recurso_id")).isEqualTo(cupon);
        exigir(patch_(CUPONES + "/" + cupon + "/estado", e.token(), Map.of("activo", false)), 200);
        assertThat(cambio(accion("PRECIOS.CUPON_DESACTIVADO"), "activo").path("despues").asBoolean()).isFalse();
    }
}
