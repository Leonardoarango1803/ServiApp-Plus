package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 2.1 y 2.2: registro de proveedores, plazo de crédito, búsqueda, desactivación e historial de costos. */
class ProveedoresTest extends PruebaCompras {

    @Test
    void registroValidacionesYPlazos() {
        Respuesta rosita = post_("/api/v1/proveedores", e.token(), Map.of("nombre", "Confecciones Rosita",
                "whatsapp", "987654321", "lugar", "Gamarra, galería El Rey, stand 214"));
        assertThat(rosita.estado()).as(rosita.cuerpo().toString()).isEqualTo(201);
        assertThat(rosita.cuerpo().path("activo").asBoolean()).isTrue();
        assertThat(rosita.cuerpo().path("plazoCreditoDias").asInt()).isEqualTo(15);

        Respuesta ruc = post_("/api/v1/proveedores", e.token(), Map.of("nombre", "Otro", "tipoDocumento", "RUC",
                "numeroDocumento", "2061234567"));
        assertThat(ruc.estado()).isEqualTo(400);
        assertThat(ruc.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("numeroDocumento");

        assertThat(post_("/api/v1/proveedores", e.token(), Map.of("nombre", "confecciones rosita")).estado())
                .isEqualTo(409);

        Respuesta norte = post_("/api/v1/proveedores", e.token(), Map.of("nombre", "Textil Norte",
                "tipoDocumento", "RUC", "numeroDocumento", "20612345671", "plazoCreditoDias", 30));
        assertThat(norte.estado()).as(norte.cuerpo().toString()).isEqualTo(201);
        assertThat(norte.cuerpo().path("plazoCreditoDias").asInt()).isEqualTo(30);

        // Su compra a crédito vence a los 30 días
        JsonNode compra = comprarOk(mapa("proveedorId", norte.texto("id"), "fecha", "2026-12-01",
                "lineas", List.of(lineaCompra("Polo básico", 10, 16.50))));
        assertThat(compra.path("documento").path("vencimiento").asText()).isEqualTo("2026-12-31");

        // El plazo por defecto sigue al parámetro de la empresa
        assertThat(put_("/api/v1/parametros/PLAZO_CREDITO_PROVEEDOR", e.token(), Map.of("valor", "20")).estado())
                .isEqualTo(200);
        assertThat(exigir(post_("/api/v1/proveedores", e.token(), Map.of("nombre", "Sur")), 201)
                .path("plazoCreditoDias").asInt()).isEqualTo(20);
    }

    @Test
    void busquedaPorTelefonoConDeudaYDesactivado() {
        String rosita = proveedor("Confecciones Rosita", "whatsapp", "987654321");
        proveedor("Textil Norte", "telefono", "014445566");
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), Map.of("proveedorId", rosita,
                "monto", 300, "emision", "2026-11-20", "nota", "Saldo del cuaderno")), 201);

        JsonNode r = exigir(get_("/api/v1/proveedores?texto=987654", e.token()), 200);
        assertThat(r.path("contenido")).hasSize(1);
        assertThat(r.path("contenido").get(0).path("nombre").asText()).isEqualTo("Confecciones Rosita");
        assertThat(d(r.path("contenido").get(0).path("deuda"))).isEqualByComparingTo("300");

        exigir(patch_("/api/v1/proveedores/" + rosita + "/estado", e.token(), Map.of("activo", false)), 200);
        Respuesta compra = comprar(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Polo", 1, 10))));
        assertThat(compra.estado()).isEqualTo(400);
        // La deuda se sigue pagando
        Respuesta abono = post_("/api/v1/cuentas-por-pagar/abonos", e.token(), Map.of("proveedorId", rosita,
                "origen", "EXTERNO", "medio", "YAPE", "monto", 100));
        assertThat(abono.estado()).as(abono.cuerpo().toString()).isEqualTo(201);
        assertThat(d(abono.cuerpo().path("deudaProveedor"))).isEqualByComparingTo("200");
    }

    @Test
    void historialDeCostosPorProveedor() {
        String polo = producto("POL-001", 30, 0);
        String rosita = proveedor("Confecciones Rosita");
        String norte = proveedor("Textil Norte");
        comprarOk(mapa("proveedorId", rosita, "fecha", "2026-11-02", "pagos", List.of(pagoCompra("EXTERNO", 180,
                "medio", "EFECTIVO")), "lineas", List.of(lineaCompra(null, 10, 18, "productoId", polo))));
        comprarOk(mapa("proveedorId", norte, "fecha", "2026-12-03", "pagos", List.of(pagoCompra("EXTERNO", 165,
                "medio", "EFECTIVO")), "lineas", List.of(lineaCompra(null, 10, 16.50, "productoId", polo))));
        comprarOk(mapa("fecha", "2026-12-04", "pagos", List.of(pagoCompra("EXTERNO", 85, "medio", "EFECTIVO")),
                "lineas", List.of(lineaCompra(null, 5, 17, "productoId", polo))));

        JsonNode h = exigir(get_("/api/v1/proveedores/costos?productoId=" + polo, e.token()), 200);
        JsonNode ultimos = h.path("ultimos");
        assertThat(ultimos).hasSize(3);
        assertThat(ultimos.get(0).path("proveedor").asText()).isEqualTo("Sin proveedor");
        assertThat(d(ultimos.get(0).path("costoUnitario"))).isEqualByComparingTo("17");
        assertThat(ultimos.get(1).path("proveedor").asText()).isEqualTo("Textil Norte");
        assertThat(d(ultimos.get(1).path("costoUnitario"))).isEqualByComparingTo("16.50");
        assertThat(ultimos.get(2).path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(d(ultimos.get(2).path("costoUnitario"))).isEqualByComparingTo("18");
        assertThat(h.path("historial")).hasSize(3);
    }

    /** Cambio ocultar-deuda-de-proveedores (issue #43): la deuda solo llega a quien tiene COMPRAS:VER o COMPRAS:PAGAR. */
    @Test
    void laDeudaSoloLlegaAQuienVeLasCuentasPorPagar() {
        String rosita = proveedor("Confecciones Rosita", "whatsapp", "987654321", "lugar", "Gamarra");
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), Map.of("proveedorId", rosita,
                "monto", 300, "emision", "2026-11-20", "nota", "Saldo del cuaderno")), 201);
        String anota = usuario("Anota", Set.of("COMPRAS:ANOTAR"));
        String paga = usuario("Paga", Set.of("COMPRAS:PAGAR"));

        // Quien solo anota encuentra al proveedor con sus demás datos, sin el campo de la deuda.
        JsonNode delQueAnota = exigir(get_("/api/v1/proveedores?texto=987654", anota), 200).path("contenido").get(0);
        assertThat(delQueAnota.path("nombre").asText()).isEqualTo("Confecciones Rosita");
        assertThat(delQueAnota.path("lugar").asText()).isEqualTo("Gamarra");
        assertThat(delQueAnota.has("deuda")).isFalse();

        // Quien paga la ve.
        JsonNode delQuePaga = exigir(get_("/api/v1/proveedores?texto=987654", paga), 200).path("contenido").get(0);
        assertThat(d(delQuePaga.path("deuda"))).isEqualByComparingTo("300");
        assertThat(d(exigir(get_("/api/v1/proveedores/" + rosita, paga), 200).path("deuda")))
                .isEqualByComparingTo("300");
    }

    @Test
    void quienSoloGestionaProveedoresNoVeLaDeuda() {
        String rosita = proveedor("Confecciones Rosita", "whatsapp", "987654321", "lugar", "Gamarra");
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), Map.of("proveedorId", rosita,
                "monto", 300, "emision", "2026-11-20", "nota", "Saldo del cuaderno")), 201);
        String gestiona = usuario("Gestiona", Set.of("COMPRAS:GESTIONAR"));
        String ve = usuario("Consulta", Set.of("COMPRAS:VER"));

        // Quien tiene COMPRAS:VER la ve.
        assertThat(d(exigir(get_("/api/v1/proveedores/" + rosita, ve), 200).path("deuda"))).isEqualByComparingTo("300");

        // Quien solo gestiona proveedores no la ve en la ficha ni al editar o desactivar.
        assertThat(exigir(get_("/api/v1/proveedores/" + rosita, gestiona), 200).has("deuda")).isFalse();
        assertThat(exigir(put_("/api/v1/proveedores/" + rosita, gestiona, Map.of("nombre", "Confecciones Rosita",
                "telefono", "014445566")), 200).has("deuda")).isFalse();
        assertThat(exigir(patch_("/api/v1/proveedores/" + rosita + "/estado", gestiona, Map.of("activo", false)), 200)
                .has("deuda")).isFalse();
        assertThat(exigir(get_("/api/v1/proveedores?texto=Rosita", gestiona), 200).path("contenido").get(0)
                .has("deuda")).isFalse();
    }
}
