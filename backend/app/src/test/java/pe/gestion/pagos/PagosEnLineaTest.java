package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.pagos.pasarelas.PasarelaSimulada;

/** Cuentas de pasarela, catálogo, cobros con la pasarela simulada, reembolsos y conciliación. */
class PagosEnLineaTest extends PruebaPagos {

    @Test
    void cuentasDePasarelaConCredencialesProtegidas() {
        JsonNode pasarelas = exigir(get_("/api/v1/pasarelas-pago", e.token()), 200);
        assertThat(pasarelas.toString()).contains("SIMULADA").contains("claveSecreta");

        // Modelo de plataforma, modo no admitido y credenciales incompletas.
        Map<String, Object> plataforma = new HashMap<>(conexion(CLAVE_SECRETA));
        plataforma.put("modelo", "PLATAFORMA");
        Respuesta r = post_(CUENTAS, e.token(), plataforma);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("MODELO_NO_DISPONIBLE");
        Map<String, Object> produccion = new HashMap<>(conexion(CLAVE_SECRETA));
        produccion.put("modo", "PRODUCCION");
        assertThat(post_(CUENTAS, e.token(), produccion).codigo()).isEqualTo("MODO_NO_DISPONIBLE");
        assertThat(post_(CUENTAS, e.token(), Map.of("pasarela", "SIMULADA", "modo", "PRUEBA",
                "credenciales", Map.of("clavePublica", CLAVE_PUBLICA), "medios", List.of("TARJETA"))).estado())
                .isEqualTo(400);
        assertThat(post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA, "CRIPTO")).estado()).isEqualTo(400);

        // Conectada: inactiva, credenciales enmascaradas y cifradas en la base.
        Respuesta conectada = post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA));
        assertThat(conectada.estado()).isEqualTo(201);
        JsonNode cuenta = conectada.cuerpo();
        assertThat(cuenta.path("activa").asBoolean()).isFalse();
        assertThat(cuenta.path("credenciales").path("claveSecreta").asText()).isEqualTo("••••1234");
        assertThat(cuenta.path("urlNotificacion").asText())
                .startsWith("https://api.plataforma.test/api/v1/publico/pagos/notificaciones/");
        assertThat(cuenta.toString()).doesNotContain(CLAVE_SECRETA).doesNotContain(CLAVE_PUBLICA);
        String guardadas = filas(baseDe(e.id()), "SELECT credenciales FROM cuenta_pasarela").get(0)
                .get("credenciales").toString();
        assertThat(guardadas).doesNotContain(CLAVE_SECRETA).doesNotContain("abcd1234");
        String id = cuenta.path("id").asText();

        // Credenciales rechazadas al activar: 422 y sigue inactiva, con el motivo sin la credencial completa.
        JsonNode mala = exigir(post_(CUENTAS, e.token(), conexion("sk_live_zzzz9999")), 201);
        String idMala = mala.path("id").asText();
        Respuesta rechazo = patch_(CUENTAS + "/" + idMala + "/estado", e.token(), Map.of("activa", true));
        assertThat(rechazo.estado()).isEqualTo(422);
        assertThat(rechazo.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(rechazo.cuerpo().toString()).doesNotContain("sk_live_zzzz9999");
        JsonNode malaVista = exigir(get_(CUENTAS + "/" + idMala, e.token()), 200);
        assertThat(malaVista.path("activa").asBoolean()).isFalse();
        assertThat(malaVista.path("verificacionError").asText()).contains("sk_test_");
        assertThat(post_(CUENTAS + "/" + idMala + "/verificacion", e.token(), null).codigo())
                .isEqualTo("CREDENCIALES_INVALIDAS");

        // Verificar y activar la buena.
        assertThat(exigir(post_(CUENTAS + "/" + id + "/verificacion", e.token(), null), 200)
                .has("pruebaVerificadaEn")).isTrue();
        JsonNode activa = exigir(patch_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", true)), 200);
        assertThat(activa.path("activa").asBoolean()).isTrue();

        // Reemplazar credenciales exige el valor completo y verifica; una sola activa por modo.
        assertThat(put_(CUENTAS + "/" + idMala + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", "••••9999"))).codigo())
                .isEqualTo("CREDENCIALES_INVALIDAS");
        JsonNode corregida = exigir(put_(CUENTAS + "/" + idMala + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", "sk_test_nueva5678"))), 200);
        assertThat(corregida.path("credenciales").path("claveSecreta").asText()).isEqualTo("••••5678");
        Respuesta otra = patch_(CUENTAS + "/" + idMala + "/estado", e.token(), Map.of("activa", true));
        assertThat(otra.estado()).isEqualTo(409);
        assertThat(otra.codigo()).isEqualTo("CUENTA_ACTIVA_EXISTENTE");
        assertThat(patch_(CUENTAS + "/" + idMala + "/ambiente", e.token(), Map.of("modo", "PRODUCCION",
                "credenciales", Map.of("clavePublica", "pk_live_x1234567", "claveSecreta", "sk_live_x1234567")))
                .codigo()).isEqualTo("MODO_NO_DISPONIBLE");

        // Ninguna respuesta trae una credencial completa.
        String listado = exigir(get_(CUENTAS, e.token()), 200).toString();
        assertThat(listado).doesNotContain(CLAVE_SECRETA).doesNotContain("sk_test_nueva5678")
                .doesNotContain(CLAVE_PUBLICA);

        // Eliminar la inactiva borra sus credenciales y su dirección de notificación.
        assertThat(delete_(CUENTAS + "/" + idMala, e.token()).estado()).isEqualTo(204);
        assertThat(filas(baseDe(e.id()), "SELECT credenciales FROM cuenta_pasarela WHERE id = '" + idMala + "'")
                .get(0).get("credenciales")).isNull();
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.cuenta_pasarela_directorio WHERE cuenta_id = '"
                + idMala + "'")).isEmpty();
        assertThat(get_(CUENTAS + "/" + idMala, e.token()).estado()).isEqualTo(404);

        // Sin el módulo: 403.
        exigir(patch_("/api/v1/modulos/PAGOS_EN_LINEA", e.token(), Map.of("activo", false)), 200);
        assertThat(get_(CUENTAS, e.token()).estado()).isEqualTo(403);
        assertThat(get_(COBROS + "/conciliacion?desde=2026-01-01&hasta=2026-01-31", e.token()).estado())
                .isEqualTo(403);
        assertThat(enEmpresa(() -> cobros.disponibilidad()).disponible()).isFalse();
    }

    @Test
    void catalogoDePasarelasDelAdmin() {
        JsonNode cuenta = cuentaActiva();
        CobrosEnLinea.CobroCreado pendiente = crearCobro("REF-CAT", "50.00", 30);
        String operador = tokenOperador();
        JsonNode catalogo = exigir(get_("/api/v1/plataforma/pasarelas", operador), 200);
        assertThat(catalogo.toString()).contains("SIMULADA");
        assertThat(get_("/api/v1/plataforma/pasarelas", e.token()).estado()).isEqualTo(403);

        JsonNode desactivada = exigir(patch_("/api/v1/plataforma/pasarelas/SIMULADA/estado", operador,
                Map.of("activa", false)), 200);
        assertThat(desactivada.path("activa").asBoolean()).isFalse();
        // Sin cobros nuevos ni cuentas nuevas con ella.
        assertThat(exigir(get_("/api/v1/pasarelas-pago", e.token()), 200).toString()).doesNotContain("SIMULADA");
        assertThat(post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA)).codigo()).isEqualTo("PASARELA_NO_DISPONIBLE");
        assertThat(enEmpresa(() -> cobros.disponibilidad()).disponible()).isFalse();
        assertThatThrownBy(() -> crearCobro("REF-CAT-2", "10.00", 30))
                .isInstanceOfSatisfying(ErrorNegocio.class, ex -> assertThat(ex.codigo()).isEqualTo("PASARELA_NO_DISPONIBLE"));
        // El cobro en curso se sigue actualizando.
        simulada.resolver(idExterno(pendiente), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(estadoCobro(pendiente.cobroId())).isEqualTo("APROBADO");

        exigir(patch_("/api/v1/plataforma/pasarelas/SIMULADA/estado", operador, Map.of("activa", true)), 200);
        assertThat(enEmpresa(() -> cobros.disponibilidad()))
                .isEqualTo(new CobrosEnLinea.Disponibilidad(true, true, "SIMULADA"));
        assertThat(cuenta.path("activa").asBoolean()).isTrue();
    }

    @Test
    void cobrosNotificacionesYConsultas() throws Exception {
        assertThat(enEmpresa(() -> cobros.disponibilidad()).disponible()).isFalse();
        assertThatThrownBy(() -> crearCobro("REF-0", "10.00", 30))
                .isInstanceOfSatisfying(ErrorNegocio.class, ex -> assertThat(ex.codigo()).isEqualTo("PASARELA_NO_DISPONIBLE"));
        JsonNode cuenta = cuentaActiva();

        // Pasarela caída: 503 y no se crea el cobro.
        simulada.caida(true);
        assertThatThrownBy(() -> crearCobro("REF-CAIDA", "10.00", 30))
                .isInstanceOfSatisfying(ErrorNegocio.class, ex -> assertThat(ex.codigo()).isEqualTo("PASARELA_NO_DISPONIBLE"));
        simulada.caida(false);
        assertThat(enEmpresa(() -> cobros.cobro("REF-CAIDA"))).isEmpty();

        // A: el cliente abre la página (PENDIENTE), una notificación falsificada no cambia nada y la real se aplica una vez.
        CobrosEnLinea.CobroCreado a = crearCobro("REF-A", "100.00", 30);
        assertThat(estadoCobro(a.cobroId())).isEqualTo("CREADO");
        MvcResult pagina = mvc.perform(get(a.urlPago().replace("https://api.plataforma.test", ""))).andReturn();
        assertThat(pagina.getResponse().getStatus()).isEqualTo(200);
        assertThat(pagina.getResponse().getContentAsString()).contains("100.00").contains("Sin respuesta");
        assertThat(enEmpresa(() -> cobros.actualizar("REF-A")).orElseThrow().estado()).isEqualTo("PENDIENTE");

        String url = cuenta.path("urlNotificacion").asText();
        String cuerpo = "{\"id\":\"" + idExterno(a) + "\",\"tipo\":\"cobro.actualizado\"}";
        assertThat(entregar(url, Map.of(PasarelaSimulada.CABECERA_FIRMA, "00ff00ff"), cuerpo)).isEqualTo(401);
        assertThat(entregar(url, Map.of(), cuerpo)).isEqualTo(401);
        assertThat(entregar(url.replaceAll("[^/]+$", "token-desconocido"), Map.of(), cuerpo)).isEqualTo(404);
        assertThat(estadoCobro(a.cobroId())).isEqualTo("PENDIENTE");

        MvcResult eleccion = mvc.perform(post(a.urlPago().replace("https://api.plataforma.test", "") + "/resultado")
                .param("resultado", "APROBADO")).andReturn();
        assertThat(eleccion.getResponse().getStatus()).isEqualTo(303);
        assertThat(eleccion.getResponse().getHeader("Location")).isEqualTo("https://tienda.test/retorno/REF-A");
        assertThat(notificaciones.enviadas).hasSize(1);
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(entregarUltima()).isEqualTo(200);
        JsonNode aprobado = cobro(a.cobroId());
        assertThat(aprobado.path("estado").asText()).isEqualTo("APROBADO");
        assertThat(dec(aprobado.path("comision").asText())).isEqualByComparingTo("4.00");
        assertThat(aprobado.path("medio").asText()).isEqualTo("TARJETA");
        List<String> aprobaciones = new java.util.ArrayList<>();
        aprobado.path("eventos").forEach(ev -> {
            if ("APROBADO".equals(ev.path("estado").asText())) aprobaciones.add(ev.path("origen").asText());
        });
        assertThat(aprobaciones).containsExactly("NOTIFICACION");

        // B: rechazado, y el cliente puede volver a intentar mientras no venza; aprobado por retorno.
        CobrosEnLinea.CobroCreado b = crearCobro("REF-B", "100.00", 30);
        simulada.elegir(idExterno(b), "RECHAZADO");
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(estadoCobro(b.cobroId())).isEqualTo("RECHAZADO");
        simulada.iniciar(idExterno(b));
        simulada.resolver(idExterno(b), "APROBADO", false);
        assertThat(enEmpresa(() -> cobros.actualizar("REF-B")).orElseThrow().estado()).isEqualTo("APROBADO");

        // C: notificación perdida, la recupera la consulta periódica.
        CobrosEnLinea.CobroCreado c = crearCobro("REF-C", "100.00", 30);
        simulada.resolver(idExterno(c), "APROBADO", false);
        assertThat(enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(1)))).isZero();
        assertThat(estadoCobro(c.cobroId())).isEqualTo("CREADO");
        enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(6)));
        JsonNode recuperado = cobro(c.cobroId());
        assertThat(recuperado.path("estado").asText()).isEqualTo("APROBADO");
        assertThat(recuperado.path("eventos").toString()).contains("PROCESO");

        // D: la pasarela informa otro monto: en revisión y en la bandeja.
        CobrosEnLinea.CobroCreado d = crearCobro("REF-D", "69.20", 30);
        simulada.informarMonto(idExterno(d), new BigDecimal("10.00"));
        simulada.resolver(idExterno(d), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        JsonNode revision = cobro(d.cobroId());
        assertThat(revision.path("estado").asText()).isEqualTo("EN_REVISION");
        assertThat(dec(revision.path("montoInformado").asText())).isEqualByComparingTo("10.00");
        assertThat(exigir(get_("/api/v1/avisos?fuente=COBRO_EN_LINEA", e.token()), 200).path("avisos").toString())
                .contains("Cobro en línea en revisión");

        // E: vence sin pago.
        CobrosEnLinea.CobroCreado vence = crearCobro("REF-E", "100.00", 10);
        enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(11)));
        assertThat(estadoCobro(vence.cobroId())).isEqualTo("EXPIRADO");

        // F: en curso impide eliminar la cuenta.
        crearCobro("REF-F", "15.00", 30);
        Respuesta eliminar = delete_(CUENTAS + "/" + cuenta.path("id").asText(), e.token());
        assertThat(eliminar.estado()).isEqualTo(409);
        assertThat(eliminar.codigo()).isEqualTo("COBROS_EN_CURSO");

        // Reembolsos: excedido, parcial, rechazado por la pasarela y total.
        Respuesta excedido = post_(COBROS + "/" + a.cobroId() + "/reembolsos", e.token(),
                Map.of("monto", 120, "motivo", "Error"));
        assertThat(excedido.estado()).isEqualTo(422);
        assertThat(excedido.codigo()).isEqualTo("REEMBOLSO_EXCEDIDO");
        assertThat(post_(COBROS + "/" + a.cobroId() + "/reembolsos", e.token(), Map.of("monto", 20)).estado())
                .isEqualTo(400);
        JsonNode parcial = exigir(post_(COBROS + "/" + a.cobroId() + "/reembolsos", e.token(),
                Map.of("monto", 20, "motivo", "Talla faltante")), 201);
        assertThat(parcial.path("estadoCobro").asText()).isEqualTo("REEMBOLSADO_PARCIAL");
        assertThat(parcial.path("tipo").asText()).isEqualTo("PASARELA");
        assertThat(dec(cobro(a.cobroId()).path("neto").asText())).isEqualByComparingTo("80.00");
        simulada.rechazarReembolsos(true);
        Respuesta rechazado = post_(COBROS + "/" + b.cobroId() + "/reembolsos", e.token(),
                Map.of("motivo", "Cliente desistió"));
        assertThat(rechazado.estado()).isEqualTo(502);
        assertThat(rechazado.codigo()).isEqualTo("REEMBOLSO_RECHAZADO");
        JsonNode bRechazo = cobro(b.cobroId());
        assertThat(bRechazo.path("estado").asText()).isEqualTo("APROBADO");
        assertThat(bRechazo.path("reembolsos").get(0).path("resultado").asText()).isEqualTo("RECHAZADO");
        simulada.rechazarReembolsos(false);
        assertThat(post_(COBROS + "/" + d.cobroId() + "/reembolsos", e.token(), Map.of("motivo", "x")).codigo())
                .isEqualTo("COBRO_NO_REEMBOLSABLE");

        // Conciliación del día: A, B y C aprobados por 300.00, 12.00 de comisión y 20.00 reembolsados.
        String hoy = Fechas.hoy().toString();
        JsonNode conciliacion = exigir(get_(COBROS + "/conciliacion?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        JsonNode totales = conciliacion.path("totales");
        assertThat(dec(totales.path("cobrado").asText())).isEqualByComparingTo("300.00");
        assertThat(dec(totales.path("reembolsado").asText())).isEqualByComparingTo("20.00");
        assertThat(dec(totales.path("comision").asText())).isEqualByComparingTo("12.00");
        assertThat(dec(totales.path("neto").asText())).isEqualByComparingTo("268.00");
        assertThat(conciliacion.path("cobros").size()).isEqualTo(6);
        JsonNode soloAprobados = exigir(get_(COBROS + "/conciliacion?desde=" + hoy + "&hasta=" + hoy
                + "&estado=EXPIRADO", e.token()), 200);
        assertThat(soloAprobados.path("cobros").size()).isEqualTo(1);
        assertThat(dec(soloAprobados.path("totales").path("cobrado").asText())).isEqualByComparingTo("0");

        // Un usuario sin REEMBOLSAR no reembolsa.
        String lector = usuario("Lectorpagos", java.util.Set.of("PAGOS_EN_LINEA:VER"));
        assertThat(get_(COBROS + "/" + a.cobroId(), lector).estado()).isEqualTo(200);
        assertThat(post_(COBROS + "/" + a.cobroId() + "/reembolsos", lector, Map.of("motivo", "x")).estado())
                .isEqualTo(403);
    }
}
