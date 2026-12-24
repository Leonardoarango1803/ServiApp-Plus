package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 6.x: escenarios del spec plataforma/aprovisionamiento-empresas. */
class AprovisionamientoTest extends PruebaIntegracion {

    @Autowired
    JdbcTemplate control;

    @Test
    void registroValidoQuedaPendienteYConsultaDeEstado() {
        String ruc = nuevoRuc();
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(ruc, "FERRETERIA", "a" + ruc + "@empresa.test"));
        assertThat(r.estado()).isEqualTo(202);
        assertThat(r.texto("estado")).isEqualTo("EN_PROCESO");
        assertThat(r.texto("tokenEstado")).isNotBlank();
        UUID id = UUID.fromString(r.texto("empresaId"));
        Respuesta estado = estadoRegistro(id, r.texto("tokenEstado"));
        assertThat(estado.texto("estado")).isEqualTo("EN_PROCESO");
        assertThat(estado.texto("registradoEn")).isNotBlank();
        aprovisionador.procesarPendientes();
        assertThat(estadoRegistro(id, r.texto("tokenEstado")).texto("estado")).isEqualTo("LISTA");
    }

    @Test
    void rucDuplicadoEInvalido() {
        // Solo un RUC verificado reserva el RUC: el de una empresa registrada por un operador lo está.
        String ruc = nuevoRuc();
        assertThat(post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of(
                "empresa", solicitudRegistro(ruc, "GENERAL", "b" + ruc + "@empresa.test"),
                "plan", "PRUEBA", "prioritaria", false)).estado()).isEqualTo(202);
        assertThat(post_("/api/v1/registro", null, solicitudRegistro(ruc, "GENERAL", "c" + ruc + "@empresa.test")).estado())
                .isEqualTo(409);
        for (String malo : new String[] {"2012345678", "15123456789"}) {
            Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(malo, "GENERAL", "d" + ruc + "@empresa.test"));
            assertThat(r.estado()).isEqualTo(400);
            assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).contains("ruc");
        }
        aprovisionador.procesarPendientes();
    }

    @Test
    void aprovisionamientoExitosoConPlanDePruebaYSemillasDelRubro() {
        EmpresaPrueba e = nuevaEmpresa("FERRETERIA");
        Map<String, Object> fila = control.queryForMap(
                "SELECT e.estado, e.vence_en, e.activada_en, p.codigo FROM plataforma.empresa e "
                        + "JOIN plataforma.plan p ON p.id = e.plan_id WHERE e.id = ?", e.id());
        assertThat(fila.get("estado")).isEqualTo("ACTIVA");
        assertThat(fila.get("codigo")).isEqualTo("PRUEBA");
        assertThat(((java.sql.Date) fila.get("vence_en")).toLocalDate()).isEqualTo(LocalDate.now().plusDays(30));

        assertThat(get_("/api/v1/listas/UNIDAD_MEDIDA", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("UND", "MT", "KG", "CAJA");
        assertThat(get_("/api/v1/modulos", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS", "PERSONAL");
        assertThat(get_("/api/v1/roles", e.token()).cuerpo().findValuesAsText("nombre")).contains("Administrador");
        assertThat(get_("/api/v1/sedes", e.token()).cuerpo()).hasSize(1);
    }

    @Test
    void fallaDuranteElAprovisionamientoYReintentoSinDuplicar() {
        String ruc = nuevoRuc();
        String correo = "f" + ruc + "@empresa.test";
        Respuesta registro = post_("/api/v1/registro", null, solicitudRegistro(ruc, "BODEGA", correo));
        UUID id = UUID.fromString(registro.texto("empresaId"));
        String tokenEstado = registro.texto("tokenEstado");
        // Se fuerza la falla: la base ya existe con una tabla que choca con una migración.
        sql("postgres", "CREATE DATABASE " + baseDe(id));
        sql(baseDe(id), "CREATE TABLE categoria (x INT)");
        aprovisionador.procesarPendientes();

        Respuesta estado = estadoRegistro(id, tokenEstado);
        assertThat(estado.texto("estado")).isEqualTo("FALLIDA");
        assertThat(estado.cuerpo().has("error")).isFalse();
        // El operador sí ve el estado real de la empresa y el error interno.
        Respuesta ficha = get_("/api/v1/plataforma/empresas/" + id, tokenOperador());
        assertThat(ficha.texto("estado")).isEqualTo("ERROR_APROVISIONAMIENTO");
        assertThat(ficha.texto("error")).isNotBlank();

        sql(baseDe(id), "DROP TABLE categoria");
        assertThat(post_("/api/v1/plataforma/empresas/" + id + "/reintento-aprovisionamiento", tokenOperador(), null).texto("estado"))
                .isEqualTo("PENDIENTE");
        aprovisionador.procesarPendientes();
        assertThat(estadoRegistro(id, tokenEstado).texto("estado")).isEqualTo("LISTA");
        String token = tokenEmpresa(correo, CLAVE, id);
        assertThat(get_("/api/v1/sedes", token).cuerpo()).hasSize(1);
        assertThat(get_("/api/v1/almacenes", token).cuerpo()).hasSize(1);
    }

    @Test
    void prioridadDelPlanPagado() {
        String rucPrueba = nuevoRuc();
        post_("/api/v1/registro", null, solicitudRegistro(rucPrueba, "GENERAL", "p" + rucPrueba + "@empresa.test"));
        String rucPago = nuevoRuc();
        UUID pagada = post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of(
                "empresa", solicitudRegistro(rucPago, "GENERAL", "q" + rucPago + "@empresa.test"),
                "plan", "PRO", "prioritaria", false)).id();
        Optional<UUID> primera = aprovisionador.procesarSiguiente();
        assertThat(primera).contains(pagada);
        aprovisionador.procesarPendientes();
    }

    @Test
    void vencimientoDePruebaYReactivacion() {
        EmpresaPrueba e = nuevaEmpresa();
        String producto = post_("/api/v1/productos", e.token(), Map.of("codigo", "P-1", "nombre", "Producto",
                "unidad", "UND", "costo", 1, "precio", 2)).texto("id");
        terminarSuscripcion(e.id(), 1);
        assertThat(post_("/api/v1/plataforma/vencimientos/ejecucion", tokenOperador(), null).cuerpo().path("vencidas").asInt())
                .isGreaterThanOrEqualTo(1);

        Respuesta escritura = post_("/api/v1/productos", e.token(), Map.of("codigo", "P-2", "nombre", "Otro",
                "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(escritura.estado()).isEqualTo(403);
        assertThat(escritura.codigo()).isEqualTo("SUSCRIPCION_VENCIDA");
        assertThat(get_("/api/v1/productos/" + producto, e.token()).estado()).isEqualTo(200);

        // Una empresa vencida se reactiva con un pago, no con una asignación de plan.
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .codigo()).isEqualTo("REQUIERE_PAGO");
        Respuesta pago = post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos", tokenOperador(), Map.of(
                "fecha", LocalDate.now().toString(), "monto", 99.90, "medio", "YAPE", "plan", "PRO"));
        assertThat(pago.estado()).isEqualTo(201);
        assertThat(pago.texto("desde")).isEqualTo(LocalDate.now().toString());
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id(), tokenOperador()).texto("estado")).isEqualTo("ACTIVA");
        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(get_("/api/v1/productos/" + producto, token).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/productos", token, Map.of("codigo", "P-2", "nombre", "Otro", "unidad", "UND",
                "costo", 1, "precio", 2)).estado()).isEqualTo(201);
    }

    @Test
    void empresaSuspendidaQuedaEnSoloLectura() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/suspension", tokenOperador(),
                Map.of("motivo", "Prueba de solo lectura")).texto("estado"))
                .isEqualTo("SUSPENDIDA");
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", "X", "nombre", "X"));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("EMPRESA_SUSPENDIDA");
        assertThat(get_("/api/v1/sedes", e.token()).estado()).isEqualTo(200);
    }
}
