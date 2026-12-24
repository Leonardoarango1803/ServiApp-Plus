package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 6.1 a 6.3: escenarios del spec plataforma/acceso-soporte. */
class AccesoSoporteTest extends PruebaBackoffice {

    private Respuesta abrir(OperadorPrueba op, EmpresaPrueba e, String modo, int minutos) {
        return post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", op.token(),
                Map.of("motivo", "Revisar kárdex descuadrado", "minutos", minutos, "modo", modo));
    }

    private String almacen(EmpresaPrueba e) {
        return get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
    }

    @Test
    void accesoDeLecturaAuditado() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        String producto = crearProducto(e.token(), "K-1");
        String alm = almacen(e);

        Respuesta a = abrir(op, e, "LECTURA", 30);
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        String token = a.texto("token");
        UUID acceso = UUID.fromString(a.cuerpo().path("acceso").path("id").asText());
        assertThat(a.cuerpo().path("acceso").path("estado").asText()).isEqualTo("ABIERTO");

        // Un segundo acceso a la misma empresa
        Respuesta otro = abrir(op, e, "LECTURA", 30);
        assertThat(otro.estado()).isEqualTo(409);
        assertThat(otro.codigo()).isEqualTo("ACCESO_ABIERTO");

        // Consulta stock y kárdex; la escritura se rechaza
        assertThat(get_("/api/v1/inventario/productos/" + producto + "/stock", token).estado()).isEqualTo(200);
        assertThat(get_("/api/v1/inventario/productos/" + producto + "/kardex?almacenId=" + alm, token).estado()).isEqualTo(200);
        Respuesta ajuste = post_("/api/v1/inventario/ajustes", token, Map.of("almacenId", alm, "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", producto, "cantidadContada", 5))));
        assertThat(ajuste.estado()).isEqualTo(403);
        assertThat(ajuste.codigo()).isEqualTo("ACCESO_SOPORTE_LECTURA");
        // El token de soporte no abre la API de plataforma
        assertThat(get_("/api/v1/plataforma/empresas", token).estado()).isEqualTo(403);

        JsonNode detalle = get_("/api/v1/plataforma/soporte/" + acceso, op.token()).cuerpo();
        List<String> rutas = detalle.path("registro").findValuesAsText("ruta");
        assertThat(rutas).contains("/api/v1/inventario/productos/" + producto + "/stock", "/api/v1/inventario/productos/" + producto + "/kardex",
                "/api/v1/inventario/ajustes");
        assertThat(detalle.path("registro").get(0).path("estadoHttp").asInt()).isEqualTo(200);
        assertThat(detalle.path("registro").get(0).path("fecha").isNull()).isFalse();
        // El historial de la empresa registra la apertura
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=SOPORTE", op.token()).cuerpo()
                .path("contenido")).isNotEmpty();

        // El operador lo cierra y la empresa revisa lo que hizo soporte
        assertThat(post_("/api/v1/plataforma/soporte/" + acceso + "/cierre", op.token(), null).texto("estado"))
                .isEqualTo("CERRADO");
        assertThat(get_("/api/v1/inventario/productos/" + producto + "/stock", token).estado()).isEqualTo(401);
        JsonNode visto = get_("/api/v1/soporte/accesos/" + acceso, e.token()).cuerpo();
        assertThat(visto.path("acceso").path("motivo").asText()).isEqualTo("Revisar kárdex descuadrado");
        assertThat(visto.path("acceso").path("operadorId").asText()).isEqualTo(op.id().toString());
        assertThat(visto.path("acceso").path("modo").asText()).isEqualTo("LECTURA");
        assertThat(visto.path("registro").size()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void modoCompletoSoloConsentido() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta negado = abrir(op, e, "COMPLETO", 30);
        assertThat(negado.estado()).isEqualTo(422);
        assertThat(negado.codigo()).isEqualTo("SOPORTE_ESCRITURA_NO_PERMITIDA");

        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        Respuesta a = abrir(op, e, "COMPLETO", 60);
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        String token = a.texto("token");
        String producto = crearProducto(token, "SOP-1");
        Object autor = filas(baseDe(e.id()), "SELECT creado_por FROM producto WHERE id = '" + producto + "'")
                .get(0).get("creado_por");
        assertThat(autor.toString()).isEqualTo(op.id().toString());
        UUID acceso = UUID.fromString(a.cuerpo().path("acceso").path("id").asText());
        assertThat(get_("/api/v1/soporte/accesos/" + acceso, e.token()).cuerpo().path("registro")
                .findValuesAsText("ruta")).contains("/api/v1/productos");

        // Empresa vencida: el modo completo tampoco escribe
        terminarSuscripcion(e.id(), 1);
        vencimientos();
        Respuesta vencida = post_("/api/v1/productos", token, Map.of("codigo", "SOP-2", "nombre", "x",
                "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(vencida.estado()).isEqualTo(403);
        assertThat(vencida.codigo()).isEqualTo("SUSCRIPCION_VENCIDA");
    }

    @Test
    void accesoVencidoYRevocado() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(abrir(op, e, "LECTURA", 10).estado()).isEqualTo(400);

        // Vencido: el fin ya pasó
        Respuesta a = abrir(op, e, "LECTURA", 30);
        UUID acceso = UUID.fromString(a.cuerpo().path("acceso").path("id").asText());
        sql(CONTROL, "UPDATE plataforma.acceso_soporte SET fin = now() - interval '1 minute' WHERE id = '" + acceso + "'");
        Respuesta r = get_("/api/v1/productos", a.texto("token"));
        assertThat(r.estado()).isEqualTo(401);
        assertThat(r.codigo()).isEqualTo("ACCESO_SOPORTE_TERMINADO");
        assertThat(get_("/api/v1/plataforma/soporte/" + acceso, op.token()).cuerpo().path("acceso").path("estado")
                .asText()).isEqualTo("VENCIDO");

        // Revocado por la empresa
        Respuesta b = abrir(op, e, "LECTURA", 30);
        String token = b.texto("token");
        UUID otro = UUID.fromString(b.cuerpo().path("acceso").path("id").asText());
        assertThat(get_("/api/v1/productos", token).estado()).isEqualTo(200);
        JsonNode lista = get_("/api/v1/soporte/accesos", e.token()).cuerpo();
        assertThat(lista.findValuesAsText("id")).contains(acceso.toString(), otro.toString());
        Respuesta revocado = post_("/api/v1/soporte/accesos/" + otro + "/revocacion", e.token(), null);
        assertThat(revocado.texto("estado")).isEqualTo("REVOCADO");
        assertThat(revocado.texto("revocadoPor")).isNotBlank();
        assertThat(get_("/api/v1/productos", token).estado()).isEqualTo(401);
        // Otra empresa no ve el acceso
        EmpresaPrueba ajena = nuevaEmpresa();
        assertThat(get_("/api/v1/soporte/accesos/" + otro, ajena.token()).estado()).isEqualTo(404);
    }
}
