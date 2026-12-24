package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;

/** Tareas 1.1 a 1.3: módulo COMPRAS, su catálogo de configuración y la migración de una empresa existente. */
class ComprasMigracionTest extends PruebaCompras {

    @Autowired
    MigradorEmpresas migrador;

    private JsonNode item(String lista, String codigo) {
        for (JsonNode i : get_("/api/v1/listas/" + lista + "?incluirInactivos=true", e.token()).cuerpo()) {
            if (i.path("codigo").asText().equals(codigo)) return i;
        }
        return null;
    }

    private List<String> permisos() {
        return mapper.convertValue(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"),
                mapper.getTypeFactory().constructCollectionType(List.class, String.class));
    }

    @Test
    void empresaDeRopaTieneComprasConPermisosListasYCategorias() {
        assertThat(get_("/api/v1/modulos/disponibles", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("COMPRAS");
        assertThat(permisos()).contains("COMPRAS:VER", "COMPRAS:ANOTAR", "COMPRAS:GESTIONAR", "COMPRAS:RECIBIR",
                "COMPRAS:APROBAR", "COMPRAS:PAGAR");
        assertThat(item("TALLA", "M")).isNotNull();
        assertThat(item("TALLA", "28")).isNotNull();
        assertThat(item("COLOR", "ROJO")).isNotNull();
        assertThat(item("AGENCIA_ENCOMIENDA", "SHALOM")).isNotNull();
        assertThat(item("MOTIVO_NO_COMPRA", "NO_HABIA")).isNotNull();
        assertThat(item("TIPO_COMPROBANTE_COMPRA", "FACTURA")).isNotNull();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "ENCOMIENDA").path("atributos").path("naturaleza").asText())
                .isEqualTo("GASTO");
        assertThat(item("CATEGORIA_EGRESO_CAJA", "PASAJES_MERCADERIA").path("atributos").path("naturaleza").asText())
                .isEqualTo("GASTO");
        JsonNode pago = item("CATEGORIA_EGRESO_CAJA", "PAGO_PROVEEDOR");
        assertThat(pago.path("atributos").path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(pago.path("atributos").path("sistema").asBoolean()).isTrue();
    }

    @Test
    void tallaEnUsoNoSeBorraYUnaNuevaSeAgrega() {
        // La empresa agrega su propia talla y la usa en la lista
        for (String t : List.of("40", "42")) {
            assertThat(post_("/api/v1/listas/TALLA", e.token(), Map.of("codigo", t, "nombre", t)).estado())
                    .isEqualTo(201);
        }
        JsonNode l = anotar(e.token(), "descripcion", "Jean dama", "tallas", List.of("40", "m"));
        assertThat(l.path("tallas").toString()).isEqualTo("[\"40\",\"M\"]");
        assertThat(delete_("/api/v1/listas/TALLA/items/40", e.token()).estado()).isEqualTo(409);
        // En uso sí se desactiva, y ya no se acepta en líneas nuevas
        assertThat(patch_("/api/v1/listas/TALLA/items/40", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/compras/listas/" + sede + "/lineas", e.token(),
                Map.of("descripcion", "Jean", "tallas", List.of("40"))).estado()).isEqualTo(400);
        assertThat(delete_("/api/v1/listas/TALLA/items/42", e.token()).estado()).isEqualTo(204);
        // Una talla desconocida se rechaza
        Respuesta r = post_("/api/v1/compras/listas/" + sede + "/lineas", e.token(),
                Map.of("descripcion", "Polo", "tallas", List.of("XXXL")));
        assertThat(r.estado()).isEqualTo(400);
    }

    @Test
    void empresaExistenteRecibeComprasAlMigrar() {
        String base = baseDe(e.id());
        sql(base, EsquemaAnterior.SIN_MULTI_SEDE);
        sql(base, EsquemaAnterior.SIN_MESA_AYUDA);
        sql(base, EsquemaAnterior.SIN_PAGOS_EN_LINEA);
        sql(base, EsquemaAnterior.SIN_PROMOCIONES_POR_CANAL);
        sql(base, EsquemaAnterior.SIN_TIENDA_WEB);
        sql(base, EsquemaAnterior.SIN_VARIANTES);
        sql(base, EsquemaAnterior.SIN_REPORTES);
        sql(base, EsquemaAnterior.SIN_SIMULADORES);
        sql(base, EsquemaAnterior.SIN_PRECIOS);
        sql(base, EsquemaAnterior.SIN_NOTIFICACIONES);
        sql(base, EsquemaAnterior.SIN_GASTOS_ALQUILERES);
        sql(base, EsquemaAnterior.SIN_FINANZAS);
        sql(base, EsquemaAnterior.SIN_COMPRAS);
        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);
        assertThat(item("AGENCIA_ENCOMIENDA", "OLVA")).isNotNull();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "PAGO_PROVEEDOR")).isNotNull();
        assertThat(item("TALLA", "XL")).isNotNull();
        String p = proveedor("Textiles Gamarra");
        assertThat(get_("/api/v1/proveedores/" + p, e.token()).estado()).isEqualTo(200);
    }
}
