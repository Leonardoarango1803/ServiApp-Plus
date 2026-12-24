package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;
import static pe.gestion.facturacion.CuentasFacturacionTest.comprobante;
import static pe.gestion.facturacion.CuentasFacturacionTest.exigir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.facturacion.datos.SerieComprobante;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio facturacion-electronica-sunat, tarea 3.4: series por sede (formato, unicidad, una activa por sede y tipo,
 * correlativo inicial, protección de las usadas), código de establecimiento y numeración bajo bloqueo.
 */
class SeriesFacturacionTest extends PruebaIntegracion {

    private static final String SERIES = "/api/v1/facturacion/series";

    @Autowired SeriesFacturacionServicio servicio;
    @Autowired PlatformTransactionManager transacciones;

    private String sede(EmpresaPrueba e, String codigo, String nombre) {
        return exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", nombre)), 201)
                .path("id").asText();
    }

    private String principal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private static Map<String, Object> serie(String sedeId, String tipo, String serie, Object inicio) {
        Map<String, Object> m = new HashMap<>();
        if (sedeId != null) m.put("sedeId", sedeId);
        m.put("tipo", tipo);
        m.put("serie", serie);
        if (inicio != null) m.put("inicio", inicio);
        return m;
    }

    private String crear(EmpresaPrueba e, String sedeId, String tipo, String codigo, Object inicio) {
        return exigir(post_(SERIES, e.token(), serie(sedeId, tipo, codigo, inicio)), 201).path("id").asText();
    }

    private static void error(Respuesta r, int estado, String codigo) {
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isEqualTo(estado);
        assertThat(r.codigo()).isEqualTo(codigo);
    }

    @Test
    void serieDeOtraSede() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = sede(e, "CENTRO", "Centro");
        String norte = sede(e, "NORTE", "Norte");
        JsonNode b001 = exigir(post_(SERIES, e.token(), serie(centro, "BOLETA", "b001", null)), 201);
        assertThat(b001.path("serie").asText()).isEqualTo("B001");
        assertThat(b001.path("siguiente").asLong()).isEqualTo(1);
        assertThat(b001.path("activa").asBoolean()).isTrue();
        assertThat(b001.path("sedeNombre").asText()).isEqualTo("Centro");

        // B001 ya es de la sede Centro.
        Respuesta duplicada = post_(SERIES, e.token(), serie(norte, "BOLETA", "B001", null));
        error(duplicada, 409, "SERIE_DUPLICADA");

        // Formato y tipo.
        error(post_(SERIES, e.token(), serie(norte, "BOLETA", "X001", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(norte, "BOLETA", "B01", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(norte, "BOLETA", "F002", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(norte, "NOTA_CREDITO_FACTURA", "B002", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(norte, "GUIA", "B002", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(norte, "BOLETA", "B002", 0)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(null, "BOLETA", "B002", null)), 400, "VALIDACION");
        error(post_(SERIES, e.token(), serie(UUID.randomUUID().toString(), "BOLETA", "B002", null)), 400,
                "VALIDACION");

        // Una serie activa por sede y tipo: la segunda responde 409 hasta desactivar la primera.
        error(post_(SERIES, e.token(), serie(centro, "BOLETA", "B002", null)), 409, "SERIE_ACTIVA_EXISTE");
        crear(e, centro, "NOTA_CREDITO_BOLETA", "B002", null);
        crear(e, norte, "BOLETA", "B003", null);
        JsonNode inactiva = exigir(put_(SERIES + "/" + b001.path("id").asText(), e.token(), Map.of("activa", false)),
                200);
        assertThat(inactiva.path("activa").asBoolean()).isFalse();
        String b004 = crear(e, centro, "BOLETA", "B004", null);
        error(put_(SERIES + "/" + b001.path("id").asText(), e.token(), Map.of("activa", true)), 409,
                "SERIE_ACTIVA_EXISTE");
        assertThat(exigir(get_(SERIES + "?sedeId=" + centro, e.token()), 200)).hasSize(3);

        // Un usuario sin acceso a la sede Norte no crea ni ve sus series.
        Respuesta rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Facturación Centro",
                "permisos", Set.of("FACTURACION:CONFIGURAR")));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(201);
        String correo = "centro" + e.ruc() + "@empresa.test";
        String usuario = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Centro",
                "claveTemporal", CLAVE, "roles", Set.of(rol.texto("id")))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(centro),
                "sedePorDefectoId", centro)), 200);
        String token = tokenEmpresa(correo, CLAVE, e.id());
        error(post_(SERIES, token, serie(norte, "FACTURA", "F009", null)), 403, "SEDE_NO_PERMITIDA");
        List<String> vistas = new ArrayList<>();
        exigir(get_(SERIES, token), 200).forEach(s -> vistas.add(s.path("serie").asText()));
        assertThat(vistas).containsExactlyInAnyOrder("B001", "B002", "B004");
        error(put_(SERIES + "/" + b004, token, Map.of("sedeId", norte)), 403, "SEDE_NO_PERMITIDA");

        // Auditoría con la sede.
        List<Map<String, Object>> creadas = filas(baseDe(e.id()), "SELECT sede_id::text AS sede, detalle::text AS d "
                + "FROM auditoria WHERE accion = 'FACTURACION.SERIE_CREADA' ORDER BY fecha");
        assertThat(creadas).hasSize(4);
        assertThat(creadas.get(0).get("sede")).isEqualTo(centro);
        assertThat(creadas.get(0).get("d").toString()).contains("B001");
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE accion = 'FACTURACION.SERIE_DESACTIVADA'"))
                .hasSize(1);
    }

    @Test
    void continuarUnaNumeracion() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = sede(e, "CENTRO", "Centro");
        JsonNode f001 = exigir(post_(SERIES, e.token(), serie(centro, "FACTURA", "F001", 1532)), 201);
        assertThat(f001.path("siguiente").asLong()).isEqualTo(1532);

        TransactionTemplate tx = new TransactionTemplate(transacciones);
        UUID sedeId = UUID.fromString(centro);
        long primera = ContextoEmpresa.ejecutarComo(e.id(), () -> tx.execute(s -> {
            SerieComprobante serie = servicio.serieActivaBloqueada(sedeId, "FACTURA").orElseThrow();
            assertThat(serie.serie).isEqualTo("F001");
            return servicio.tomarNumero(serie);
        }));
        long segunda = ContextoEmpresa.ejecutarComo(e.id(), () -> tx.execute(s ->
                servicio.tomarNumero(servicio.serieActivaBloqueada(sedeId, "FACTURA").orElseThrow())));
        assertThat(primera).isEqualTo(1532);
        assertThat(segunda).isEqualTo(1533);
        assertThat(exigir(get_(SERIES + "?sedeId=" + centro, e.token()), 200).get(0).path("siguiente").asLong())
                .isEqualTo(1534);
        // Si la transacción se revierte, el número no se pierde.
        try {
            ContextoEmpresa.ejecutarComo(e.id(), () -> tx.execute(s -> {
                servicio.tomarNumero(servicio.serieActivaBloqueada(sedeId, "FACTURA").orElseThrow());
                throw new IllegalStateException("venta rechazada");
            }));
        } catch (IllegalStateException esperado) {
            // la venta no se registró
        }
        Long tercera = ContextoEmpresa.ejecutarComo(e.id(), () -> tx.execute(s ->
                servicio.tomarNumero(servicio.serieActivaBloqueada(sedeId, "FACTURA").orElseThrow())));
        assertThat(tercera).isEqualTo(1534L);
        // Sin serie activa para la sede y el tipo.
        java.util.Optional<SerieComprobante> sinSerie = ContextoEmpresa.ejecutarComo(e.id(), () -> tx.execute(s ->
                servicio.serieActivaBloqueada(sedeId, "BOLETA")));
        assertThat(sinSerie).isEmpty();

        // Código de establecimiento: 0000 para la principal sin configurar; otra sede, el suyo.
        String principal = principal(e);
        assertThat(ContextoEmpresa.ejecutarComo(e.id(), () -> servicio.codigoEstablecimiento(UUID.fromString(principal))))
                .contains("0000");
        assertThat(ContextoEmpresa.ejecutarComo(e.id(), () -> servicio.codigoEstablecimiento(sedeId))).isEmpty();
        error(put_("/api/v1/facturacion/sedes/" + centro + "/establecimiento", e.token(),
                Map.of("codigoEstablecimiento", "12")), 400, "VALIDACION");
        JsonNode fijado = exigir(put_("/api/v1/facturacion/sedes/" + centro + "/establecimiento", e.token(),
                Map.of("codigoEstablecimiento", "0002")), 200);
        assertThat(fijado.path("codigoEstablecimiento").asText()).isEqualTo("0002");
        assertThat(ContextoEmpresa.ejecutarComo(e.id(), () -> servicio.codigoEstablecimiento(sedeId))).contains("0002");
        JsonNode sedes = exigir(get_("/api/v1/facturacion/sedes", e.token()), 200);
        Map<String, String> codigos = new HashMap<>();
        sedes.forEach(s -> codigos.put(s.path("sedeId").asText(), s.path("codigoEstablecimiento").asText()));
        assertThat(codigos).containsEntry(principal, "0000").containsEntry(centro, "0002");
    }

    @Test
    void borrarUnaSerieUsada() {
        EmpresaPrueba e = nuevaEmpresa();
        String principal = principal(e);
        String otra = sede(e, "NORTE", "Norte");
        String b001 = crear(e, principal, "BOLETA", "B001", null);
        comprobante(e, "B001", 1, principal, null, "ACEPTADO");

        error(delete_(SERIES + "/" + b001, e.token()), 409, "SERIE_EN_USO");
        error(put_(SERIES + "/" + b001, e.token(), Map.of("tipo", "NOTA_CREDITO_BOLETA")), 409, "SERIE_EN_USO");
        error(put_(SERIES + "/" + b001, e.token(), Map.of("sedeId", otra)), 409, "SERIE_EN_USO");
        JsonNode vista = exigir(get_(SERIES, e.token()), 200).get(0);
        assertThat(vista.path("enUso").asBoolean()).isTrue();
        // Solo puede desactivarse.
        assertThat(exigir(put_(SERIES + "/" + b001, e.token(), Map.of("activa", false)), 200).path("activa")
                .asBoolean()).isFalse();
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM serie_comprobante WHERE serie = 'B001'")).hasSize(1);

        // Una serie sin comprobantes cambia de tipo o de sede y se borra.
        String b002 = crear(e, principal, "BOLETA", "B002", null);
        JsonNode cambiada = exigir(put_(SERIES + "/" + b002, e.token(), Map.of("tipo", "NOTA_CREDITO_BOLETA",
                "sedeId", otra)), 200);
        assertThat(cambiada.path("tipo").asText()).isEqualTo("NOTA_CREDITO_BOLETA");
        assertThat(cambiada.path("sedeId").asText()).isEqualTo(otra);
        error(put_(SERIES + "/" + b002, e.token(), Map.of("tipo", "FACTURA")), 400, "VALIDACION");
        assertThat(delete_(SERIES + "/" + b002, e.token()).estado()).isEqualTo(204);
        assertThat(delete_(SERIES + "/" + b002, e.token()).estado()).isEqualTo(404);
    }

    @Test
    void dosEmisionesALaVezTomanNumerosDistintosYConsecutivos() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        UUID sede = UUID.fromString(principal(e));
        crear(e, sede.toString(), "BOLETA", "B005", 40);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        CountDownLatch salida = new CountDownLatch(1);
        List<Long> numeros = Collections.synchronizedList(new ArrayList<>());
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> tareas = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                tareas.add(hilos.submit(() -> {
                    salida.await();
                    ContextoEmpresa.ejecutarComo(e.id(), () -> tx.executeWithoutResult(s -> {
                        SerieComprobante serie = servicio.serieActivaBloqueada(sede, "BOLETA").orElseThrow();
                        long n = servicio.tomarNumero(serie);
                        try {
                            Thread.sleep(300);
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                        }
                        numeros.add(n);
                    }));
                    return null;
                }));
            }
            salida.countDown();
            for (Future<?> t : tareas) {
                t.get(30, TimeUnit.SECONDS);
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(numeros).containsExactlyInAnyOrder(40L, 41L);
        assertThat(filas(baseDe(e.id()), "SELECT siguiente FROM serie_comprobante WHERE serie = 'B005'").get(0)
                .get("siguiente")).isEqualTo(42L);
    }
}
