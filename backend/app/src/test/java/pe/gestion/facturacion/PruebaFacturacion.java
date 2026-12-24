package pe.gestion.facturacion;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.precios.PruebaPrecios;

/**
 * Base de las pruebas de comprobantes electrónicos: una empresa de ropa con el módulo FACTURACION (viene en su plan),
 * una cuenta del proveedor SIMULADO en modo PRUEBA conectada, verificada y activa (usuario {@code demo}, clave
 * {@link #CLAVE_PSE}), y las series B001, F001, BC01 y FC01 de la sede principal, todas desde el número 1.
 * <p>
 * El primer envío de un comprobante corre en el mismo hilo tras el commit ({@code app.facturacion
 * .procesamiento-sincrono=true}): una factura sale aceptada (o rechazada) en cuanto responde la venta, y una boleta
 * queda PENDIENTE porque el simulado espera el resumen diario. El simulado decide por el nombre del cliente:
 * "RECHAZAR…", "OBSERVAR…", "SIN RESPUESTA…".
 */
public abstract class PruebaFacturacion extends PruebaPrecios {

    protected static final String COMPROBANTES = "/api/v1/comprobantes";
    protected static final String CUENTAS = "/api/v1/facturacion/cuentas";
    protected static final String SERIES = "/api/v1/facturacion/series";
    protected static final String CLAVE_PSE = "pse_test_demo4821";
    protected static final String RUC_CLIENTE = "20512345678";

    /** Sede principal de la empresa (la de {@code sede}). */
    protected String principal;
    /** Cuenta SIMULADO de prueba activa. */
    protected String cuentaId;
    /** Id de cada serie creada, por su código (B001, F001, BC01, FC01). */
    protected final Map<String, String> series = new HashMap<>();

    @BeforeEach
    protected void prepararFacturacion() {
        principal = sedePrincipal();
        cuentaId = exigir(post_(CUENTAS, e.token(), Map.of("proveedor", "SIMULADO", "modo", "PRUEBA",
                "credenciales", Map.of("usuario", "demo", "clave", CLAVE_PSE))), 201).path("id").asText();
        exigir(put_(CUENTAS + "/" + cuentaId + "/estado", e.token(), Map.of("activa", true)), 200);
        series.clear();
        crearSerie(principal, "BOLETA", "B001");
        crearSerie(principal, "FACTURA", "F001");
        crearSerie(principal, "NOTA_CREDITO_BOLETA", "BC01");
        crearSerie(principal, "NOTA_CREDITO_FACTURA", "FC01");
    }

    // ---------- Configuración ----------

    protected String sedePrincipal() {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    /** Crea una sede (sin serie ni código de establecimiento) y devuelve su id. */
    protected String nuevaSede(String codigo, String nombre) {
        return exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", nombre)), 201)
                .path("id").asText();
    }

    /** Almacén tienda de una sede, con el stock indicado del producto; devuelve su id. */
    protected String tiendaDeSede(String sedeId, String codigo, String producto, Object cantidad) {
        String almacen = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", codigo,
                "nombre", "Tienda " + codigo, "tipo", "TIENDA", "sedeId", sedeId)), 201).path("id").asText();
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", almacen,
                "motivo", "INVENTARIO_INICIAL", "lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad,
                        "costoUnitario", 1)))), 201);
        return almacen;
    }

    protected String crearSerie(String sedeId, String tipo, String serie) {
        String id = exigir(post_(SERIES, e.token(), Map.of("sedeId", sedeId, "tipo", tipo, "serie", serie)), 201)
                .path("id").asText();
        series.put(serie, id);
        return id;
    }

    /** Deja la serie con {@code siguiente} como próximo número. */
    protected void siguiente(String serie, long siguiente) {
        sql(base(), "UPDATE serie_comprobante SET siguiente = " + siguiente + " WHERE serie = '" + serie + "'");
    }

    /** Forma de emisión (CADA_VENTA o A_PEDIDO) de la empresa (sede nula) o de una sede. */
    protected void formaDeEmision(String forma, String sedeId) {
        Map<String, Object> s = new HashMap<>(Map.of("valor", forma));
        if (sedeId != null) s.put("sedeId", sedeId);
        exigir(put_("/api/v1/parametros/EMISION_COMPROBANTES", e.token(), s), 200);
    }

    protected void desactivarCuenta() {
        exigir(put_(CUENTAS + "/" + cuentaId + "/estado", e.token(), Map.of("activa", false)), 200);
    }

    protected void desactivarFacturacion() {
        exigir(patch_("/api/v1/modulos/FACTURACION", e.token(), Map.of("activo", false)), 200);
    }

    /** Régimen tributario vigente desde la fecha (por ejemplo NRUS). */
    protected void regimen(String regimen, LocalDate desde) {
        sql(base(), "INSERT INTO regimen_tributario (id, desde, regimen) VALUES (gen_random_uuid(), DATE '" + desde
                + "', '" + regimen + "')");
    }

    /** Unidad de medida propia de la empresa con su código SUNAT (por ejemplo KG con KGM). */
    protected void unidad(String codigo, String nombre, String codigoSunat) {
        exigir(post_("/api/v1/listas/UNIDAD_MEDIDA", e.token(), Map.of("codigo", codigo, "nombre", nombre,
                "atributos", Map.of("codigoSunat", codigoSunat))), 201);
    }

    /** Usuario con los permisos indicados y acceso solo a la sede indicada; devuelve su token. */
    protected String usuarioDeSede(String nombre, Set<String> permisos, String sedeId) {
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", permisos)),
                201).path("id").asText();
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedeId),
                "sedePorDefectoId", sedeId)), 200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    // ---------- Clientes y ventas ----------

    protected String cliente(String tipoDocumento, String numero, String nombre) {
        return exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", tipoDocumento,
                "numeroDocumento", numero, "nombre", nombre)), 201).path("id").asText();
    }

    /** Cliente con el RUC de prueba; si ya existe, el mismo cliente con ese nombre. */
    protected String clienteRuc(String nombre) {
        Respuesta r = post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "RUC",
                "numeroDocumento", RUC_CLIENTE, "nombre", nombre));
        if (r.estado() == 409) {
            String id = r.cuerpo().path("clienteId").asText();
            renombrarCliente(id, nombre);
            return id;
        }
        return exigir(r, 201).path("id").asText();
    }

    protected void renombrarCliente(String clienteId, String nombre) {
        exigir(put_("/api/v1/clientes/" + clienteId, e.token(), Map.of("nombre", nombre, "activo", true)), 200);
    }

    /** Solicitud de venta: líneas, pagos, cliente (puede ser nulo) y comprobante pedido (nulo: el de la forma). */
    protected Map<String, Object> solicitudVenta(String clienteId, String comprobante, List<Map<String, Object>> lineas,
                                                 List<Map<String, Object>> pagos) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", lineas, "pagos", pagos));
        if (clienteId != null) v.put("clienteId", clienteId);
        if (comprobante != null) v.put("comprobante", comprobante);
        return v;
    }

    protected Respuesta vender(String clienteId, String comprobante, List<Map<String, Object>> lineas,
                               List<Map<String, Object>> pagos) {
        return post_(VENTAS, e.token(), solicitudVenta(clienteId, comprobante, lineas, pagos));
    }

    /** Vende en efectivo y devuelve el id de la venta. */
    protected String venderOk(String clienteId, String comprobante, String producto, Object cantidad, Object total) {
        return exigir(vender(clienteId, comprobante, List.of(linea(producto, cantidad)),
                List.of(pago("EFECTIVO", total))), 201).path("id").asText();
    }

    // ---------- Lectura de comprobantes (SQL) ----------

    protected String base() {
        return baseDe(e.id());
    }

    /** El comprobante más reciente de la venta, o nulo. */
    protected Map<String, Object> comprobanteDeVenta(String ventaId) {
        List<Map<String, Object>> f = filas(base(), "SELECT * FROM comprobante WHERE venta_id = '" + ventaId
                + "' ORDER BY creado_en DESC, numero DESC");
        return f.isEmpty() ? null : f.get(0);
    }

    protected List<Map<String, Object>> comprobantesDeVenta(String ventaId) {
        return filas(base(), "SELECT * FROM comprobante WHERE venta_id = '" + ventaId + "' ORDER BY creado_en, numero");
    }

    protected Map<String, Object> comprobante(Object id) {
        List<Map<String, Object>> f = filas(base(), "SELECT * FROM comprobante WHERE id = '" + id + "'");
        return f.isEmpty() ? null : f.get(0);
    }

    protected Map<String, Object> comprobantePorNumero(String serie, long numero) {
        List<Map<String, Object>> f = filas(base(), "SELECT * FROM comprobante WHERE serie = '" + serie
                + "' AND numero = " + numero);
        return f.isEmpty() ? null : f.get(0);
    }

    protected List<Map<String, Object>> lineasDe(Object comprobanteId) {
        return filas(base(), "SELECT * FROM comprobante_linea WHERE comprobante_id = '" + comprobanteId
                + "' ORDER BY orden");
    }

    protected List<Map<String, Object>> cuotasDe(Object comprobanteId) {
        return filas(base(), "SELECT * FROM comprobante_cuota WHERE comprobante_id = '" + comprobanteId
                + "' ORDER BY numero");
    }

    protected List<Map<String, Object>> eventosDe(Object comprobanteId) {
        return filas(base(), "SELECT * FROM comprobante_evento WHERE comprobante_id = '" + comprobanteId
                + "' ORDER BY registrado_en, origen");
    }

    /** La fila de la venta en las ventas por emitir, o nula. */
    protected Map<String, Object> porEmitir(String ventaId) {
        List<Map<String, Object>> f = filas(base(), "SELECT * FROM venta_por_emitir WHERE venta_id = '" + ventaId
                + "'");
        return f.isEmpty() ? null : f.get(0);
    }

    protected <T> T en(Supplier<T> accion) {
        return ContextoEmpresa.ejecutarComo(e.id(), accion);
    }

    protected void en(Runnable accion) {
        ContextoEmpresa.ejecutarComo(e.id(), accion);
    }
}
