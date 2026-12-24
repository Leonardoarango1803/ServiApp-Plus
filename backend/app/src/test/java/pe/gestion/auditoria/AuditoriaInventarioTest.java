package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.reportes.PruebaReportes;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.5: ajustes, transferencias y traslados de inventario con su sede, y
 * exportación de reportes con su formato.
 */
class AuditoriaInventarioTest extends PruebaReportes {

    private List<Map<String, Object>> acciones(String codigo) {
        return filas(baseDe(e.id()), "SELECT tipo, modulo, accion, recurso_tipo, recurso_id, sede_id::text AS sede,"
                + " metodo, ruta, estado_http, cambios::text AS cambios, detalle::text AS detalle FROM auditoria"
                + " WHERE accion = '" + codigo + "' ORDER BY fecha");
    }

    private JsonNode json(Object texto) {
        try {
            return mapper.readTree(String.valueOf(texto));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String sedePrincipal() {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    @Test
    void ajusteDeInventarioQuedaConProductoAlmacenSedeYCantidades() {
        String p = producto("AJ-1", 2, 5, null, 15);
        String otro = producto("AJ-2", 2, 5, null, 8);
        Respuesta a = post_("/api/v1/inventario/ajustes", e.token(), Map.of("almacenId", tienda, "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", p, "cantidadContada", 12),
                        Map.of("productoId", otro, "cantidadContada", 8))));
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);

        // Solo el producto cuyo stock cambió.
        List<Map<String, Object>> r = acciones("INVENTARIO.STOCK_AJUSTADO");
        assertThat(r).hasSize(1);
        Map<String, Object> x = r.get(0);
        assertThat(x.get("tipo")).isEqualTo("ACCION");
        assertThat(x.get("modulo")).isEqualTo("INVENTARIO");
        assertThat(x.get("recurso_tipo")).isEqualTo("PRODUCTO");
        assertThat(x.get("recurso_id")).isEqualTo(p);
        assertThat(x.get("sede")).isEqualTo(sedePrincipal());
        assertThat(x.get("estado_http")).isEqualTo(201);
        JsonNode cambio = json(x.get("cambios")).get(0);
        assertThat(cambio.path("campo").asText()).isEqualTo("cantidad");
        assertThat(cambio.path("antes").decimalValue()).isEqualByComparingTo("15");
        assertThat(cambio.path("despues").decimalValue()).isEqualByComparingTo("12");
        JsonNode d = json(x.get("detalle"));
        assertThat(d.path("almacenId").asText()).isEqualTo(tienda);
        assertThat(d.path("producto").asText()).isEqualTo("AJ-1");
        assertThat(d.path("motivo").asText()).isEqualTo("CONTEO");
        assertThat(d.path("movimientoId").asText()).isEqualTo(a.texto("id"));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE tipo = 'SOLICITUD'"
                + " AND ruta = '/api/v1/inventario/ajustes'")).isEmpty();
    }

    @Test
    void transferenciaYTrasladoEntreSedesQuedanConSuSede() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String centro = sedePrincipal();
        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")), 201)
                .path("id").asText();
        String tiendaNorte = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-NOR",
                "nombre", "Tienda Norte", "tipo", "TIENDA", "sedeId", norte)), 201).path("id").asText();
        String deposito = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "DEP-1",
                "nombre", "Depósito", "tipo", "SECUNDARIO", "sedeId", centro)), 201).path("id").asText();
        String p = producto("TR-1", 2, 5, null, 30);

        // Transferencia entre almacenes de la misma sede.
        Respuesta t = post_("/api/v1/inventario/transferencias", e.token(), Map.of("origenAlmacenId", tienda,
                "destinoAlmacenId", deposito, "lineas", List.of(Map.of("productoId", p, "cantidad", 4))));
        assertThat(t.estado()).as(t.cuerpo().toString()).isEqualTo(201);
        List<Map<String, Object>> transferidas = acciones("INVENTARIO.STOCK_TRANSFERIDO");
        assertThat(transferidas).hasSize(1);
        assertThat(transferidas.get(0).get("sede")).isEqualTo(centro);
        JsonNode dt = json(transferidas.get(0).get("detalle"));
        assertThat(dt.path("origenAlmacenId").asText()).isEqualTo(tienda);
        assertThat(dt.path("destinoAlmacenId").asText()).isEqualTo(deposito);
        assertThat(dt.path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("4");

        // Traslado: el envío queda en la sede de origen y la recepción en la de destino.
        Respuesta envio = post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tienda,
                "sedeDestinoId", norte, "lineas", List.of(Map.of("productoId", p, "cantidad", 6))));
        assertThat(envio.estado()).as(envio.cuerpo().toString()).isEqualTo(201);
        String traslado = envio.texto("id");
        List<Map<String, Object>> enviados = acciones("INVENTARIO.TRASLADO_ENVIADO");
        assertThat(enviados).hasSize(1);
        assertThat(enviados.get(0).get("recurso_id")).isEqualTo(traslado);
        assertThat(enviados.get(0).get("sede")).isEqualTo(centro);
        JsonNode de = json(enviados.get(0).get("detalle"));
        assertThat(de.path("sedeDestinoId").asText()).isEqualTo(norte);
        assertThat(de.path("numero").asText()).isEqualTo(envio.texto("numero"));

        Respuesta recibido = post_("/api/v1/inventario/traslados/" + traslado + "/recepcion", e.token(), Map.of());
        assertThat(recibido.estado()).as(recibido.cuerpo().toString()).isEqualTo(200);
        List<Map<String, Object>> recepciones = acciones("INVENTARIO.TRASLADO_RECIBIDO");
        assertThat(recepciones).hasSize(1);
        assertThat(recepciones.get(0).get("sede")).isEqualTo(norte);
        JsonNode estado = json(recepciones.get(0).get("cambios")).get(0);
        assertThat(estado.path("antes").asText()).isEqualTo("EN_TRANSITO");
        assertThat(estado.path("despues").asText()).isEqualTo("RECIBIDO");
        assertThat(json(recepciones.get(0).get("detalle")).path("almacenDestinoId").asText()).isEqualTo(tiendaNorte);

        // Anulación de otro traslado en tránsito.
        String segundo = exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tienda,
                "sedeDestinoId", norte, "lineas", List.of(Map.of("productoId", p, "cantidad", 1)))), 201)
                .path("id").asText();
        exigir(post_("/api/v1/inventario/traslados/" + segundo + "/anulacion", e.token(),
                Map.of("motivo", "Error de destino")), 200);
        List<Map<String, Object>> anulados = acciones("INVENTARIO.TRASLADO_ANULADO");
        assertThat(anulados).hasSize(1);
        assertThat(anulados.get(0).get("sede")).isEqualTo(centro);
        assertThat(json(anulados.get(0).get("detalle")).path("motivo").asText()).isEqualTo("Error de destino");
        JsonNode anulado = json(anulados.get(0).get("cambios")).get(0);
        assertThat(anulado.path("antes").asText()).isEqualTo("EN_TRANSITO");
        assertThat(anulado.path("despues").asText()).isEqualTo("ANULADO");
    }

    @Test
    void exportacionDeUnReporteQuedaConElReporteYElFormato() throws Exception {
        producto("EXP-1", 2, 5, null, 3);
        String id = guardar("Kárdex", "KARDEX", diseno(List.of(col("productoCodigo"), col("entrada"))));
        var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(REPORTES + "/" + id + "/exportacion?formato=csv")
                        .header("Authorization", "Bearer " + e.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse();
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);

        List<Map<String, Object>> exportados = acciones("REPORTES.REPORTE_EXPORTADO");
        assertThat(exportados).hasSize(1);
        Map<String, Object> x = exportados.get(0);
        assertThat(x.get("modulo")).isEqualTo("REPORTES");
        assertThat(x.get("recurso_tipo")).isEqualTo("REPORTE");
        assertThat(x.get("recurso_id")).isEqualTo(id);
        assertThat(x.get("estado_http")).isEqualTo(200);
        JsonNode d = json(x.get("detalle"));
        assertThat(d.path("formato").asText()).isEqualTo("csv");
        assertThat(d.path("nombre").asText()).isEqualTo("Kárdex");
        assertThat(d.path("fuente").asText()).isEqualTo("KARDEX");

        // Un formato no válido no deja la acción.
        var mala = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(REPORTES + "/" + id + "/exportacion?formato=docx")
                        .header("Authorization", "Bearer " + e.token()))
                .andReturn().getResponse();
        assertThat(mala.getStatus()).isEqualTo(400);
        assertThat(acciones("REPORTES.REPORTE_EXPORTADO")).hasSize(1);
    }
}
