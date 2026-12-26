package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio limitar-compras-por-sede (issue #12): un usuario limitado a NORTE no ve ni cambia compras, pedidos,
 * recepciones, abonos ni adjuntos de CENTRO, no paga con sus cuentas y no cuenta su deuda ni sus costos.
 */
class ComprasPorSedeTest extends PruebaCompras {

    private static final String C = "/api/v1/compras/";
    private static final String R = "/api/v1/compras/recepciones/";
    private static final String P = "/api/v1/cuentas-por-pagar/";
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    private String norte;
    private String delNorte;
    private String rosita;

    private JsonNode bien(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return bien(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    private static void exigirTodas(Map<String, Supplier<Respuesta>> casos, int estado, String codigo) {
        List<String> fallas = new ArrayList<>();
        casos.forEach((nombre, caso) -> {
            Respuesta r = caso.get();
            if (r.estado() != estado || codigo != null && !codigo.equals(r.codigo())) {
                fallas.add(nombre + ": " + r.estado() + " " + r.cuerpo());
            }
        });
        assertThat(fallas).isEmpty();
    }

    private static void prohibidas(Map<String, Supplier<Respuesta>> casos) {
        exigirTodas(casos, 403, "SEDE_NO_PERMITIDA");
    }

    private static void noExisten(Map<String, Supplier<Respuesta>> casos) {
        exigirTodas(casos, 404, null);
    }

    private String usuarioDe(String nombre, String... sedes) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Rol " + nombre, "permisos", permisos));
        String correo = nombre + e.ruc() + "@empresa.test";
        String id = bien(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        bien(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedes),
                "sedePorDefectoId", sedes[0])));
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    /** Compra a crédito de una línea en la sede. */
    private Map<String, Object> aCredito(String sedeId, Object cantidad, Object costo, Object... linea) {
        return mapa("sedeId", sedeId, "proveedorId", rosita, "lineas",
                List.of(lineaCompra("Polo", cantidad, costo, linea)));
    }

    private Respuesta conClave(String ruta, String token, String clave, Map<String, Object> datos) {
        return ejecutar(post(ruta).header("Idempotency-Key", clave), token, datos);
    }

    private Respuesta adjuntar(String token, String tipo, String id) {
        return ejecutar(multipart(adjuntosDe(tipo, id))
                .file(new MockMultipartFile("archivo", "foto.png", "image/png", PNG)), token, null);
    }

    private static String adjuntosDe(String tipo, String id) {
        return C + ("compras".equals(tipo) ? "" : tipo + "/") + id + "/adjuntos";
    }

    private String cuenta(String nombre, String sedeId) {
        return crear("/api/v1/cuentas-dinero", mapa("nombre", nombre, "tipo", "BANCO", "entidad", "BCP", "sedeId",
                sedeId, "saldoInicial", 1000));
    }

    @BeforeEach
    void prepararSedes() {
        bien(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        rosita = proveedor("Confecciones Rosita");
        delNorte = usuarioDe("norte", norte);
    }

    @Test
    void comprasDeOtraSede() {
        String id = comprarOk(aCredito(sede, 10, 30)).path("id").asText();
        JsonNode antes = bien(get_(C + id, e.token()));
        noExisten(Map.of("detalle", () -> get_(C + id, delNorte)));
        prohibidas(Map.of(
                "comprobante", () -> put_(C + id + "/comprobante", delNorte, Map.of("tipoComprobante", "FACTURA", "serie",
                        "F001", "numero", "1")),
                "anular", () -> post_(C + id + "/anulacion", delNorte, Map.of("motivo", "Error"))));
        assertThat(bien(get_(C + id, e.token()))).isEqualTo(antes);
        bien(post_(C + id + "/anulacion", e.token(), Map.of("motivo", "Error")));
        prohibidas(Map.of("anular una anulada", () -> post_(C + id + "/anulacion", delNorte, Map.of("motivo", "Error"))));

        String propia = bien(post_("/api/v1/compras", delNorte, aCredito(norte, 1, 5))).path("id").asText();
        bien(get_(C + propia, delNorte));
        bien(post_(C + propia + "/anulacion", delNorte, Map.of("motivo", "Error")));
    }

    @Test
    void clavesRepetidasDeOtraSede() {
        bien(conClave("/api/v1/compras", e.token(), "compra-c", aCredito(sede, 10, 30)));
        Map<String, Object> abono = mapa("sedeId", sede, "proveedorId", rosita, "monto", 50, "origen", "EXTERNO",
                "medio", "Yape");
        bien(conClave(P + "abonos", e.token(), "abono-c", abono));
        prohibidas(Map.of(
                "compra", () -> conClave("/api/v1/compras", delNorte, "compra-c", aCredito(norte, 1, 1)),
                "abono", () -> conClave(P + "abonos", delNorte, "abono-c", abono)));
        assertThat(bien(get_("/api/v1/compras", e.token())).path("cantidad").asInt()).isEqualTo(1);
        assertThat(conClave("/api/v1/compras", e.token(), "compra-c", aCredito(sede, 10, 30)).estado()).isEqualTo(200);
        bien(conClave("/api/v1/compras", delNorte, "compra-n", aCredito(norte, 1, 1)));
        assertThat(conClave("/api/v1/compras", delNorte, "compra-n", aCredito(norte, 1, 1)).estado()).isEqualTo(200);
    }

    @Test
    void adjuntosDeOtraSede() {
        String compra = comprarOk(aCredito(sede, 10, 30)).path("id").asText();
        String recepcion = recibir(mapa("sedeId", sede, "origen", "ENTREGA_DIRECTA", "lineas",
                List.of(mapa("descripcion", "Polo", "cantidad", 5)))).path("id").asText();
        anotar(e.token(), "descripcion", "Polo", "cantidad", 5);
        String pedido = enviar(e.token()).path("id").asText();
        Map.of("compras", compra, "recepciones", recepcion, "pedidos", pedido).forEach((tipo, id) -> {
            String foto = bien(adjuntar(e.token(), tipo, id)).path("id").asText();
            String url = adjuntosDe(tipo, id);
            noExisten(Map.of(tipo + " listar", () -> get_(url, delNorte),
                    tipo + " descargar", () -> get_(url + "/" + foto, delNorte)));
            prohibidas(Map.of(tipo + " adjuntar", () -> adjuntar(delNorte, tipo, id),
                    tipo + " quitar", () -> delete_(url + "/" + foto, delNorte)));
            assertThat(bien(get_(url, e.token()))).hasSize(1);
        });
        String propia = bien(post_("/api/v1/compras", delNorte, aCredito(norte, 1, 5))).path("id").asText();
        String foto = bien(adjuntar(delNorte, "compras", propia)).path("id").asText();
        bien(delete_(adjuntosDe("compras", propia) + "/" + foto, delNorte));
    }

    @Test
    void pedidosDeOtraSede() {
        String l = anotar(e.token(), "descripcion", "Polo", "cantidad", 5).path("id").asText();
        Map<String, Object> cambio = Map.of("descripcion", "Otro", "cantidad", 1);
        String abierta = lista().path("id").asText();
        noExisten(Map.of("lista abierta", () -> get_(C + "pedidos/" + abierta, delNorte)));
        prohibidas(Map.of("editar línea", () -> put_(C + "pedidos/lineas/" + l, delNorte, cambio),
                "quitar línea", () -> delete_(C + "pedidos/lineas/" + l, delNorte)));
        String id = enviar(e.token()).path("id").asText();
        JsonNode antes = pedido(id);
        noExisten(Map.of("detalle", () -> get_(C + "pedidos/" + id, delNorte),
                "mensaje", () -> get_(C + "pedidos/" + id + "/mensaje", delNorte),
                "resumen", () -> get_(C + "pedidos/" + id + "/resumen", delNorte),
                "trazabilidad", () -> get_(C + "pedidos/lineas/" + l + "/trazabilidad", delNorte)));
        prohibidas(Map.of(
                "editar enviada", () -> put_(C + "pedidos/lineas/" + l, delNorte, cambio),
                "marcar", () -> post_(C + "pedidos/lineas/" + l + "/marca", delNorte, Map.of("estado", "COMPRADO")),
                "cerrar", () -> post_(C + "pedidos/" + id + "/cierre", delNorte, Map.of()),
                "anular", () -> post_(C + "pedidos/" + id + "/anulacion", delNorte, Map.of("motivo", "Error"))));
        assertThat(pedido(id)).isEqualTo(antes);
        bien(marcar(l, "estado", "COMPRADO"));
        bien(post_(C + "pedidos/" + id + "/cierre", e.token(), Map.of()));
        prohibidas(Map.of("cerrar uno cerrado", () -> post_(C + "pedidos/" + id + "/cierre", delNorte, Map.of())));

        String propia = bien(post_(C + "listas/" + norte + "/lineas", delNorte, cambio)).path("id").asText();
        String suyo = bien(post_(C + "listas/" + norte + "/envio", delNorte, Map.of())).path("id").asText();
        bien(get_(C + "pedidos/" + suyo + "/mensaje", delNorte));
        bien(get_(C + "pedidos/lineas/" + propia + "/trazabilidad", delNorte));
        bien(post_(C + "pedidos/lineas/" + propia + "/marca", delNorte, Map.of("estado", "COMPRADO")));
        bien(post_(C + "pedidos/" + suyo + "/cierre", delNorte, Map.of()));
    }

    @Test
    void recepcionesDeOtraSede() {
        JsonNode r = recibir(mapa("sedeId", sede, "origen", "ENTREGA_DIRECTA", "lineas",
                List.of(mapa("descripcion", "Polo", "cantidad", 5))));
        String id = r.path("id").asText();
        String linea = r.path("lineas").get(0).path("id").asText();
        String gasto = bien(post_(R + id + "/gastos", e.token(), Map.of("categoria", "ENCOMIENDA", "monto", 10,
                "origen", "EXTERNO", "medio", "Yape"))).path("gastos").get(0).path("id").asText();
        JsonNode antes = recepcion(id, e.token());
        noExisten(Map.of("detalle", () -> get_(R + id, delNorte)));
        Map<String, Object> motivo = Map.of("motivo", "Error");
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("contenido", () -> post_(R + id + "/contenido", delNorte, Map.of("lineas",
                List.of(Map.of("descripcion", "Short", "cantidad", 1)))));
        casos.put("terminal", () -> post_(R + id + "/llegada-terminal", delNorte, Map.of()));
        casos.put("tienda", () -> post_(R + id + "/llegada-tienda", delNorte, Map.of()));
        casos.put("gasto", () -> post_(R + id + "/gastos", delNorte, Map.of("categoria", "ENCOMIENDA", "monto", 5,
                "origen", "EXTERNO", "medio", "Yape")));
        casos.put("anular gasto", () -> post_(R + "gastos/" + gasto + "/anulacion", delNorte, motivo));
        casos.put("conteo", () -> put_(R + id + "/conteo", delNorte, Map.of("lineas",
                List.of(Map.of("lineaId", linea, "partes", "3")))));
        casos.put("fin", () -> post_(R + id + "/conteo/fin", delNorte, Map.of()));
        casos.put("observar", () -> post_(R + id + "/observacion", delNorte, Map.of("nota", "Revisar")));
        casos.put("vincular", () -> post_(R + id + "/vinculos", delNorte, Map.of("vinculos", List.of())));
        casos.put("aprobar", () -> post_(R + id + "/aprobacion", delNorte, Map.of()));
        casos.put("anular", () -> post_(R + id + "/anulacion", delNorte, motivo));
        prohibidas(casos);
        assertThat(recepcion(id, e.token())).isEqualTo(antes);
        // Con mercadería contada: no entra al stock desde otra sede
        String polo = crear("/api/v1/productos", Map.of("codigo", "POLO", "nombre", "Polo", "unidad", "UND", "costo", 8,
                "precio", 20));
        JsonNode llena = recibir(mapa("sedeId", sede, "origen", "ENTREGA_DIRECTA", "lineas",
                List.of(mapa("productoId", polo, "cantidad", 5))));
        String otra = llena.path("id").asText();
        bien(put_(R + otra + "/conteo", e.token(), Map.of("lineas", List.of(Map.of("lineaId",
                llena.path("lineas").get(0).path("id").asText(), "partes", "5")))));
        bien(post_(R + otra + "/conteo/fin", e.token(), Map.of()));
        JsonNode stock = stock(polo);
        prohibidas(Map.of("aprobar con stock", () -> post_(R + otra + "/aprobacion", delNorte, Map.of())));
        assertThat(stock(polo)).isEqualTo(stock);
        bien(post_(R + otra + "/aprobacion", e.token(), Map.of()));
        assertThat(stock(polo)).isNotEqualTo(stock);
        // Contada en cero no entra stock, y aun así no se aprueba desde otra sede
        bien(put_(R + id + "/conteo", e.token(), Map.of("lineas", List.of(Map.of("lineaId", linea, "partes", "0")))));
        bien(post_(R + id + "/conteo/fin", e.token(), Map.of()));
        Map<String, Supplier<Respuesta>> visto = Map.of("aprobar", () -> post_(R + id + "/aprobacion", delNorte, Map.of()));
        prohibidas(visto);
        bien(post_(R + id + "/aprobacion", e.token(), Map.of()));
        prohibidas(visto);
    }

    @Test
    void gastoANombreDeUnEmpleadoDeOtraSede() {
        String puesto = crear("/api/v1/personal/puestos", Map.of("nombre", "Ayudante", "tipoRemuneracion", "SEMANAL",
                "montoBase", 300, "vigenteDesde", "2026-01-01"));
        Map<String, Object> ficha = mapa("tipoDocumento", "DNI", "numeroDocumento", "45000001", "nombres", "Brígida",
                "apellidos", "Prueba", "puestoId", puesto, "fechaIngreso", "2026-01-01", "sedeId", sede);
        String deCentro = crear("/api/v1/personal/empleados", ficha);
        ficha.putAll(Map.of("numeroDocumento", "45000002", "sedeId", norte));
        String deNorte = crear("/api/v1/personal/empleados", ficha);
        String almacen = crear("/api/v1/almacenes", Map.of("codigo", "ALM-N", "nombre", "Norte", "tipo", "SECUNDARIO",
                "sedeId", norte));
        String id = bien(post_(C + "recepciones", delNorte, mapa("sedeId", norte, "almacenId", almacen, "origen",
                "ENTREGA_DIRECTA", "lineas", List.of(mapa("descripcion", "Polo", "cantidad", 5))))).path("id").asText();
        Map<String, Object> gasto = mapa("categoria", "PASAJES_MERCADERIA", "monto", 6, "origen", "EXTERNO", "medio",
                "Yape", "empleadoId", deCentro);
        prohibidas(Map.of("gasto", () -> post_(R + id + "/gastos", delNorte, gasto)));
        assertThat(recepcion(id, delNorte).path("gastos")).isEmpty();
        gasto.put("empleadoId", deNorte);
        bien(post_(R + id + "/gastos", delNorte, gasto));
        bien(post_("/api/v1/personal/empleados/" + deNorte + "/cese", e.token(), Map.of("fecha", "2026-12-01", "motivo",
                "Renuncia")));
        assertThat(post_(R + id + "/gastos", delNorte, gasto).codigo()).isEqualTo("EMPLEADO_CESADO");
    }

    @Test
    void abonosDeudaYCostosDeOtraSede() {
        String polo = crear("/api/v1/productos", Map.of("codigo", "POLO", "nombre", "Polo", "unidad", "UND", "costo", 8,
                "precio", 20));
        String soloCentro = proveedor("Solo Centro");
        comprarOk(aCredito(sede, 50, 8, "productoId", polo));
        comprarOk(mapa("sedeId", sede, "proveedorId", soloCentro, "lineas", List.of(lineaCompra("Short", 1, 70))));
        bien(post_("/api/v1/compras", delNorte, aCredito(norte, 10, 9, "productoId", polo)));
        bien(post_(P + "deudas-iniciales", e.token(), mapa("sedeId", sede, "proveedorId", rosita, "monto", 500,
                "emision", "2026-01-10", "nota", "Cuaderno")));
        String abono = crear(P + "abonos", mapa("sedeId", sede, "proveedorId", rosita, "monto", 100, "origen",
                "EXTERNO", "medio", "Yape"));

        noExisten(Map.of("abono", () -> get_(P + "abonos/" + abono, delNorte)));
        Supplier<Respuesta> anular = () -> post_(P + "abonos/" + abono + "/anulacion", delNorte, Map.of("motivo", "Error"));
        prohibidas(Map.of("anular", anular));

        JsonNode cuenta = bien(get_(P + "proveedores/" + rosita + "/estado-cuenta", delNorte));
        assertThat(cuenta.path("movimientos")).hasSize(1);
        assertThat(d(cuenta.path("deudaInicial"))).isEqualByComparingTo("0");
        assertThat(d(cuenta.path("deudaFinal"))).isEqualByComparingTo("90");
        assertThat(d(cuenta.path("deudaActual"))).isEqualByComparingTo("90");
        assertThat(cuenta.path("pendientes")).hasSize(1);
        assertThat(d(bien(get_("/api/v1/proveedores/" + rosita, delNorte)).path("deuda"))).isEqualByComparingTo("90");
        assertThat(d(bien(get_("/api/v1/proveedores/" + soloCentro, delNorte)).path("deuda"))).isEqualByComparingTo("0");
        assertThat(d(bien(get_("/api/v1/proveedores/" + rosita, e.token())).path("deuda"))).isEqualByComparingTo("890");

        String costos = "/api/v1/proveedores/costos?productoId=" + polo;
        JsonNode suyos = bien(get_(costos, delNorte)).path("historial");
        assertThat(suyos).hasSize(1);
        assertThat(d(suyos.get(0).path("costoUnitario"))).isEqualByComparingTo("9");
        assertThat(bien(get_(costos, e.token())).path("historial")).hasSize(2);

        JsonNode propio = bien(post_(P + "abonos", delNorte, mapa("sedeId", norte, "proveedorId", rosita, "monto", 40,
                "origen", "EXTERNO", "medio", "Yape")));
        assertThat(propio.toString()).doesNotContain("890", "850");
        bien(get_(P + "abonos/" + propio.path("id").asText(), delNorte));
        bien(post_(P + "abonos/" + propio.path("id").asText() + "/anulacion", delNorte, Map.of("motivo", "Error")));
        bien(post_(P + "abonos/" + abono + "/anulacion", e.token(), Map.of("motivo", "Error")));
        prohibidas(Map.of("anular uno anulado", anular));
    }

    @Test
    void pagosDesdeLaCuentaDeOtraSede() {
        String ajena = cuenta("Banco Centro", sede);
        String empresa = cuenta("Banco empresa", null);
        String suya = cuenta("Banco Norte", norte);
        bien(post_("/api/v1/compras", delNorte, aCredito(norte, 10, 30)));
        JsonNode antes = bien(get_("/api/v1/cuentas-dinero", e.token()));
        int compras = bien(get_("/api/v1/compras", e.token())).path("cantidad").asInt();
        prohibidas(Map.of("compra", () -> pagar(ajena), "abono", () -> abonar(ajena)));
        assertThat(bien(get_("/api/v1/cuentas-dinero", e.token()))).isEqualTo(antes);
        assertThat(bien(get_("/api/v1/compras", e.token())).path("cantidad").asInt()).isEqualTo(compras);
        for (String c : List.of(empresa, suya)) {
            bien(pagar(c));
            bien(abonar(c));
        }
    }

    @Test
    void documentosDeOtraSedeEnUnaOperacionPropia() {
        String compra = comprarOk(aCredito(sede, 10, 30)).path("id").asText();
        anotar(e.token(), "descripcion", "Polo", "cantidad", 5);
        String pedido = enviar(e.token()).path("id").asText();
        String documento = bien(get_(P + "documentos?proveedorId=" + rosita, e.token())).get(0).path("id").asText();
        String almC = crear("/api/v1/almacenes", Map.of("codigo", "ALM-C", "nombre", "C", "tipo", "SECUNDARIO",
                "sedeId", sede));
        String almN = crear("/api/v1/almacenes", Map.of("codigo", "ALM-N", "nombre", "N", "tipo", "SECUNDARIO",
                "sedeId", norte));
        bien(patch_("/api/v1/almacenes/" + almC + "/estado", e.token(), Map.of("activo", false)));
        String caja = crear("/api/v1/cajas", Map.of("sedeId", sede, "codigo", "CC", "nombre", "Caja Centro"));
        abrirOk(e.token(), caja, 500);
        bien(post_("/api/v1/compras", delNorte, aCredito(norte, 10, 5)));
        String nadie = java.util.UUID.randomUUID().toString();
        Map<String, java.util.function.Function<String, Respuesta>> casos = new LinkedHashMap<>();
        casos.put(pedido, id -> post_("/api/v1/compras", delNorte, mapa("sedeId", norte, "proveedorId", rosita,
                "pedidoId", id, "lineas", List.of(lineaCompra("Polo", 1, 1)))));
        casos.put(compra, id -> post_(C + "recepciones", delNorte, mapa("sedeId", norte, "almacenId", almN, "origen",
                "ENTREGA_DIRECTA", "compras", List.of(id))));
        casos.put(almC, id -> post_(C + "recepciones", delNorte, mapa("sedeId", norte, "almacenId", id, "origen",
                "ENTREGA_DIRECTA", "lineas", List.of(mapa("descripcion", "Polo", "cantidad", 5)))));
        casos.put(documento, id -> post_(P + "abonos", delNorte, mapa("sedeId", norte, "proveedorId", rosita, "monto",
                10, "origen", "EXTERNO", "medio", "Yape", "documentos", List.of(id))));
        casos.forEach((id, caso) -> {
            Respuesta ajeno = caso.apply(id);
            Respuesta inexistente = caso.apply(nadie);
            assertThat(ajeno.estado()).as(ajeno.cuerpo().toString()).isEqualTo(400);
            // No se distingue de uno que no existe
            assertThat(ajeno.texto("detail").replace(id, "?")).isEqualTo(inexistente.texto("detail").replace(nadie, "?"));
        });
        Respuesta conCaja = post_(P + "abonos", delNorte, mapa("sedeId", norte, "proveedorId", rosita, "monto", 10,
                "origen", "CAJA", "cajaId", caja));
        assertThat(conCaja.estado()).as(conCaja.cuerpo().toString()).isBetween(400, 499);
        assertThat(bien(get_(P + "documentos?proveedorId=" + rosita + "&sedeId=" + norte, delNorte)).get(0)
                .path("saldo").decimalValue()).isEqualByComparingTo("50");
    }

    @Test
    void conDosSedesSeSumanSoloEsasDos() {
        String sur = crear("/api/v1/sedes", Map.of("codigo", "SUR", "nombre", "Sur"));
        comprarOk(aCredito(sede, 1, 1000));
        comprarOk(aCredito(norte, 1, 100));
        comprarOk(aCredito(sur, 1, 10));
        String dos = usuarioDe("dos", norte, sur);
        assertThat(d(bien(get_("/api/v1/proveedores/" + rosita, dos)).path("deuda"))).isEqualByComparingTo("110");
        JsonNode cuenta = bien(get_(P + "proveedores/" + rosita + "/estado-cuenta", dos));
        assertThat(cuenta.path("movimientos")).hasSize(2);
        assertThat(d(cuenta.path("deudaFinal"))).isEqualByComparingTo("110");
    }

    /** Un abono bloquea al proveedor y luego la cuenta; una compra con parte a crédito debe seguir el mismo orden. */
    @Test
    void unaCompraMixtaBloqueaAlProveedorAntesQueLaCuenta() throws Exception {
        String banco = cuenta("Banco Norte", norte);
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            // El mismo bloqueo que toma la aplicación; uno más fuerte ya detendría el alta de la compra
            st.execute("SELECT 1 FROM proveedor WHERE id = '" + rosita + "' FOR NO KEY UPDATE");
            CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(() -> post_("/api/v1/compras", delNorte,
                    mapa("sedeId", norte, "proveedorId", rosita, "lineas", List.of(lineaCompra("Polo", 1, 20)), "pagos",
                            List.of(pagoCompra("CUENTA", 5, "cuentaId", banco)))));
            Thread.sleep(1500);
            assertThat(r.isDone()).isFalse();
            st.execute("SELECT 1 FROM cuenta_dinero WHERE id = '" + banco + "' FOR NO KEY UPDATE NOWAIT");
            otra.commit();
            bien(r.get(30, TimeUnit.SECONDS));
        }
    }

    private Respuesta pagar(String cuenta) {
        return post_("/api/v1/compras", delNorte, mapa("sedeId", norte, "lineas", List.of(lineaCompra("Polo", 1, 20)),
                "pagos", List.of(pagoCompra("CUENTA", 20, "cuentaId", cuenta))));
    }

    private Respuesta abonar(String cuenta) {
        return post_(P + "abonos", delNorte, mapa("sedeId", norte, "proveedorId", rosita, "monto", 10, "origen",
                "CUENTA", "cuentaId", cuenta));
    }
}
