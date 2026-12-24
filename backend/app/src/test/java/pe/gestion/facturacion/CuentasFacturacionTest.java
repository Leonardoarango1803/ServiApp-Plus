package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.CuentaActiva;
import pe.gestion.plataforma.facturacion.CatalogoProveedoresFacturacionServicio;
import pe.gestion.plataforma.respaldos.ExportacionesServicio;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio facturacion-electronica-sunat, tareas 3.3 y 3.5: conexión, consulta enmascarada, verificación, activación en
 * prueba y en producción, cuenta para emitir, desconexión, auditoría y exportación sin credenciales, y rutas protegidas
 * por el módulo y el permiso.
 */
class CuentasFacturacionTest extends PruebaIntegracion {

    static final String CUENTAS = "/api/v1/facturacion/cuentas";
    static final String CLAVE_PSE = "pse_test_9f8e7d61";
    static final String USUARIO_PSE = "empresa-demo-usuario";
    static final String MALA = "pse_live_zzzz9999";

    @Autowired CuentasFacturacionServicio servicio;
    @Autowired CatalogoProveedoresFacturacionServicio catalogo;
    @Autowired ExportacionesServicio exportaciones;

    @AfterEach
    void restaurarCatalogo() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET modos = '[\"PRUEBA\"]', activo = TRUE "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
    }

    static JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isEqualTo(estado);
        return r.cuerpo();
    }

    static Map<String, Object> conexion(String modo, String clave) {
        return Map.of("proveedor", "SIMULADO", "modo", modo,
                "credenciales", Map.of("usuario", USUARIO_PSE, "clave", clave));
    }

    /** Permite el modo PRODUCCION al proveedor simulado (su fila del catálogo solo admite PRUEBA). */
    void conProduccion() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET modos = '[\"PRUEBA\",\"PRODUCCION\"]' "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
    }

    String conectar(EmpresaPrueba e, String modo, String clave) {
        return exigir(post_(CUENTAS, e.token(), conexion(modo, clave)), 201).path("id").asText();
    }

    JsonNode activar(EmpresaPrueba e, String id) {
        return exigir(put_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", true)), 200);
    }

    String sedePrincipal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    /** Inserta un comprobante en el estado dado (los comprobantes los emite otra parte del módulo). */
    static void comprobante(EmpresaPrueba e, String serie, long numero, String sedeId, String cuentaId, String estado) {
        sql(baseDe(e.id()), "INSERT INTO comprobante (id, tipo, tipo_sunat, serie, numero, sede_id, origen, "
                + "fecha_emision, emitido_en, cliente_tipo_documento, cliente_nombre, tasa_igv, total, estado, cuenta_id, "
                + "creado_en, actualizado_en) VALUES (gen_random_uuid(), '" + (serie.startsWith("F") ? "FACTURA', '01'"
                : "BOLETA', '03'") + ", '" + serie + "', " + numero + ", '" + sedeId + "', 'MANUAL', current_date, now(), "
                + "'0', 'Cliente varios', 0.18, 10, '" + estado + "', " + (cuentaId == null ? "NULL" : "'" + cuentaId + "'")
                + ", now(), now())");
    }

    <T> T en(EmpresaPrueba e, java.util.function.Supplier<T> accion) {
        return ContextoEmpresa.ejecutarComo(e.id(), accion);
    }

    // ---------- Conexión y credenciales protegidas ----------

    @Test
    void conectarUnaCuentaDePruebaYConsultarlaEnmascarada() {
        EmpresaPrueba e = nuevaEmpresa();
        JsonNode proveedores = exigir(get_("/api/v1/facturacion/proveedores", e.token()), 200);
        assertThat(proveedores).hasSize(1);
        assertThat(proveedores.get(0).path("codigo").asText()).isEqualTo("SIMULADO");
        assertThat(proveedores.get(0).path("credenciales").toString()).isEqualTo("[\"usuario\",\"clave\"]");
        assertThat(proveedores.get(0).path("modos").toString()).isEqualTo("[\"PRUEBA\"]");
        assertThat(proveedores.get(0).path("resumenPorPlataforma").asBoolean()).isTrue();

        // Validaciones: credencial incompleta, modo, modo no admitido y proveedor desconocido.
        Respuesta incompleta = post_(CUENTAS, e.token(), Map.of("proveedor", "SIMULADO", "modo", "PRUEBA",
                "credenciales", Map.of("usuario", USUARIO_PSE)));
        assertThat(incompleta.estado()).isEqualTo(400);
        assertThat(post_(CUENTAS, e.token(), conexion("DEMO", CLAVE_PSE)).estado()).isEqualTo(400);
        Respuesta produccion = post_(CUENTAS, e.token(), conexion("PRODUCCION", CLAVE_PSE));
        assertThat(produccion.estado()).isEqualTo(422);
        assertThat(produccion.codigo()).isEqualTo("MODO_NO_DISPONIBLE");
        Respuesta otro = post_(CUENTAS, e.token(), Map.of("proveedor", "OTRO_PSE", "modo", "PRUEBA",
                "credenciales", Map.of("usuario", "u", "clave", "c")));
        assertThat(otro.estado()).isEqualTo(422);
        assertThat(otro.codigo()).isEqualTo("PROVEEDOR_NO_DISPONIBLE");

        // Conectar una cuenta de prueba: conectada e inactiva hasta verificarla.
        Respuesta conectada = post_(CUENTAS, e.token(), conexion("PRUEBA", CLAVE_PSE));
        JsonNode cuenta = exigir(conectada, 201);
        assertThat(cuenta.path("proveedor").asText()).isEqualTo("SIMULADO");
        assertThat(cuenta.path("modo").asText()).isEqualTo("PRUEBA");
        assertThat(cuenta.path("activa").asBoolean()).isFalse();
        assertThat(cuenta.hasNonNull("verificadaEn")).isFalse();
        assertThat(cuenta.path("credenciales").path("clave").asText()).isEqualTo("••••7d61");
        assertThat(cuenta.path("credenciales").path("usuario").asText()).isEqualTo("••••ario");
        assertThat(cuenta.toString()).doesNotContain(CLAVE_PSE).doesNotContain(USUARIO_PSE);
        String id = cuenta.path("id").asText();

        // Consulta de la cuenta: solo "••••7d61".
        JsonNode consulta = exigir(get_(CUENTAS + "/" + id, e.token()), 200);
        assertThat(consulta.path("credenciales").path("clave").asText()).isEqualTo("••••7d61");
        JsonNode lista = exigir(get_(CUENTAS, e.token()), 200);
        assertThat(lista).hasSize(1);
        assertThat(lista.toString()).doesNotContain(CLAVE_PSE).doesNotContain("9f8e").contains("••••7d61");

        // En la base, cifradas.
        Map<String, Object> fila = filas(baseDe(e.id()), "SELECT credenciales, mascara::text AS mascara "
                + "FROM cuenta_facturacion").get(0);
        assertThat(fila.get("credenciales").toString()).doesNotContain(CLAVE_PSE).doesNotContain("9f8e7d61")
                .doesNotContain(USUARIO_PSE);
        assertThat(fila.get("mascara").toString()).doesNotContain(CLAVE_PSE);

        // Reemplazar exige los valores completos y los verifica con el proveedor antes de guardarlos.
        assertThat(put_(CUENTAS + "/" + id + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("clave", "pse_test_nueva1234"))).estado()).isEqualTo(400);
        Respuesta rechazada = put_(CUENTAS + "/" + id + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", MALA)));
        assertThat(rechazada.estado()).isEqualTo(422);
        assertThat(rechazada.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(rechazada.cuerpo().toString()).doesNotContain(MALA);
        assertThat(exigir(get_(CUENTAS + "/" + id, e.token()), 200).path("credenciales").path("clave").asText())
                .isEqualTo("••••7d61");
        JsonNode reemplazada = exigir(put_(CUENTAS + "/" + id + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", "pse_test_nueva1234"))), 200);
        assertThat(reemplazada.path("credenciales").path("clave").asText()).isEqualTo("••••1234");
        assertThat(reemplazada.hasNonNull("pruebaVerificadaEn")).isTrue();
        assertThat(en(e, () -> servicio.cuenta(UUID.fromString(id))).orElseThrow().credenciales())
                .containsEntry("clave", "pse_test_nueva1234");
    }

    // ---------- Verificación y activación ----------

    @Test
    void credencialesRechazadasYUnaCuentaActivaPorModo() {
        EmpresaPrueba e = nuevaEmpresa();
        String mala = conectar(e, "PRUEBA", MALA);

        // Credenciales rechazadas: 422 con el mensaje del proveedor y la cuenta sigue inactiva.
        Respuesta rechazo = put_(CUENTAS + "/" + mala + "/estado", e.token(), Map.of("activa", true));
        assertThat(rechazo.estado()).isEqualTo(422);
        assertThat(rechazo.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(rechazo.cuerpo().path("detail").asText()).isEqualTo("Credenciales inválidas");
        assertThat(rechazo.cuerpo().toString()).doesNotContain(MALA);
        JsonNode vista = exigir(get_(CUENTAS + "/" + mala, e.token()), 200);
        assertThat(vista.path("activa").asBoolean()).isFalse();
        assertThat(vista.path("verificacionError").asText()).isEqualTo("Credenciales inválidas");
        Respuesta verificacion = post_(CUENTAS + "/" + mala + "/verificacion", e.token(), null);
        assertThat(verificacion.estado()).isEqualTo(422);
        assertThat(verificacion.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(put_(CUENTAS + "/" + mala + "/estado", e.token(), Map.of()).estado()).isEqualTo(400);

        // La buena se verifica y se activa.
        String buena = conectar(e, "PRUEBA", CLAVE_PSE);
        JsonNode verificada = exigir(post_(CUENTAS + "/" + buena + "/verificacion", e.token(), null), 200);
        assertThat(verificada.hasNonNull("verificadaEn")).isTrue();
        assertThat(verificada.hasNonNull("pruebaVerificadaEn")).isTrue();
        assertThat(verificada.path("activa").asBoolean()).isFalse();
        assertThat(activar(e, buena).path("activa").asBoolean()).isTrue();

        // Una sola activa por modo: la otra, ya con credenciales buenas, no se activa hasta desactivar la primera.
        exigir(put_(CUENTAS + "/" + mala + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", "pse_test_otra5555"))), 200);
        Respuesta segunda = put_(CUENTAS + "/" + mala + "/estado", e.token(), Map.of("activa", true));
        assertThat(segunda.estado()).isEqualTo(409);
        assertThat(segunda.codigo()).isEqualTo("CUENTA_ACTIVA_EXISTENTE");
        exigir(put_(CUENTAS + "/" + buena + "/estado", e.token(), Map.of("activa", false)), 200);
        assertThat(activar(e, mala).path("activa").asBoolean()).isTrue();
        assertThat(filas(baseDe(e.id()), "SELECT count(*) AS n FROM cuenta_facturacion WHERE activa").get(0).get("n"))
                .isEqualTo(1L);
    }

    @Test
    void activacionEnProduccion() {
        EmpresaPrueba e = nuevaEmpresa();
        conProduccion();
        String produccion = conectar(e, "PRODUCCION", CLAVE_PSE);

        // Sin una verificación exitosa en prueba con el mismo proveedor.
        Respuesta sinPrueba = put_(CUENTAS + "/" + produccion + "/estado", e.token(), Map.of("activa", true));
        assertThat(sinPrueba.estado()).isEqualTo(422);
        assertThat(sinPrueba.codigo()).isEqualTo("PRUEBA_PENDIENTE");
        String prueba = conectar(e, "PRUEBA", MALA);
        assertThat(post_(CUENTAS + "/" + prueba + "/verificacion", e.token(), null).estado()).isEqualTo(422);
        assertThat(put_(CUENTAS + "/" + produccion + "/estado", e.token(), Map.of("activa", true)).codigo())
                .isEqualTo("PRUEBA_PENDIENTE");
        exigir(put_(CUENTAS + "/" + prueba + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", CLAVE_PSE))), 200);

        // Producción con RUC sin verificar: 422 y la cuenta sigue inactiva.
        sql(CONTROL, "UPDATE plataforma.empresa SET ruc_verificado = FALSE WHERE id = '" + e.id() + "'");
        try {
            Respuesta sinRuc = put_(CUENTAS + "/" + produccion + "/estado", e.token(), Map.of("activa", true));
            assertThat(sinRuc.estado()).isEqualTo(422);
            assertThat(sinRuc.codigo()).isEqualTo("RUC_NO_VERIFICADO");
            assertThat(exigir(get_(CUENTAS + "/" + produccion, e.token()), 200).path("activa").asBoolean()).isFalse();
        } finally {
            sql(CONTROL, "UPDATE plataforma.empresa SET ruc_verificado = TRUE WHERE id = '" + e.id() + "'");
        }

        // Con prueba y RUC verificados, activar verifica con el proveedor: el simulado no emite en producción.
        Respuesta simulado = put_(CUENTAS + "/" + produccion + "/estado", e.token(), Map.of("activa", true));
        assertThat(simulado.estado()).isEqualTo(422);
        assertThat(simulado.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(exigir(get_(CUENTAS + "/" + produccion, e.token()), 200).path("activa").asBoolean()).isFalse();
    }

    // ---------- Comprobantes de prueba ----------

    @Test
    void emisionConLaCuentaDeProduccionOSiNoLaDePrueba() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(en(e, servicio::cuentaParaEmitir)).isEmpty();
        String prueba = conectar(e, "PRUEBA", CLAVE_PSE);
        assertThat(en(e, servicio::cuentaParaEmitir)).as("conectada pero inactiva").isEmpty();
        activar(e, prueba);

        // Emisión en modo de prueba: la única activa es de prueba y sus comprobantes salen marcados.
        CuentaActiva activa = en(e, servicio::cuentaParaEmitir).orElseThrow();
        assertThat(activa.id().toString()).isEqualTo(prueba);
        assertThat(activa.prueba()).isTrue();
        assertThat(activa.modo()).isEqualTo("PRUEBA");
        assertThat(activa.proveedor()).isEqualTo("SIMULADO");
        assertThat(activa.credenciales()).containsEntry("clave", CLAVE_PSE).containsEntry("usuario", USUARIO_PSE);
        assertThat(activa.toString()).doesNotContain(CLAVE_PSE);

        // Con una cuenta de producción activa, se emite con ella.
        conProduccion();
        String produccion = conectar(e, "PRODUCCION", "pse_prod_4321abcd");
        sql(baseDe(e.id()), "UPDATE cuenta_facturacion SET activa = TRUE WHERE id = '" + produccion + "'");
        CuentaActiva real = en(e, servicio::cuentaParaEmitir).orElseThrow();
        assertThat(real.id().toString()).isEqualTo(produccion);
        assertThat(real.prueba()).isFalse();

        // Un proveedor desactivado no emite: no hay cuenta para emitir, pero la cuenta sigue legible para consultar.
        catalogo.cambiarEstado("SIMULADO", false);
        assertThat(en(e, servicio::cuentaParaEmitir)).isEmpty();
        assertThat(en(e, () -> servicio.cuenta(UUID.fromString(prueba)))).isPresent();
    }

    // ---------- Desconexión ----------

    @Test
    void desactivarYEliminarLaCuenta() {
        EmpresaPrueba e = nuevaEmpresa();
        String id = conectar(e, "PRUEBA", CLAVE_PSE);
        activar(e, id);
        String sede = sedePrincipal(e);

        // Eliminar con una factura PENDIENTE: 409.
        comprobante(e, "F001", 1, sede, id, "PENDIENTE");
        Respuesta enCurso = delete_(CUENTAS + "/" + id, e.token());
        assertThat(enCurso.estado()).isEqualTo(409);
        assertThat(enCurso.codigo()).isEqualTo("COMPROBANTES_EN_CURSO");

        // Desactivar impide emisiones nuevas y conserva el envío de lo pendiente.
        JsonNode inactiva = exigir(put_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", false)), 200);
        assertThat(inactiva.path("activa").asBoolean()).isFalse();
        assertThat(en(e, servicio::cuentaParaEmitir)).isEmpty();
        Optional<CuentaActiva> paraReintentar = en(e, () -> servicio.cuenta(UUID.fromString(id)));
        assertThat(paraReintentar).isPresent();
        assertThat(paraReintentar.get().credenciales()).containsEntry("clave", CLAVE_PSE);

        // Un resumen o una baja sin estado final también lo impiden.
        String base = baseDe(e.id());
        sql(base, "UPDATE comprobante SET estado = 'ACEPTADO'");
        sql(base, "INSERT INTO resumen_diario (id, fecha_referencia, identificador, estado, cuenta_id, creado_en, "
                + "actualizado_en) VALUES (gen_random_uuid(), current_date, 'RC-20260310-1', 'ENVIADO', '" + id
                + "', now(), now())");
        assertThat(delete_(CUENTAS + "/" + id, e.token()).codigo()).isEqualTo("COMPROBANTES_EN_CURSO");
        sql(base, "UPDATE resumen_diario SET estado = 'ACEPTADO'");
        sql(base, "INSERT INTO comunicacion_baja (id, comprobante_id, motivo, estado, cuenta_id, creado_en, "
                + "actualizado_en) SELECT gen_random_uuid(), id, 'Error', 'PENDIENTE', '" + id + "', now(), now() "
                + "FROM comprobante");
        assertThat(delete_(CUENTAS + "/" + id, e.token()).codigo()).isEqualTo("COMPROBANTES_EN_CURSO");
        sql(base, "UPDATE comunicacion_baja SET estado = 'ACEPTADO'");

        // Con todo en estado final, se elimina y se borran las credenciales.
        assertThat(delete_(CUENTAS + "/" + id, e.token()).estado()).isEqualTo(204);
        Map<String, Object> fila = filas(base, "SELECT credenciales, eliminada, activa, mascara::text AS m "
                + "FROM cuenta_facturacion WHERE id = '" + id + "'").get(0);
        assertThat(fila.get("credenciales")).isNull();
        assertThat(fila.get("eliminada")).isEqualTo(true);
        assertThat(fila.get("m")).isEqualTo("{}");
        assertThat(get_(CUENTAS + "/" + id, e.token()).estado()).isEqualTo(404);
        assertThat(exigir(get_(CUENTAS, e.token()), 200)).isEmpty();
        assertThat(en(e, () -> servicio.cuenta(UUID.fromString(id)))).isEmpty();
    }

    // ---------- Auditoría y exportación sin credenciales ----------

    private List<Map<String, Object>> acciones(EmpresaPrueba e, String codigo) {
        return filas(baseDe(e.id()), "SELECT modulo, recurso_tipo, recurso_id, sede_id, cambios::text AS cambios, "
                + "detalle::text AS detalle FROM auditoria WHERE accion = '" + codigo + "' ORDER BY fecha");
    }

    private static void sinSecretos(Object texto) {
        assertThat(String.valueOf(texto)).doesNotContain(CLAVE_PSE).doesNotContain("9f8e7d61")
                .doesNotContain(USUARIO_PSE).doesNotContain("pse_test_").doesNotContain("pse_live_")
                .doesNotContain("nueva2468").doesNotContain("••••");
    }

    @Test
    void auditoriaYExportacionSinCredenciales() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String id = conectar(e, "PRUEBA", CLAVE_PSE);
        activar(e, id);
        exigir(put_(CUENTAS + "/" + id + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", "pse_test_nueva2468"))), 200);
        exigir(put_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", false)), 200);
        assertThat(put_(CUENTAS + "/" + id + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("usuario", USUARIO_PSE, "clave", MALA))).estado()).isEqualTo(422);

        Map<String, Object> conectada = acciones(e, "FACTURACION.CUENTA_CONECTADA").get(0);
        assertThat(conectada.get("modulo")).isEqualTo("FACTURACION");
        assertThat(conectada.get("recurso_tipo")).isEqualTo("CUENTA_FACTURACION");
        assertThat(conectada.get("recurso_id")).isEqualTo(id);
        assertThat(conectada.get("sede_id")).isNull();
        assertThat(conectada.get("detalle").toString()).contains("SIMULADO").contains("PRUEBA");
        JsonNode cambios = mapper.readTree(conectada.get("cambios").toString());
        assertThat(cambios).hasSize(2);
        for (JsonNode c : cambios) {
            assertThat(c.path("secreto").asBoolean()).isTrue();
            assertThat(c.has("antes")).isFalse();
            assertThat(c.has("despues")).isFalse();
        }
        assertThat(acciones(e, "FACTURACION.CUENTA_ACTIVADA")).hasSize(1);
        assertThat(acciones(e, "FACTURACION.CUENTA_DESACTIVADA")).hasSize(1);
        List<Map<String, Object>> reemplazos = acciones(e, "FACTURACION.CREDENCIALES_REEMPLAZADAS");
        assertThat(reemplazos).hasSize(1);
        JsonNode reemplazo = mapper.readTree(reemplazos.get(0).get("cambios").toString());
        assertThat(reemplazo).hasSize(1);
        assertThat(reemplazo.get(0).path("campo").asText()).isEqualTo("credenciales.clave");
        assertThat(reemplazo.get(0).path("secreto").asBoolean()).isTrue();
        assertThat(delete_(CUENTAS + "/" + id, e.token()).estado()).isEqualTo(204);
        assertThat(acciones(e, "FACTURACION.CUENTA_ELIMINADA").get(0).get("cambios").toString())
                .contains("\"secreto\": true");
        StringBuilder toda = new StringBuilder();
        filas(baseDe(e.id()), "SELECT a::text AS fila FROM auditoria a").forEach(f -> toda.append(f.get("fila")));
        sinSecretos(toda);

        // Otra cuenta con credenciales vigentes, y la exportación de datos no lleva la columna cifrada.
        conectar(e, "PRUEBA", CLAVE_PSE);
        Respuesta pedido = post_("/api/v1/exportaciones-datos", e.token(), null);
        assertThat(pedido.estado()).as(pedido.cuerpo().toString()).isEqualTo(202);
        exportaciones.ejecutarPendientes();
        byte[] zip = mvc.perform(get("/api/v1/exportaciones-datos/" + pedido.texto("id") + "/archivo")
                .header("Authorization", "Bearer " + e.token())).andReturn().getResponse().getContentAsByteArray();
        Map<String, byte[]> entradas = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry x;
            while ((x = in.getNextEntry()) != null) entradas.put(x.getName(), in.readAllBytes());
        }
        String cuentas = new String(entradas.get("cuenta_facturacion.csv"), StandardCharsets.UTF_8);
        assertThat(cuentas.lines().findFirst().orElseThrow()).doesNotContain("credenciales").contains("proveedor");
        assertThat(cuentas).doesNotContain(CLAVE_PSE).doesNotContain(USUARIO_PSE);
        String todo = new String(zip, StandardCharsets.ISO_8859_1);
        assertThat(todo).doesNotContain(CLAVE_PSE).doesNotContain("pse_test_");
        String cifradas = filas(baseDe(e.id()), "SELECT credenciales FROM cuenta_facturacion WHERE NOT eliminada")
                .get(0).get("credenciales").toString();
        for (byte[] contenido : entradas.values()) {
            assertThat(new String(contenido, StandardCharsets.UTF_8)).doesNotContain(cifradas);
        }
        String diccionario = new String(entradas.get("diccionario.csv"), StandardCharsets.UTF_8);
        assertThat(diccionario).contains("cuenta_facturacion.csv,cuenta_facturacion,");
    }

    // ---------- Módulo y permiso ----------

    @Test
    void moduloInactivoYPermisoDeConfiguracion() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(get_(CUENTAS, e.token()).estado()).isEqualTo(200);

        // Sin FACTURACION:CONFIGURAR: 403.
        Respuesta rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Consulta de comprobantes",
                "permisos", Set.of("FACTURACION:CONSULTAR")));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(201);
        String correo = "consulta" + e.ruc() + "@empresa.test";
        assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Consulta", "claveTemporal", CLAVE,
                "roles", Set.of(rol.texto("id")))).estado()).isEqualTo(201);
        String consulta = tokenEmpresa(correo, CLAVE, e.id());
        assertThat(get_(CUENTAS, consulta).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/facturacion/series", consulta).estado()).isEqualTo(403);
        assertThat(post_(CUENTAS, consulta, conexion("PRUEBA", CLAVE_PSE)).estado()).isEqualTo(403);

        // Módulo inactivo: las rutas de facturación responden 403 MODULO_SIN_ACCESO.
        assertThat(patch_("/api/v1/modulos/FACTURACION", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        for (String ruta : List.of(CUENTAS, "/api/v1/facturacion/proveedores", "/api/v1/facturacion/series",
                "/api/v1/facturacion/sedes")) {
            Respuesta r = get_(ruta, e.token());
            assertThat(r.estado()).as(ruta).isEqualTo(403);
            assertThat(r.codigo()).as(ruta).isEqualTo("MODULO_SIN_ACCESO");
            assertThat(r.texto("modulo")).isEqualTo("FACTURACION");
        }
        assertThat(post_(CUENTAS, e.token(), conexion("PRUEBA", CLAVE_PSE)).codigo()).isEqualTo("MODULO_SIN_ACCESO");
    }
}
