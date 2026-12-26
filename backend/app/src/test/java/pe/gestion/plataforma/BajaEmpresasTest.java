package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.plataforma.respaldos.BajasServicio;
import pe.gestion.plataforma.respaldos.RespaldosServicio;

/** Baja de empresas: pedido, plazo de retiro, reversión, baja automática, aviso y eliminación definitiva. */
class BajaEmpresasTest extends PruebaBackoffice {

    private static final LocalDate HOY_LIMA = LocalDate.now(ZoneId.of("America/Lima"));

    @Autowired BajasServicio bajas;
    @Autowired RespaldosServicio respaldos;
    @Autowired AlmacenArchivos archivos;

    private Respuesta pedirBaja(String token, String ruc) {
        return post_("/api/v1/baja", token, Map.of("motivo", "Cierre del negocio", "ruc", ruc));
    }

    private static boolean existeBase(String nombre) {
        return !filas("postgres", "SELECT 1 FROM pg_database WHERE datname = '" + nombre + "'").isEmpty();
    }

    private void vencerPlazo(UUID empresa) {
        sql(CONTROL, "UPDATE plataforma.baja_empresa SET eliminar_desde = current_date - 1 WHERE empresa_id = '"
                + empresa + "' AND estado = 'VIGENTE'");
    }

    @Test
    void laEmpresaPideSuBajaYTienePlazoParaRetirarSusDatos() {
        EmpresaPrueba e = nuevaEmpresa();
        String producto = crearProducto(e.token(), "B1");

        Respuesta mal = pedirBaja(e.token(), "20999999999");
        assertThat(mal.estado()).isEqualTo(400);
        assertThat(mal.codigo()).isEqualTo("CONFIRMACION_INVALIDA");
        assertThat(estado(e.id())).isEqualTo("ACTIVA");

        Respuesta r = pedirBaja(e.token(), e.ruc());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("origen")).isEqualTo("EMPRESA");
        assertThat(r.texto("eliminarDesde")).isEqualTo(LocalDate.now().plusDays(30).toString());
        assertThat(estado(e.id())).isEqualTo("DADA_DE_BAJA");
        String historial = get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=BAJA", tokenOperador())
                .cuerpo().toString();
        assertThat(historial).contains("Cierre del negocio").contains("DADA_DE_BAJA");

        // Plazo de retiro: inicia sesión, consulta y exporta; no escribe, no paga ni cambia de plan.
        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(get_("/api/v1/productos/" + producto, token).estado()).isEqualTo(200);
        Respuesta venta = post_("/api/v1/productos", token, Map.of("codigo", "B2", "nombre", "B2", "unidad", "UND"));
        assertThat(venta.estado()).isEqualTo(403);
        assertThat(venta.codigo()).isEqualTo("EMPRESA_DADA_DE_BAJA");
        assertThat(post_("/api/v1/exportaciones-datos", token, null).estado()).isEqualTo(202);
        assertThat(pedirBaja(token, e.ruc()).estado()).isIn(403, 409);
        Respuesta pago = pagar(e.id(), tokenOperador(), "BASICO", 49.90, null, null);
        assertThat(pago.estado()).isEqualTo(409);
        assertThat(pago.codigo()).isEqualTo("EMPRESA_DADA_DE_BAJA");
        Respuesta plan = post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "BASICO"));
        assertThat(plan.estado()).isEqualTo(409);
        assertThat(plan.codigo()).isEqualTo("EMPRESA_DADA_DE_BAJA");

        // El proceso nocturno ya no la respalda.
        assertThat(respaldos.encolarNocturno(HOY_LIMA, Set.of(e.id()))).isZero();
        Respuesta manual = post_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador(),
                Map.of("motivo", "x"));
        assertThat(manual.estado()).isEqualTo(409);

        // Reversión dentro del plazo: vuelve a ACTIVA con sus datos.
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/baja/reversion", operador("VENTAS").token(),
                Map.of("motivo", "x")).estado()).isEqualTo(403);
        Respuesta revertida = post_("/api/v1/plataforma/empresas/" + e.id() + "/baja/reversion", tokenOperador(),
                Map.of("motivo", "El cliente se arrepintió"));
        assertThat(revertida.estado()).as(revertida.cuerpo().toString()).isEqualTo(200);
        assertThat(revertida.texto("estado")).isEqualTo("REVERTIDA");
        assertThat(estado(e.id())).isEqualTo("ACTIVA");
        assertThat(get_("/api/v1/productos/" + producto, token).estado()).isEqualTo(200);
        crearProducto(token, "B3");
    }

    @Test
    void soporteNoDaDeBajaNiVentasDesdeLaPlataforma() {
        EmpresaPrueba e = nuevaEmpresa();
        OperadorPrueba soporte = operador("SOPORTE");
        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        Respuesta acceso = post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", soporte.token(),
                Map.of("motivo", "Revisar configuración", "minutos", 30, "modo", "COMPLETO"));
        assertThat(acceso.estado()).as(acceso.cuerpo().toString()).isEqualTo(201);
        assertThat(pedirBaja(acceso.texto("token"), e.ruc()).estado()).isEqualTo(403);
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/baja", operador("VENTAS").token(),
                Map.of("motivo", "x")).estado()).isEqualTo(403);
        assertThat(estado(e.id())).isEqualTo("ACTIVA");
    }

    @Test
    void operadorDaDeBajaUnaVencidaYLaReversionLaDejaVencida() {
        EmpresaPrueba e = nuevaEmpresa();
        terminarSuscripcion(e.id(), 30);
        vencimientos();
        assertThat(estado(e.id())).isEqualTo("VENCIDA");
        Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/baja", tokenOperador(),
                Map.of("motivo", "Pidió la baja por correo"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("origen")).isEqualTo("OPERADOR");
        assertThat(estado(e.id())).isEqualTo("DADA_DE_BAJA");
        assertThat(ficha(e.id()).cuerpo().path("baja").path("motivo").asText()).isEqualTo("Pidió la baja por correo");

        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/baja/reversion", tokenOperador(),
                Map.of("motivo", "Error")).estado()).isEqualTo(200);
        assertThat(estado(e.id())).isEqualTo("VENCIDA");

        // Pasado el plazo, la baja ya no se revierte.
        post_("/api/v1/plataforma/empresas/" + e.id() + "/baja", tokenOperador(), Map.of("motivo", "Otra vez"));
        vencerPlazo(e.id());
        Respuesta tarde = post_("/api/v1/plataforma/empresas/" + e.id() + "/baja/reversion", tokenOperador(),
                Map.of("motivo", "Tarde"));
        assertThat(tarde.estado()).isEqualTo(409);
        assertThat(tarde.codigo()).isEqualTo("BAJA_NO_REVERSIBLE");
    }

    @Test
    void bajaAutomaticaYSuAvisoPrevio() {
        EmpresaPrueba proxima = nuevaEmpresa();
        terminarSuscripcion(proxima.id(), 160);
        EmpresaPrueba antigua = nuevaEmpresa();
        terminarSuscripcion(antigua.id(), 181);
        vencimientos();
        assertThat(estado(proxima.id())).isEqualTo("VENCIDA");
        assertThat(estado(antigua.id())).isEqualTo("VENCIDA");

        // Aviso: la baja de la próxima llega en 21 días.
        String token = tokenEmpresa(proxima.adminCorreo(), CLAVE, proxima.id());
        JsonNode avisos = get_("/api/v1/avisos?fuente=BAJA_EMPRESA", token).cuerpo().path("avisos");
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0).toString()).contains("exporte sus datos");

        // Desactivada: nadie se da de baja.
        String valor = filas(CONTROL, "SELECT valor FROM plataforma.parametro_global WHERE codigo = 'DIAS_VENCIDA_PARA_BAJA'")
                .get(0).get("valor").toString();
        sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '0' WHERE codigo = 'DIAS_VENCIDA_PARA_BAJA'");
        try {
            assertThat(bajas.bajasAutomaticas(LocalDate.now())).isZero();
            assertThat(estado(antigua.id())).isEqualTo("VENCIDA");
        } finally {
            sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '" + valor
                    + "' WHERE codigo = 'DIAS_VENCIDA_PARA_BAJA'");
        }

        bajas.bajasAutomaticas(LocalDate.now());
        assertThat(estado(antigua.id())).isEqualTo("DADA_DE_BAJA");
        assertThat(estado(proxima.id())).isEqualTo("VENCIDA");
        assertThat(ficha(antigua.id()).cuerpo().path("baja").path("motivo").asText())
                .isEqualTo("Vencida por más de 180 días");

        // Al renovar, el aviso desaparece.
        pagar(proxima.id(), "BASICO", 49.90);
        assertThat(estado(proxima.id())).isEqualTo("ACTIVA");
        assertThat(get_("/api/v1/avisos?fuente=BAJA_EMPRESA", token).cuerpo().path("avisos")).isEmpty();
    }

    @Test
    void eliminacionDefinitivaConReintentoYRegistroMinimo() {
        EmpresaPrueba e = nuevaEmpresa();
        EmpresaPrueba otra = nuevaEmpresa();
        // El administrador de la empresa también es usuario de otra.
        assertThat(invitarYAceptar(otra.token(), Map.of("correo", e.adminCorreo(), "nombre", "Compartido",
                "claveTemporal", CLAVE, "roles", rolMinimo(otra.token()))).estado()).isIn(200, 201);
        String base = baseDe(e.id());
        String foto = archivos.guardar(e.id(), "productos", "png", new byte[] {1});
        post_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador(), Map.of("motivo", "Antes"));
        respaldos.ejecutarPendientes();
        post_("/api/v1/plataforma/empresas/" + e.id() + "/notas", tokenOperador(), Map.of("texto", "Nota interna"));
        assertThat(pedirBaja(e.token(), e.ruc()).estado()).isEqualTo(200);
        vencerPlazo(e.id());

        // Falla un paso: la empresa sigue DADA_DE_BAJA con el error y el siguiente proceso completa lo que faltó.
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = 'NOMBRE-INVALIDO' WHERE id = '" + e.id() + "'");
        bajas.eliminarVencidas(LocalDate.now());
        assertThat(estado(e.id())).isEqualTo("DADA_DE_BAJA");
        assertThat(ficha(e.id()).cuerpo().path("baja").path("error").asText()).contains("BASE");
        assertThat(archivos.abrir(foto)).isEmpty();
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = '" + base + "' WHERE id = '" + e.id() + "'");
        bajas.eliminarVencidas(LocalDate.now());

        assertThat(estado(e.id())).isEqualTo("ELIMINADA");
        assertThat(existeBase(base)).isFalse();
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador()).cuerpo()
                .findValuesAsText("estado")).allMatch(s -> s.equals("INVALIDO"));
        JsonNode ficha = ficha(e.id()).cuerpo();
        assertThat(ficha.path("ruc").asText()).isEqualTo(e.ruc());
        assertThat(ficha.path("correoContacto").isMissingNode() || ficha.path("correoContacto").isNull()).isTrue();
        assertThat(ficha.path("ultimaNota").isMissingNode() || ficha.path("ultimaNota").isNull()).isTrue();
        assertThat(ficha.path("baja").path("estado").asText()).isEqualTo("ELIMINADA");
        assertThat(filas(CONTROL, "SELECT count(*) AS n FROM auth.membresia WHERE empresa_id = '" + e.id() + "'")
                .get(0).get("n")).isEqualTo(0L);

        // El usuario conserva su cuenta y la otra empresa; la eliminada ya no se selecciona.
        String acceso = login(e.adminCorreo(), CLAVE).texto("tokenAcceso");
        assertThat(put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", otra.id())).estado())
                .isEqualTo(200);
        assertThat(put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", e.id())).estado())
                .isNotEqualTo(200);
        assertThat(get_("/api/v1/productos", e.token()).estado()).isIn(401, 403, 404, 409);

        // El RUC vuelve como empresa nueva, con su propia base vacía.
        Respuesta nueva = post_("/api/v1/registro", null, solicitudRegistro(e.ruc(), "GENERAL",
                "nuevo" + e.ruc() + "@empresa.test"));
        assertThat(nueva.estado()).as(nueva.cuerpo().toString()).isEqualTo(202);
        assertThat(nueva.texto("empresaId")).isNotEqualTo(e.id().toString());
    }

    @Test
    void rucDadoDeBajaNoSeRegistraDeNuevo() {
        EmpresaPrueba e = nuevaEmpresa();
        // Solo un RUC verificado se reserva: el registro público lo deja sin verificar.
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/verificacion-ruc", tokenOperador(), null)
                .estado()).isEqualTo(200);
        assertThat(pedirBaja(e.token(), e.ruc()).estado()).isEqualTo(200);
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(e.ruc(), "GENERAL", "otro" + e.ruc() + "@empresa.test"));
        assertThat(r.estado()).isEqualTo(409);
    }
}
