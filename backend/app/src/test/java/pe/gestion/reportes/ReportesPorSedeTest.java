package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio completar-filtros-por-sede (issue #6), tareas 1.1 y 1.2: la ejecución, la vista previa y la descarga de un
 * reporte personalizado traen solo las filas de las sedes del usuario. Una empresa PRO con las sedes "Centro"
 * (principal) y "Norte", y un encargado asignado solo a "Norte".
 */
class ReportesPorSedeTest extends PruebaReportes {

    /** Fuentes declaradas de toda la empresa a propósito (sin columna de sede). Hoy ninguna. */
    private static final Set<String> DE_TODA_LA_EMPRESA = Set.of();

    private static final Set<String> FUENTES = Set.of("VENTAS_LINEAS", "VENTAS_DEVOLUCIONES", "VENTAS", "VENTAS_PAGOS",
            "CUENTAS_POR_COBRAR", "COBROS", "STOCK", "KARDEX", "COMPRAS_LINEAS", "CUENTAS_POR_PAGAR",
            "CAJA_MOVIMIENTOS", "CIERRES_CAJA", "GASTOS");

    @Autowired
    List<FuenteReporte> fuentes;

    private final LocalDate hoy = Fechas.hoy();

    private String centro;
    private String norte;
    private String tiendaNorte;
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

    private void vender(String sedeId, int cantidad, Object efectivo) {
        Map<String, Object> v = venta(List.of(linea(polo, cantidad)), null, efectivo);
        v.put("sedeId", sedeId);
        exigir(post_(VENTAS, e.token(), v), 201);
    }

    @BeforeEach
    void prepararSedes() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        sql(baseDe(e.id()), "UPDATE sede SET nombre = 'Centro' WHERE principal");
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        tiendaNorte = crear("/api/v1/almacenes", Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte));

        // Un almacén en cada sede con ingresos del mismo producto: 50 en la tienda de Centro y 20 en la de Norte.
        polo = producto("POLO", 50, 100, null, 50);
        crear("/api/v1/inventario/ingresos", Map.of("almacenId", tiendaNorte, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", polo, "cantidad", 20, "costoUnitario", 50))));

        // Ventas detalladas: 300 en Centro (queda 47) y 200 en Norte (queda 18).
        vender(centro, 3, 300);
        vender(norte, 2, 200);

        // Un movimiento de caja en cada sede, en sesiones cerradas.
        sql(baseDe(e.id()), """
                INSERT INTO caja (id, sede_id, codigo, nombre) VALUES
                    ('00000000-0000-0000-0000-0000000ca1c0', '%1$s', 'CC', 'Caja Centro'),
                    ('00000000-0000-0000-0000-0000000ca140', '%2$s', 'CN', 'Caja Norte');
                INSERT INTO caja_sesion (id, caja_id, sede_id, usuario_id, estado, fecha, abierta_en, fondo_inicial,
                                         esperado, contado, diferencia, guardado, queda)
                VALUES ('00000000-0000-0000-0000-000000005ec0', '00000000-0000-0000-0000-0000000ca1c0', '%1$s',
                        gen_random_uuid(), 'CERRADA', DATE '%3$s', now(), 0, 0, 0, 0, 0, 0),
                       ('00000000-0000-0000-0000-000000005e40', '00000000-0000-0000-0000-0000000ca140', '%2$s',
                        gen_random_uuid(), 'CERRADA', DATE '%3$s', now(), 0, 0, 0, 0, 0, 0);
                INSERT INTO caja_movimiento (id, sesion_id, tipo, origen, categoria, naturaleza, medio_pago, efectivo,
                                             monto, fecha_hora)
                VALUES (gen_random_uuid(), '00000000-0000-0000-0000-000000005ec0', 'EGRESO', 'MANUAL', 'LIMPIEZA',
                        'GASTO', 'EFECTIVO', TRUE, 100, now()),
                       (gen_random_uuid(), '00000000-0000-0000-0000-000000005e40', 'EGRESO', 'MANUAL', 'MOVILIDAD',
                        'GASTO', 'EFECTIVO', TRUE, 40, now());
                """.formatted(centro, norte, hoy));

        // Gastos fijos: "Luz Centro" de la sede Centro y "Contador" de toda la empresa (sin sede).
        sql(baseDe(e.id()), """
                INSERT INTO gasto_fijo (id, sede_id, nombre, categoria, frecuencia, meses, dia, mes_inicio, forma,
                                        monto, estimado)
                VALUES ('00000000-0000-0000-0000-0000000a57c0', '%1$s', 'Luz Centro', 'SERVICIOS', 'MENSUAL', 1, 15,
                        DATE '%2$s' - 30, 'FIJO', 150, NULL),
                       ('00000000-0000-0000-0000-0000000a57e0', NULL, 'Contador', 'SERVICIOS', 'MENSUAL', 1, 15,
                        DATE '%2$s' - 30, 'FIJO', 300, NULL);
                INSERT INTO gasto_obligacion (id, gasto_id, periodo_inicio, periodo_fin, vencimiento, categoria,
                                              estimado, monto, pagado, recibo, omitida)
                VALUES (gen_random_uuid(), '00000000-0000-0000-0000-0000000a57c0', DATE '%2$s' - 30, DATE '%2$s',
                        DATE '%2$s' + 5, 'SERVICIOS', NULL, 150, 0, FALSE, FALSE),
                       (gen_random_uuid(), '00000000-0000-0000-0000-0000000a57e0', DATE '%2$s' - 30, DATE '%2$s',
                        DATE '%2$s' + 5, 'SERVICIOS', NULL, 300, 0, FALSE, FALSE);
                """.formatted(centro, hoy));

        delNorte = usuarioDeSede(norte);
    }

    // ---------- Ejecución, vista previa y descarga con otro usuario ----------

    private JsonNode previaCon(String token, String fuente, Map<String, Object> diseno) {
        return exigir(post_(REPORTES + "/vista-previa", token, Map.of("fuente", fuente, "definicion", diseno)), 200);
    }

    private JsonNode ejecutarCon(String token, String id, Map<String, Object> cuerpo) {
        return exigir(post_(REPORTES + "/" + id + "/ejecucion", token, cuerpo), 200);
    }

    private Descarga exportar(String token, String id, String formato) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(REPORTES + "/" + id + "/exportacion?formato=" + formato)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentType(), r.getHeader("Content-Disposition"),
                    r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Líneas del CSV sin la marca de orden de bytes. */
    private static String[] lineasCsv(Descarga csv) {
        assertThat(csv.estado()).as(csv.texto()).isEqualTo(200);
        byte[] b = csv.bytes();
        int inicio = b.length >= 3 && b[0] == (byte) 0xEF ? 3 : 0;
        return new String(b, inicio, b.length - inicio, StandardCharsets.UTF_8).split("\r\n");
    }

    private static BigDecimal ultimoValor(String lineaCsv) {
        return new BigDecimal(lineaCsv.substring(lineaCsv.lastIndexOf(',') + 1).replace("\"", "").trim());
    }

    // ---------- Fuentes limitadas a las sedes del usuario ----------

    @Test
    void ventasAgrupadasPorSedeSoloDeMiSede() {
        String id = guardar("Ventas por sede", "VENTAS_LINEAS", diseno(List.of(col("sede"),
                col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("sede"),
                "grafico", Map.of("tipo", "BARRAS", "series", List.of("ventaNeta"))));

        JsonNode mio = ejecutarCon(delNorte, id, Map.of());
        assertThat(filasTexto(mio)).containsExactly("DETALLE:Norte|200", "TOTAL:|200");
        assertThat(textos(mio.path("totales"))).containsExactly("", "200");
        assertThat(mio.path("totalFilas").asInt()).isEqualTo(1);
        assertThat(textos(mio.path("grafico").path("categorias"))).containsExactly("Norte");
        assertThat(textos(mio.path("grafico").path("series").get(0).path("valores"))).containsExactly("200");

        // Con acceso a todas las sedes, el administrador ve los dos grupos y el total de la empresa.
        JsonNode todo = ejecutar(id);
        assertThat(filasTexto(todo)).containsExactly("DETALLE:Centro|300", "DETALLE:Norte|200", "TOTAL:|500");
        assertThat(textos(todo.path("grafico").path("categorias"))).containsExactly("Centro", "Norte");
    }

    @Test
    void kardexPorElAlmacenDeMiSede() {
        Map<String, Object> d = diseno(List.of(col("almacen"), col("tipo"), col("entrada"), col("salida")));
        JsonNode mio = previaCon(delNorte, "KARDEX", d);
        assertThat(filasTexto(mio)).containsExactlyInAnyOrder("DETALLE:Tienda Norte|INGRESO|20|0",
                "DETALLE:Tienda Norte|SALIDA|0|2");
        assertThat(mio.path("totalFilas").asInt()).isEqualTo(2);

        // El administrador ve también el ingreso inicial y la venta de la tienda de Centro.
        JsonNode todo = previa("KARDEX", d);
        assertThat(todo.path("totalFilas").asInt()).isEqualTo(4);
        assertThat(filasTexto(todo)).filteredOn(f -> !f.startsWith("DETALLE:Tienda Norte|")).hasSize(2);
    }

    @Test
    void descargaCsvDelStockDeMiSede() {
        String id = guardar("Stock", "STOCK", diseno(List.of(col("almacen"), col("productoCodigo"),
                col("cantidad", "total", "SUMA"))));

        String[] mio = lineasCsv(exportar(delNorte, id, "csv"));
        assertThat(mio).hasSize(3);
        assertThat(mio[1]).startsWith("Tienda Norte,POLO,");
        assertThat(ultimoValor(mio[1])).isEqualByComparingTo("18");
        assertThat(mio[2]).startsWith("Total,");
        assertThat(ultimoValor(mio[2])).isEqualByComparingTo("18");

        // El administrador descarga las dos tiendas: 47 en Centro y 18 en Norte.
        String[] todo = lineasCsv(exportar(e.token(), id, "csv"));
        assertThat(todo).hasSize(4);
        assertThat(ultimoValor(todo[3])).isEqualByComparingTo("65");
    }

    @Test
    void movimientosDeCajaSoloDeMiSede() {
        String id = guardar("Egresos por caja", "CAJA_MOVIMIENTOS", diseno(List.of(col("caja"), col("monto"))));
        assertThat(filasTexto(ejecutarCon(delNorte, id, Map.of()))).containsExactly("DETALLE:Caja Norte|40");
        assertThat(filasTexto(ejecutar(id))).containsExactly("DETALLE:Caja Centro|100", "DETALLE:Caja Norte|40");
    }

    // ---------- Filtro por una sede ajena ----------

    @Test
    void reporteGuardadoDeOtraSedeSaleVacio() {
        String id = guardar("Ventas de Centro", "VENTAS", diseno(List.of(col("sede"), col("total")),
                "filtros", List.of(filtro("sede", "IGUAL", "valor", "Centro"))));

        JsonNode mio = ejecutarCon(delNorte, id, Map.of());
        assertThat(mio.path("filas")).isEmpty();
        assertThat(mio.path("totalFilas").asInt()).isZero();

        assertThat(filasTexto(ejecutar(id))).containsExactly("DETALLE:Centro|300");
    }

    @Test
    void filtroAdicionalQueExcluyeMiSedeSaleVacio() {
        String id = guardar("Ventas", "VENTAS", diseno(List.of(col("sede"), col("total"))));
        Map<String, Object> sinNorte = Map.of("filtros", List.of(filtro("sede", "DISTINTO", "valor", "Norte")));

        JsonNode mio = ejecutarCon(delNorte, id, sinNorte);
        assertThat(mio.path("filas")).isEmpty();
        assertThat(mio.path("totalFilas").asInt()).isZero();
        assertThat(mio.toString()).doesNotContain("Centro");
        // Sin el filtro, solo su venta.
        assertThat(filasTexto(ejecutarCon(delNorte, id, Map.of()))).containsExactly("DETALLE:Norte|200");

        assertThat(filasTexto(ejecutar(id, "filtros", sinNorte.get("filtros")))).containsExactly("DETALLE:Centro|300");
    }

    // ---------- Registros de toda la empresa ----------

    @Test
    void gastosDeTodaLaEmpresaSeVenYLosDeOtraSedeNo() {
        String id = guardar("Gastos", "GASTOS", diseno(List.of(col("gasto"), col("monto"))));
        assertThat(filasTexto(ejecutarCon(delNorte, id, Map.of()))).containsExactly("DETALLE:Contador|300");
        assertThat(filasTexto(ejecutar(id))).containsExactly("DETALLE:Contador|300", "DETALLE:Luz Centro|150");
    }

    // ---------- Sede declarada en cada fuente ----------

    @Test
    void todasLasFuentesDeclaranSuColumnaDeSede() {
        assertThat(fuentes).extracting(FuenteReporte::codigo).containsExactlyInAnyOrderElementsOf(FUENTES);
        for (FuenteReporte f : fuentes) {
            if (DE_TODA_LA_EMPRESA.contains(f.codigo())) {
                assertThat(f.columnaSede()).as(f.codigo()).isNull();
                continue;
            }
            assertThat(f.columnaSede()).as(f.codigo() + " sin columna de sede").isNotNull();
            // La columna existe en la vista y no es un campo de la fuente.
            assertThat(vista("SELECT column_name FROM information_schema.columns WHERE table_schema = current_schema()"
                    + " AND table_name = '" + f.vista() + "' AND column_name = '" + f.columnaSede() + "'"))
                    .as(f.vista() + "." + f.columnaSede()).hasSize(1);
            assertThat(f.campos()).as(f.codigo()).noneMatch(c -> c.columna().equals(f.columnaSede()));
        }
    }

    @Test
    void elCatalogoNoMuestraLaColumnaDeSede() {
        for (JsonNode f : elementos(exigir(get_(REPORTES + "/fuentes", delNorte), 200))) {
            assertThat(f.has("columnaSede")).as(f.path("codigo").asText()).isFalse();
            for (JsonNode c : elementos(f.path("campos"))) {
                assertThat(c.path("codigo").asText()).isNotIn("sedeId", "sede_id");
            }
        }

        Respuesta columna = post_(REPORTES + "/vista-previa", delNorte, Map.of("fuente", "VENTAS",
                "definicion", diseno(List.of(col("sedeId")))));
        assertThat(columna.estado()).isEqualTo(400);
        assertThat(columna.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("columnas[0].codigo");

        Map<String, Object> conFiltro = new HashMap<>(diseno(List.of(col("total")),
                "filtros", List.of(filtro("sedeId", "IGUAL", "valor", centro))));
        Respuesta filtro = post_(REPORTES + "/vista-previa", delNorte, Map.of("fuente", "VENTAS",
                "definicion", conFiltro));
        assertThat(filtro.estado()).isEqualTo(400);
        assertThat(filtro.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("filtros[0].campo");
        assertThat(post_(REPORTES, e.token(), reporte("Con sede", "VENTAS", diseno(List.of(col("sede_id")))))
                .estado()).isEqualTo(400);
    }
}
