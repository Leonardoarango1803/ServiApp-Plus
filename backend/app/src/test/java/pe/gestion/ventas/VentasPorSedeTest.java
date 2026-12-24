package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PruebaPrecios;

/**
 * Cambio completar-filtros-por-sede (issue #9), tarea 4.1: la anulación de una venta exige acceso a su sede, el detalle
 * por id de una venta o de un reporte diario de otra sede responde 404 y el uso de promociones sin {@code sedeId} suma
 * solo las sedes del usuario. Una empresa PRO con las sedes "Centro" (principal) y "Norte", y un encargado asignado
 * solo a "Norte".
 */
class VentasPorSedeTest extends PruebaPrecios {

    private String centro;
    private String norte;
    private String tiendaNorte;
    private String ropa;
    private String polo;
    private String delNorte;

    // ---------- Preparación ----------

    private String crear(String url, Map<String, ?> cuerpo) {
        return exigir(post_(url, e.token(), cuerpo), 201).path("id").asText();
    }

    /** Usuario con todos los permisos del administrador salvo CONFIGURACION:TODAS_LAS_SEDES, asignado solo a la sede. */
    private String usuarioDeSede(String sedeId) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Encargado", "permisos", permisos));
        String correo = "norte" + e.ruc() + "@empresa.test";
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado Norte",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(inv.estado()).as(inv.cuerpo().toString()).isEqualTo(201);
        assertThat(put_("/api/v1/usuarios/" + inv.texto("id") + "/sedes", e.token(),
                Map.of("sedeIds", List.of(sedeId), "sedePorDefectoId", sedeId)).estado()).isEqualTo(200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    @BeforeEach
    void prepararSedes() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        tiendaNorte = crear("/api/v1/almacenes", Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte));
        ropa = categoria("Ropa", null);
        // 20 en la tienda de Centro y 20 en la de Norte.
        polo = producto("POLO", 20, 40, ropa, 20);
        crear("/api/v1/inventario/ingresos", Map.of("almacenId", tiendaNorte, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", polo, "cantidad", 20, "costoUnitario", 20))));
        delNorte = usuarioDeSede(norte);
    }

    /** Venta en efectivo del administrador en la sede, por el total que calcula el sistema. */
    private String vendida(String sedeId, int cantidad, String cupon) {
        Map<String, Object> v = venta(List.of(linea(polo, cantidad)), cupon, null);
        v.put("sedeId", sedeId);
        BigDecimal total = exigir(post_(VENTAS + "/calculo", e.token(), v), 200).path("total").decimalValue();
        v.put("pagos", List.of(pago("EFECTIVO", total)));
        return exigir(post_(VENTAS, e.token(), v), 201).path("id").asText();
    }

    private Respuesta anular(String token, String ventaId) {
        return post_(VENTAS + "/" + ventaId + "/anulacion", token, Map.of("motivo", "Error de registro"));
    }

    private BigDecimal stockDe(String sedeId) {
        return exigir(get_("/api/v1/inventario/productos/" + polo + "/stock?sedeId=" + sedeId, e.token()), 200)
                .path("total").decimalValue();
    }

    private List<String> origenes(String sesion) {
        List<String> r = new ArrayList<>();
        sesion(e.token(), sesion).path("movimientos").forEach(m -> r.add(m.path("origen").asText()));
        return r;
    }

    // ---------- Anulación de una venta de otra sede ----------

    @Test
    void anularVentaDeOtraSedeDa403SinCambiarNada() {
        String cajaCentro = crear("/api/v1/cajas", Map.of("sedeId", centro, "codigo", "C-CEN", "nombre", "Caja Centro"));
        String sesion = abrirOk(e.token(), cajaCentro, 100);
        String venta = vendida(centro, 2, null);
        assertThat(stockDe(centro)).isEqualByComparingTo("18");
        BigDecimal esperado = d(sesion(e.token(), sesion).path("esperado"));
        assertThat(esperado).isEqualByComparingTo("180");

        Respuesta r = anular(delNorte, venta);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        // La venta, su stock y su caja quedan sin cambios.
        JsonNode v = exigir(get_(VENTAS + "/" + venta, e.token()), 200);
        assertThat(v.path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(v.path("motivoAnulacion").isNull() || v.path("motivoAnulacion").isMissingNode()).isTrue();
        assertThat(stockDe(centro)).isEqualByComparingTo("18");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo(esperado);
        assertThat(origenes(sesion)).doesNotContain("ANULACION_VENTA");

        // Con acceso a todas las sedes, el administrador la anula como hoy.
        Respuesta admin = anular(e.token(), venta);
        assertThat(admin.estado()).as(admin.cuerpo().toString()).isEqualTo(200);
        assertThat(admin.texto("estado")).isEqualTo("ANULADA");
        assertThat(stockDe(centro)).isEqualByComparingTo("20");
        assertThat(origenes(sesion)).contains("ANULACION_VENTA");
    }

    @Test
    void anularVentaDeMiSede() {
        String venta = vendida(norte, 2, null);
        assertThat(stockDe(norte)).isEqualByComparingTo("18");

        Respuesta r = anular(delNorte, venta);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("estado")).isEqualTo("ANULADA");
        assertThat(stockDe(norte)).isEqualByComparingTo("20");
    }

    // ---------- Detalle por id de registros de otra sede ----------

    @Test
    void ventaDeOtraSedePorIdDa404() {
        String deCentro = vendida(centro, 1, null);
        String deNorte = vendida(norte, 1, null);

        assertThat(get_(VENTAS + "/" + deCentro, delNorte).estado()).isEqualTo(404);
        assertThat(get_(VENTAS + "/" + UUID.randomUUID(), delNorte).estado()).isEqualTo(404);
        assertThat(exigir(get_(VENTAS + "/" + deNorte, delNorte), 200).path("sedeId").asText()).isEqualTo(norte);

        // Con acceso a todas las sedes, como hoy.
        assertThat(exigir(get_(VENTAS + "/" + deCentro, e.token()), 200).path("sedeId").asText()).isEqualTo(centro);
        assertThat(get_(VENTAS + "/" + deNorte, e.token()).estado()).isEqualTo(200);
    }

    @Test
    void reporteDiarioDeOtraSedePorIdDa404() {
        modoVentas("AMBOS");
        String deCentro = exigir(post_(VENTAS + "/reportes-diarios", e.token(), Map.of("sedeId", centro,
                "total", 100, "pagos", List.of(pago("EFECTIVO", 100)))), 201).path("id").asText();
        String deNorte = exigir(post_(VENTAS + "/reportes-diarios", e.token(), Map.of("sedeId", norte,
                "total", 60, "pagos", List.of(pago("EFECTIVO", 60)))), 201).path("id").asText();

        assertThat(get_(VENTAS + "/reportes-diarios/" + deCentro, delNorte).estado()).isEqualTo(404);
        assertThat(get_(VENTAS + "/reportes-diarios/" + UUID.randomUUID(), delNorte).estado()).isEqualTo(404);
        assertThat(exigir(get_(VENTAS + "/reportes-diarios/" + deNorte, delNorte), 200).path("total").decimalValue())
                .isEqualByComparingTo("60");

        // Con acceso a todas las sedes, como hoy.
        assertThat(exigir(get_(VENTAS + "/reportes-diarios/" + deCentro, e.token()), 200).path("sedeId").asText())
                .isEqualTo(centro);
        assertThat(get_(VENTAS + "/reportes-diarios/" + deNorte, e.token()).estado()).isEqualTo(200);
    }

    // ---------- Uso de promociones por sede ----------

    @Test
    void usoDePromocionesSinSedeSoloDeMisSedes() {
        crearPromocion("Fiestas Patrias", "DESCUENTO", Map.of("porcentaje", 15, "categorias", List.of(ropa)));
        crearCupon("CENTRO10", "PORCENTAJE", 10, Map.of("tope", 20, "minimo", 50, "limiteUsos", 100));
        vendida(centro, 3, "CENTRO10");   // promoción: 3 unidades y 18 de descuento; cupón usado en Centro
        vendida(norte, 2, null);          // promoción: 2 unidades y 12 de descuento
        String hoy = Fechas.hoy().toString();
        String uso = PROMOCIONES + "/uso?desde=" + hoy + "&hasta=" + hoy;

        JsonNode mio = exigir(get_(uso, delNorte), 200);
        assertThat(mio.path("promociones")).hasSize(1);
        JsonNode fiestas = mio.path("promociones").get(0);
        assertThat(fiestas.path("nombre").asText()).isEqualTo("Fiestas Patrias");
        assertThat(fiestas.path("lineas").asLong()).isEqualTo(1);
        assertThat(fiestas.path("unidades").decimalValue()).isEqualByComparingTo("2");
        assertThat(fiestas.path("descuento").decimalValue()).isEqualByComparingTo("12");
        assertThat(mio.path("cupones")).isEmpty();
        assertThat(mio.path("descuentoPromociones").decimalValue()).isEqualByComparingTo("12");
        assertThat(mio.path("descuentoCupones").decimalValue()).isEqualByComparingTo("0");

        // Con sedeId: su sede como hoy; otra sede, 403 como hoy.
        JsonNode propia = exigir(get_(uso + "&sedeId=" + norte, delNorte), 200);
        assertThat(propia.path("promociones").get(0).path("lineas").asLong()).isEqualTo(1);
        Respuesta ajena = get_(uso + "&sedeId=" + centro, delNorte);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        // Con acceso a todas las sedes, toda la empresa como hoy.
        JsonNode todo = exigir(get_(uso, e.token()), 200);
        assertThat(todo.path("promociones").get(0).path("lineas").asLong()).isEqualTo(2);
        assertThat(todo.path("promociones").get(0).path("unidades").decimalValue()).isEqualByComparingTo("5");
        assertThat(todo.path("promociones").get(0).path("descuento").decimalValue()).isEqualByComparingTo("30");
        assertThat(todo.path("cupones")).hasSize(1);
        assertThat(todo.path("cupones").get(0).path("codigo").asText()).isEqualTo("CENTRO10");
        assertThat(todo.path("cupones").get(0).path("usos").asLong()).isEqualTo(1);
        assertThat(exigir(get_(uso + "&sedeId=" + centro, e.token()), 200).path("cupones")).hasSize(1);
    }
}
