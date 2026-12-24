package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.AlmacenRespaldos;
import pe.gestion.plataforma.respaldos.RespaldosServicio;

/** Respaldos de empresas: manual, nocturno, contenido, fallos, retención, eliminación y consulta. */
class RespaldosTest extends PruebaBackoffice {

    @Autowired RespaldosServicio respaldos;
    @Autowired AlmacenRespaldos almacen;
    @Autowired AlmacenArchivos archivos;

    private static final LocalDate HOY_LIMA = LocalDate.now(java.time.ZoneId.of("America/Lima"));

    private Respuesta pedir(UUID empresa, String token, String motivo) {
        return post_("/api/v1/plataforma/empresas/" + empresa + "/respaldos", token,
                motivo == null ? Map.of() : Map.of("motivo", motivo));
    }

    private List<JsonNode> listar(UUID empresa) {
        Respuesta r = get_("/api/v1/plataforma/empresas/" + empresa + "/respaldos", tokenOperador());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        List<JsonNode> lista = new java.util.ArrayList<>();
        r.cuerpo().forEach(lista::add);
        return lista;
    }

    private JsonNode respaldo(UUID empresa, String id) {
        return listar(empresa).stream().filter(n -> n.path("id").asText().equals(id)).findFirst().orElseThrow();
    }

    private String archivo(UUID empresa, String respaldoId) {
        return empresa + "/" + respaldoId + ".resp";
    }

    @Test
    void respaldoManualDeSoporteConSuContenido() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        for (int i = 0; i < 3; i++) crearProducto(e.token(), "R" + i);
        archivos.guardar(e.id(), "productos", "png", new byte[] {1, 2, 3});
        archivos.guardar(e.id(), "productos", "jpg", new byte[] {4, 5});
        OperadorPrueba soporte = operador("SOPORTE");

        Respuesta r = pedir(e.id(), soporte.token(), "Antes de corregir stock");
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(r.texto("estado")).isEqualTo("EN_CURSO");
        assertThat(r.texto("tipo")).isEqualTo("MANUAL");
        Respuesta otro = pedir(e.id(), soporte.token(), "Otro");
        assertThat(otro.estado()).isEqualTo(409);
        assertThat(otro.codigo()).isEqualTo("RESPALDO_EN_CURSO");

        respaldos.ejecutarPendientes();
        JsonNode hecho = respaldo(e.id(), r.texto("id"));
        assertThat(hecho.path("estado").asText()).as(hecho.toString()).isEqualTo("COMPLETADO");
        assertThat(hecho.path("motivo").asText()).isEqualTo("Antes de corregir stock");
        assertThat(hecho.path("operadorId").asText()).isEqualTo(soporte.id().toString());
        assertThat(hecho.path("versionEsquema").asText()).isNotBlank();
        assertThat(hecho.path("filas").path("producto").asLong()).isEqualTo(3);
        assertThat(hecho.path("archivos").asInt()).isEqualTo(2);
        assertThat(hecho.path("tamanoArchivos").asLong()).isEqualTo(5);
        assertThat(hecho.path("tamano").asLong()).isPositive();

        // El archivo guardado no deja ver nada en claro.
        byte[] crudo;
        try (InputStream in = almacen.leer(archivo(e.id(), r.texto("id")))) {
            crudo = in.readAllBytes();
        }
        String texto = new String(crudo, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertThat(texto).doesNotContain("Producto R0").doesNotContain("manifiesto").doesNotContain("producto");

        // La ficha muestra el último respaldo completado.
        assertThat(ficha(e.id()).cuerpo().path("ultimoRespaldo").path("id").asText()).isEqualTo(r.texto("id"));
    }

    @Test
    void sinMotivoYPermisosPorRol() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(pedir(e.id(), tokenOperador(), null).estado()).isEqualTo(400);
        assertThat(pedir(e.id(), tokenOperador(), " ").estado()).isEqualTo(400);
        OperadorPrueba ventas = operador("VENTAS");
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", ventas.token()).estado()).isEqualTo(403);
        assertThat(pedir(e.id(), ventas.token(), "x").estado()).isEqualTo(403);
        assertThat(get_("/api/v1/plataforma/respaldos-fallidos", ventas.token()).estado()).isEqualTo(403);
    }

    @Test
    void nocturnoUnaVezPorDiaYUnFalloNoDetieneALasDemas() {
        EmpresaPrueba sana = nuevaEmpresa();
        EmpresaPrueba rota = nuevaEmpresa();
        String base = baseDe(rota.id());
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = 'emp_no_existe_" + rota.id().toString().substring(0, 8)
                + "' WHERE id = '" + rota.id() + "'");
        try {
            Set<UUID> estas = Set.of(sana.id(), rota.id());
            assertThat(respaldos.encolarNocturno(HOY_LIMA, estas)).isEqualTo(2);
            assertThat(respaldos.encolarNocturno(HOY_LIMA, estas)).isZero();
            respaldos.ejecutarPendientes();
            assertThat(respaldos.encolarNocturno(HOY_LIMA, estas)).as("la sana ya tiene su respaldo del día").isEqualTo(1);
            respaldos.ejecutarPendientes();

            List<JsonNode> deSana = listar(sana.id());
            assertThat(deSana).hasSize(1);
            assertThat(deSana.get(0).path("tipo").asText()).isEqualTo("AUTOMATICO");
            assertThat(deSana.get(0).path("estado").asText()).isEqualTo("COMPLETADO");
            List<JsonNode> deRota = listar(rota.id());
            assertThat(deRota).hasSize(2).allSatisfy(n -> {
                assertThat(n.path("estado").asText()).isEqualTo("FALLIDO");
                assertThat(n.path("error").asText()).isNotBlank();
            });

            JsonNode fallidos = get_("/api/v1/plataforma/respaldos-fallidos", tokenOperador()).cuerpo();
            List<String> empresas = new java.util.ArrayList<>();
            fallidos.forEach(f -> empresas.add(f.path("empresaId").asText()));
            assertThat(empresas).contains(rota.id().toString()).doesNotContain(sana.id().toString());
        } finally {
            sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = '" + base + "' WHERE id = '" + rota.id() + "'");
        }
    }

    @Test
    void empresaSinRespaldoRecienteApareceConLaFechaDelUltimoCorrecto() {
        EmpresaPrueba e = nuevaEmpresa();
        String id = pedir(e.id(), tokenOperador(), "Base").texto("id");
        respaldos.ejecutarPendientes();
        sql(CONTROL, "UPDATE plataforma.respaldo SET creado_en = now() - interval '3 days' WHERE id = '" + id + "'");
        JsonNode fila = null;
        for (JsonNode f : get_("/api/v1/plataforma/respaldos-fallidos", tokenOperador()).cuerpo()) {
            if (f.path("empresaId").asText().equals(e.id().toString())) fila = f;
        }
        assertThat(fila).isNotNull();
        assertThat(fila.path("ultimoCorrecto").asText()).isNotBlank();
    }

    @Test
    void retencionConservaElUltimoYLosManuales() {
        EmpresaPrueba e = nuevaEmpresa();
        Set<UUID> esta = Set.of(e.id());
        respaldos.encolarNocturno(HOY_LIMA.minusDays(20), esta);
        respaldos.ejecutarPendientes();
        respaldos.encolarNocturno(HOY_LIMA.minusDays(19), esta);
        respaldos.ejecutarPendientes();
        String manual = pedir(e.id(), tokenOperador(), "Manual viejo").texto("id");
        respaldos.ejecutarPendientes();
        String fallido = pedir(e.id(), tokenOperador(), "Fallará").texto("id");
        respaldos.ejecutarPendientes();
        respaldos.encolarNocturno(HOY_LIMA, esta);
        respaldos.ejecutarPendientes();
        String control = "'" + e.id() + "'";
        sql(CONTROL, "UPDATE plataforma.respaldo SET creado_en = now() - ((current_date - dia) || ' days')::interval "
                + "WHERE empresa_id = " + control + " AND tipo = 'AUTOMATICO' AND dia < current_date - 1");
        sql(CONTROL, "UPDATE plataforma.respaldo SET creado_en = now() - interval '60 days' WHERE id = '" + manual + "'");
        sql(CONTROL, "UPDATE plataforma.respaldo SET estado = 'FALLIDO', error = 'x', creado_en = now() - interval '8 days' "
                + "WHERE id = '" + fallido + "'");
        assertThat(listar(e.id())).hasSize(5);

        respaldos.retener(HOY_LIMA);

        List<JsonNode> quedan = listar(e.id());
        assertThat(quedan).extracting(n -> n.path("tipo").asText() + ":" + n.path("estado").asText())
                .containsExactly("AUTOMATICO:COMPLETADO", "MANUAL:COMPLETADO");
        assertThat(quedan.get(1).path("id").asText()).isEqualTo(manual);
        assertThat(almacen.existe(archivo(e.id(), fallido))).isFalse();

        // El único respaldo completado de una empresa se conserva aunque sea antiguo.
        EmpresaPrueba vieja = nuevaEmpresa();
        respaldos.encolarNocturno(HOY_LIMA.minusDays(30), Set.of(vieja.id()));
        respaldos.ejecutarPendientes();
        sql(CONTROL, "UPDATE plataforma.respaldo SET creado_en = now() - interval '30 days' WHERE empresa_id = '"
                + vieja.id() + "'");
        respaldos.retener(HOY_LIMA);
        assertThat(listar(vieja.id())).hasSize(1);
    }

    @Test
    void eliminarUnRespaldoQueNoEsElUltimo() {
        EmpresaPrueba e = nuevaEmpresa();
        String primero = pedir(e.id(), tokenOperador(), "Primero").texto("id");
        respaldos.ejecutarPendientes();
        String segundo = pedir(e.id(), tokenOperador(), "Segundo").texto("id");
        respaldos.ejecutarPendientes();
        String url = "/api/v1/plataforma/empresas/" + e.id() + "/respaldos/";

        assertThat(delete_(url + primero, operador("SOPORTE").token()).estado()).isEqualTo(403);
        Respuesta ultimo = delete_(url + segundo, tokenOperador());
        assertThat(ultimo.estado()).isEqualTo(409);
        assertThat(ultimo.codigo()).isEqualTo("RESPALDO_EN_USO");

        assertThat(delete_(url + primero, tokenOperador()).estado()).isEqualTo(204);
        assertThat(listar(e.id())).extracting(n -> n.path("id").asText()).containsExactly(segundo);
        assertThat(almacen.existe(archivo(e.id(), primero))).isFalse();
        JsonNode historial = get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=RESPALDO",
                tokenOperador()).cuerpo().path("contenido");
        assertThat(historial.toString()).contains("ELIMINADO").contains(primero);
        assertThat(delete_(url + UUID.randomUUID(), tokenOperador()).estado()).isEqualTo(404);
    }

    @Test
    void respaldoInterrumpidoVuelveALaCola() {
        EmpresaPrueba e = nuevaEmpresa();
        String id = pedir(e.id(), tokenOperador(), "Interrumpido").texto("id");
        sql(CONTROL, "UPDATE plataforma.respaldo SET iniciado_en = now(), intentos = 1 WHERE id = '" + id + "'");
        respaldos.reanudar();
        respaldos.ejecutarPendientes();
        assertThat(respaldo(e.id(), id).path("estado").asText()).isEqualTo("COMPLETADO");
    }
}
