package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 2.1 a 2.7: escenarios del spec plataforma/suscripciones-cobros. */
class SuscripcionesTest extends PruebaBackoffice {

    private static final LocalDate HOY_F = LocalDate.now();

    @org.springframework.beans.factory.annotation.Autowired
    pe.gestion.plataforma.empresas.CicloVidaEmpresas cicloVida;

    private JsonNode suscripcion(java.util.UUID empresa) {
        return ficha(empresa).cuerpo().path("suscripcion");
    }

    private Respuesta crearUsuario(EmpresaPrueba e, String nombre) {
        return invitarYAceptar(e.token(), Map.of("correo", nombre + e.ruc() + "@empresa.test",
                "nombre", nombre, "claveTemporal", CLAVE, "roles", rolMinimo(e.token())));
    }

    @Test
    void suscripcionInicialDePrueba() {
        EmpresaPrueba e = nuevaEmpresa();
        JsonNode s = suscripcion(e.id());
        assertThat(s.path("plan").asText()).isEqualTo("PRUEBA");
        assertThat(s.path("prueba").asBoolean()).isTrue();
        assertThat(new BigDecimal(s.path("precio").asText())).isEqualByComparingTo("0");
        assertThat(s.path("fin").asText()).isEqualTo(HOY_F.plusDays(30).toString());
        assertThat(s.path("condiciones").path("limites").path("SEDES").asInt()).isEqualTo(3);
        // La empresa ve lo mismo
        JsonNode propia = get_("/api/v1/suscripcion", e.token()).cuerpo();
        assertThat(propia.path("plan").asText()).isEqualTo("PRUEBA");
        assertThat(propia.path("diasRestantes").asLong()).isEqualTo(30);
    }

    @Test
    void renovacionMensualAnualYMontoEsperado() {
        EmpresaPrueba e = nuevaEmpresa();
        // Pago desde la prueba: empieza en la fecha del pago
        Respuesta primero = pagar(e.id(), "BASICO", 49.90);
        assertThat(primero.texto("desde")).isEqualTo(HOY);
        LocalDate fin1 = HOY_F.plusMonths(1).minusDays(1);
        assertThat(primero.texto("hasta")).isEqualTo(fin1.toString());
        assertThat(suscripcion(e.id()).path("plan").asText()).isEqualTo("BASICO");

        // Renovación a tiempo: empieza al día siguiente del fin
        Respuesta renovacion = pagar(e.id(), "BASICO", 49.90);
        assertThat(renovacion.texto("desde")).isEqualTo(fin1.plusDays(1).toString());
        assertThat(renovacion.texto("hasta")).isEqualTo(fin1.plusDays(1).plusMonths(1).minusDays(1).toString());
        assertThat(suscripcion(e.id()).path("fin").asText()).isEqualTo(renovacion.texto("hasta"));

        // Monto distinto
        Respuesta sinObs = pagar(e.id(), tokenOperador(), "BASICO", 40.00, null, null);
        assertThat(sinObs.estado()).isEqualTo(400);
        assertThat(sinObs.cuerpo().path("errores").findValuesAsText("campo")).contains("observacion");
        assertThat(sinObs.cuerpo().toString()).contains("49.90");
        Respuesta conObs = pagar(e.id(), tokenOperador(), "BASICO", 40.00, null, "Descuento de lanzamiento");
        assertThat(conObs.estado()).isEqualTo(201);
        assertThat(conObs.decimal("monto")).isEqualByComparingTo("40.00");
        assertThat(conObs.decimal("esperado")).isEqualByComparingTo("49.90");
        assertThat(conObs.decimal("diferencia")).isEqualByComparingTo("-9.90");
    }

    @Test
    void pagoAnualDesdeLaPruebaYPlanSinPrecioAnual() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta anual = pagar(e.id(), tokenOperador(), "PRO", 999.00, "ANUAL", null);
        assertThat(anual.estado()).as(anual.cuerpo().toString()).isEqualTo(201);
        assertThat(anual.texto("desde")).isEqualTo(HOY);
        assertThat(anual.texto("hasta")).isEqualTo(HOY_F.plusYears(1).minusDays(1).toString());
        JsonNode s = suscripcion(e.id());
        assertThat(s.path("plan").asText()).isEqualTo("PRO");
        assertThat(s.path("ciclo").asText()).isEqualTo("ANUAL");
        assertThat(s.path("condiciones").path("limites").path("USUARIOS").asInt()).isEqualTo(20);

        String sinAnual = planPropio(new BigDecimal("30.00"), null, Map.of());
        Respuesta r = pagar(e.id(), tokenOperador(), sinAnual, 30.00, "ANUAL", null);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).contains("ciclo");
    }

    @Test
    void condicionesCongeladasHastaElSiguientePeriodo() {
        String plan = planPropio(new BigDecimal("20.00"), null, Map.of("USUARIOS", 2));
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), plan, 20.00);
        assertThat(crearUsuario(e, "uno").estado()).isEqualTo(201);
        // Un operador sube el límite del plan a 5
        assertThat(put_("/api/v1/plataforma/planes/" + plan, tokenOperador(), Map.of("nombre", "Plan editado",
                "precio", 25.00, "modulos", Set.of("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS"),
                "limites", Map.of("USUARIOS", 5))).estado()).isEqualTo(200);
        Respuesta tope = crearUsuario(e, "dos");
        assertThat(tope.estado()).isEqualTo(422);
        assertThat(tope.codigo()).isEqualTo("LIMITE_PLAN");
        assertThat(suscripcion(e.id()).path("precio").decimalValue()).isEqualByComparingTo("20.00");

        // La renovación espera el precio nuevo y trae las condiciones nuevas cuando empieza
        Respuesta viejoPrecio = pagar(e.id(), tokenOperador(), plan, 20.00, null, null);
        assertThat(viejoPrecio.estado()).isEqualTo(400);
        pagar(e.id(), plan, 25.00);
        assertThat(crearUsuario(e, "dos").estado()).isEqualTo(422);
        // Llega el siguiente período
        long hastaFin1 = ChronoUnit.DAYS.between(HOY_F, HOY_F.plusMonths(1).minusDays(1)) + 1;
        retrocederSuscripcion(e.id(), hastaFin1);
        vencimientos();
        assertThat(suscripcion(e.id()).path("condiciones").path("limites").path("USUARIOS").asInt()).isEqualTo(5);
        assertThat(crearUsuario(e, "dos").estado()).isEqualTo(201);
    }

    @Test
    void subirDePlanAlRenovarYCambioSinPago() {
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), "BASICO", 49.90);
        LocalDate fin1 = finSuscripcion(e.id());
        Respuesta pro = pagar(e.id(), "PRO", 99.90);
        assertThat(pro.texto("desde")).isEqualTo(fin1.plusDays(1).toString());
        assertThat(suscripcion(e.id()).path("plan").asText()).isEqualTo("BASICO");
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", tokenOperador()).cuerpo()
                .findValuesAsText("modulo")).doesNotContain("ALMACENES");
        // Empieza el período pagado de PRO
        retrocederSuscripcion(e.id(), ChronoUnit.DAYS.between(HOY_F, fin1) + 1);
        vencimientos();
        assertThat(suscripcion(e.id()).path("plan").asText()).isEqualTo("PRO");
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", tokenOperador()).cuerpo()
                .findValuesAsText("modulo")).contains("ALMACENES");

        // Cambio de plan sin pago a mitad de período
        EmpresaPrueba f = nuevaEmpresa();
        pagar(f.id(), "BASICO", 49.90);
        LocalDate finF = finSuscripcion(f.id());
        Respuesta asignado = post_("/api/v1/plataforma/empresas/" + f.id() + "/plan", tokenOperador(),
                Map.of("plan", "PRO"));
        assertThat(asignado.estado()).as(asignado.cuerpo().toString()).isEqualTo(200);
        assertThat(asignado.texto("plan")).isEqualTo("PRO");
        assertThat(finSuscripcion(f.id())).isEqualTo(finF);
        assertThat(suscripcion(f.id()).path("condiciones").path("limites").path("USUARIOS").asInt()).isEqualTo(20);
    }

    @Test
    void anulacionDelUltimoPago() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta p1 = pagar(e.id(), "BASICO", 49.90);
        LocalDate fin1 = finSuscripcion(e.id());
        Respuesta p2 = pagar(e.id(), "BASICO", 49.90);
        assertThat(finSuscripcion(e.id())).isAfter(fin1);

        Respuesta anterior = post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + p1.id() + "/anulacion",
                tokenOperador(), Map.of("motivo", "Error"));
        assertThat(anterior.estado()).isEqualTo(409);
        assertThat(anterior.codigo()).isEqualTo("PAGO_POSTERIOR");

        Respuesta anulado = post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + p2.id() + "/anulacion",
                tokenOperador(), Map.of("motivo", "Pago duplicado"));
        assertThat(anulado.estado()).isEqualTo(200);
        assertThat(anulado.cuerpo().path("anulado").asBoolean()).isTrue();
        assertThat(anulado.texto("motivoAnulacion")).isEqualTo("Pago duplicado");
        assertThat(finSuscripcion(e.id())).isEqualTo(fin1);

        // Historial filtrado por PAGO: los dos pagos y la anulación
        JsonNode h = get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=PAGO", tokenOperador()).cuerpo();
        assertThat(h.path("contenido").findValuesAsText("tipo")).containsExactlyInAnyOrder("PAGO", "PAGO", "PAGO_ANULADO");
    }

    @Test
    void cobradoDelPeriodo() {
        String plan = planPropio(new BigDecimal("49.90"), null, Map.of());
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), plan, 49.90);
        pagar(e.id(), plan, 49.90);
        pagar(e.id(), plan, 49.90);
        Respuesta cuarto = pagar(e.id(), plan, 49.90);
        post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + cuarto.id() + "/anulacion", tokenOperador(),
                Map.of("motivo", "Duplicado"));
        JsonNode c = get_("/api/v1/plataforma/pagos?desde=" + HOY + "&hasta=" + HOY + "&plan=" + plan,
                tokenOperador()).cuerpo();
        assertThat(c.path("pagos")).hasSize(4);
        assertThat(c.path("total").decimalValue()).isEqualByComparingTo("149.70");
    }

    @Test
    void graciaVencimientoYReactivacionPorPago() {
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), "BASICO", 49.90);
        terminarSuscripcion(e.id(), 3);
        vencimientos();
        assertThat(estado(e.id())).isEqualTo("ACTIVA");
        crearProducto(e.token(), "G-1");
        JsonNode propia = get_("/api/v1/suscripcion", e.token()).cuerpo();
        assertThat(propia.path("enGracia").asBoolean()).isTrue();
        assertThat(propia.path("graciaHasta").asText()).isEqualTo(HOY_F.plusDays(4).toString());
        assertThat(propia.path("diasRestantes").asLong()).isEqualTo(4);

        // Fin de la gracia: corre el proceso nocturno, sin operador
        terminarSuscripcion(e.id(), 8);
        assertThat(cicloVida.vencer()).isGreaterThanOrEqualTo(1);
        assertThat(estado(e.id())).isEqualTo("VENCIDA");
        Respuesta escritura = post_("/api/v1/productos", e.token(), Map.of("codigo", "G-2", "nombre", "x",
                "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(escritura.estado()).isEqualTo(403);
        assertThat(escritura.codigo()).isEqualTo("SUSCRIPCION_VENCIDA");
        // La empresa vencida puede consultar su suscripción
        assertThat(get_("/api/v1/suscripcion", e.token()).texto("estado")).isEqualTo("VENCIDA");
        // El historial registra el vencimiento sin operador
        JsonNode h = get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=ESTADO", tokenOperador()).cuerpo();
        JsonNode vencimiento = h.path("contenido").get(0);
        assertThat(vencimiento.path("detalle").path("a").asText()).isEqualTo("VENCIDA");
        assertThat(vencimiento.path("operadorId").isValueNode()).isFalse();
        assertThat(vencimiento.path("detalle").path("graciaHasta").asText()).isEqualTo(HOY_F.minusDays(1).toString());

        // Pago estando vencida: vuelve a ACTIVA con un período desde la fecha del pago
        Respuesta pago = pagar(e.id(), "BASICO", 49.90);
        assertThat(pago.texto("desde")).isEqualTo(HOY);
        assertThat(estado(e.id())).isEqualTo("ACTIVA");
    }

    @Test
    void avisoDeRenovacionEnLaBandeja() {
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), "PRO", 99.90);
        terminarSuscripcion(e.id(), -5);
        vencimientos();
        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        List<JsonNode> avisos = new java.util.ArrayList<>();
        get_("/api/v1/avisos?fuente=SUSCRIPCION", token).cuerpo().path("avisos").forEach(avisos::add);
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0).path("titulo").asText()).isEqualTo("Renovación del plan Profesional");
        assertThat(avisos.get(0).path("monto").decimalValue()).isEqualByComparingTo("99.90");
        assertThat(avisos.get(0).path("vencimiento").asText()).isEqualTo(HOY_F.plusDays(5).toString());

        pagar(e.id(), "PRO", 99.90);
        assertThat(get_("/api/v1/avisos?fuente=SUSCRIPCION", token).cuerpo().path("avisos")).isEmpty();
    }
}
