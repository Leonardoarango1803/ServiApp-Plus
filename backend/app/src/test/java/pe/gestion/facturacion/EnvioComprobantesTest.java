package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.servicio.EnvioComprobantes;
import pe.gestion.facturacion.servicio.ProcesamientoComprobantes;
import pe.gestion.plataforma.facturacion.CatalogoProveedoresFacturacionServicio;

/**
 * Cambio facturacion-electronica-sunat, tareas 4.4, 5.1 y 5.2: envío al proveedor con estados, historial y archivos,
 * reintentos con espera creciente, envío exclusivo bajo bloqueo, fuera de plazo, reenvío manual, rechazo y nuevo
 * comprobante para la misma venta.
 */
class EnvioComprobantesTest extends PruebaFacturacion {

    @Autowired EnvioComprobantes envio;
    @Autowired ProcesamientoComprobantes procesamiento;
    @Autowired AlmacenArchivos almacen;
    @Autowired CatalogoProveedoresFacturacionServicio catalogo;

    @AfterEach
    void restaurarCatalogo() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET resumen_por_plataforma = TRUE "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
    }

    /** Vende con factura a un cliente con RUC de ese nombre y devuelve la venta. */
    private String ventaConFactura(String cliente, Object precio) {
        String p = producto("P" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(), 1, precio, null, 10);
        return venderOk(clienteRuc(cliente), "FACTURA", p, 1, precio);
    }

    private void procesar(OffsetDateTime ahora) {
        en(() -> procesamiento.procesar(ahora));
    }

    private static OffsetDateTime fecha(Object valor) {
        return valor == null ? null : ((java.sql.Timestamp) valor).toInstant().atOffset(java.time.ZoneOffset.UTC);
    }

    // ---------- Estados ----------

    @Test
    void aceptacionConObservaciones() {
        String venta = ventaConFactura("OBSERVAR SAC", 100);
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("estado")).isEqualTo("ACEPTADO_CON_OBSERVACIONES");
        assertThat(c.get("observaciones").toString()).contains("4287");
        assertThat(c.get("hash")).isNotNull();
        assertThat(c.get("aceptado_en")).isNotNull();
        assertThat(c.get("codigo_respuesta")).isEqualTo("0");
        assertThat(c.get("intentos")).isEqualTo(1);
        assertThat(c.get("proximo_intento")).isNull();
        List<Map<String, Object>> eventos = eventosDe(c.get("id"));
        Map<String, Object> envio = eventos.get(eventos.size() - 1);
        assertThat(envio.get("origen")).isEqualTo("ENVIO");
        assertThat(envio.get("estado")).isEqualTo("ACEPTADO_CON_OBSERVACIONES");
        assertThat(envio.get("anterior")).isEqualTo("PENDIENTE");
        assertThat(envio.get("detalle").toString()).contains("observaciones").contains("4287");
        // XML, constancia y PDF del proveedor en la carpeta privada de la empresa.
        for (String columna : List.of("xml_ruta", "cdr_ruta", "pdf_ruta")) {
            String ruta = (String) c.get(columna);
            assertThat(ruta).as(columna).startsWith(e.id() + "/facturacion/");
            assertThat(almacen.abrir(ruta)).as(columna).isPresent();
        }
        assertThat(new String(almacen.abrir((String) c.get("xml_ruta")).orElseThrow()))
                .contains(c.get("serie") + "-" + c.get("numero"));
        assertThat(almacen.abrir((String) c.get("pdf_ruta")).orElseThrow()).startsWith("%PDF".getBytes());
    }

    @Test
    void proveedorCaido() {
        siguiente("F001", 120);
        OffsetDateTime antes = OffsetDateTime.now();
        String venta = ventaConFactura("SIN RESPUESTA SAC", 100);
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("serie") + "-" + c.get("numero")).isEqualTo("F001-120");
        assertThat(c.get("estado")).isEqualTo("PENDIENTE");
        assertThat(c.get("intentos")).isEqualTo(1);
        assertThat(c.get("ultimo_error").toString()).contains("no respondió");
        OffsetDateTime proximo = fecha(c.get("proximo_intento"));
        assertThat(proximo).isAfter(antes.plusSeconds(50)).isBefore(OffsetDateTime.now().plusSeconds(70));
        List<Map<String, Object>> eventos = eventosDe(c.get("id"));
        assertThat(eventos).extracting(x -> x.get("origen")).containsExactly("EMISION", "ENVIO");
        assertThat(eventos.get(1).get("estado")).isEqualTo("PENDIENTE");
        assertThat(eventos.get(1).get("detalle").toString()).contains("Intento 1");
        // Las credenciales nunca aparecen en el error ni en el historial.
        assertThat(c.get("ultimo_error").toString()).doesNotContain(CLAVE_PSE);

        // Antes de su próximo intento, el ciclo no la vuelve a enviar.
        procesar(OffsetDateTime.now());
        assertThat(comprobante(c.get("id")).get("intentos")).isEqualTo(1);
        // Sigue sin respuesta: segundo intento y espera de 2 minutos.
        OffsetDateTime ahora = OffsetDateTime.now().plusMinutes(2);
        procesar(ahora);
        Map<String, Object> segundo = comprobante(c.get("id"));
        assertThat(segundo.get("estado")).isEqualTo("PENDIENTE");
        assertThat(segundo.get("intentos")).isEqualTo(2);
        // La base guarda microsegundos y redondea los nanosegundos del reloj: se compara con 1 ms de margen.
        assertThat(fecha(segundo.get("proximo_intento"))).isCloseTo(ahora.plusMinutes(2),
                org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));

        // El proveedor vuelve a responder: el siguiente reintento la deja ACEPTADO.
        sql(base(), "UPDATE comprobante SET cliente_nombre = 'Ferretería Sur SAC' WHERE id = '" + c.get("id") + "'");
        procesar(ahora.plusMinutes(3));
        Map<String, Object> aceptada = comprobante(c.get("id"));
        assertThat(aceptada.get("estado")).isEqualTo("ACEPTADO");
        assertThat(aceptada.get("intentos")).isEqualTo(3);
        assertThat(aceptada.get("ultimo_error")).isNull();
        assertThat(aceptada.get("proximo_intento")).isNull();
        assertThat(eventosDe(c.get("id"))).extracting(x -> x.get("estado"))
                .containsExactly("PENDIENTE", "PENDIENTE", "PENDIENTE", "ACEPTADO");
    }

    @Test
    void dosEnviosALaVezNoMandanElMismoComprobante() throws Exception {
        String venta = ventaConFactura("SIN RESPUESTA SAC", 100);
        Object id = comprobanteDeVenta(venta).get("id");
        sql(base(), "UPDATE comprobante SET cliente_nombre = 'Ferretería Sur SAC' WHERE id = '" + id + "'");
        UUID uuid = UUID.fromString(id.toString());

        // Otro proceso tiene la fila bloqueada: este no espera ni lo envía.
        try (Connection otro = DriverManager.getConnection(urlBase(base()), "postgres", "");
             Statement st = otro.createStatement()) {
            otro.setAutoCommit(false);
            st.execute("SELECT id FROM comprobante WHERE id = '" + id + "' FOR UPDATE");
            assertThat(en(() -> envio.enviar(uuid, OffsetDateTime.now(), "ENVIO"))).isEmpty();
            assertThat(comprobante(id).get("intentos")).isEqualTo(1);
            otro.rollback();
        }

        // Dos envíos a la vez: el proveedor recibe uno solo.
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            List<Future<Optional<String>>> r = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Callable<Optional<String>> tarea = () -> {
                    inicio.await();
                    return en(() -> envio.enviar(uuid, OffsetDateTime.now(), "ENVIO"));
                };
                r.add(hilos.submit(tarea));
            }
            inicio.countDown();
            int enviados = 0;
            for (Future<Optional<String>> f : r) {
                if (f.get(60, TimeUnit.SECONDS).isPresent()) enviados++;
            }
            assertThat(enviados).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }
        Map<String, Object> c = comprobante(id);
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
        assertThat(c.get("intentos")).isEqualTo(2);
        assertThat(eventosDe(id).stream().filter(x -> "ACEPTADO".equals(x.get("estado"))).count()).isEqualTo(1);
    }

    @Test
    void boletaConUnProveedorSinResumenDeLaPlataformaSeEnviaSola() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET resumen_por_plataforma = FALSE "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
        String p = producto("GORRA", 5, 25, null, 10);
        Map<String, Object> c = comprobanteDeVenta(venderOk(null, "BOLETA", p, 1, 25));
        assertThat(c.get("tipo")).isEqualTo("BOLETA");
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
    }

    @Test
    void boletaQueEsperaElResumenDiarioNoSeEnviaEnElCiclo() {
        String p = producto("GORRA", 5, 25, null, 10);
        Map<String, Object> c = comprobanteDeVenta(venderOk(null, "BOLETA", p, 1, 25));
        procesar(OffsetDateTime.now().plusMinutes(5));
        Map<String, Object> despues = comprobante(c.get("id"));
        assertThat(despues.get("estado")).isEqualTo("PENDIENTE");
        assertThat(despues.get("intentos")).isEqualTo(0);
    }

    // ---------- Plazo y reenvío ----------

    @Test
    void facturaFueraDePlazo() {
        String venta = ventaConFactura("SIN RESPUESTA SAC", 100);
        Object id = comprobanteDeVenta(venta).get("id");
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(4) + "' WHERE id = '"
                + id + "'");
        // Otra factura de hace 3 días sigue en plazo (vence hoy).
        String otra = ventaConFactura("SIN RESPUESTA SAC", 50);
        Object idOtra = comprobanteDeVenta(otra).get("id");
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(3) + "' WHERE id = '"
                + idOtra + "'");

        procesar(OffsetDateTime.now().plusMinutes(2));
        Map<String, Object> c = comprobante(id);
        assertThat(c.get("fuera_de_plazo")).isEqualTo(true);
        assertThat(c.get("estado")).isEqualTo("PENDIENTE");
        // Se sigue reintentando.
        assertThat(c.get("intentos")).isEqualTo(2);
        assertThat(comprobante(idOtra).get("fuera_de_plazo")).isEqualTo(false);

        // Al responder el proveedor, se acepta aunque esté fuera de plazo, y conserva la marca.
        sql(base(), "UPDATE comprobante SET cliente_nombre = 'Ferretería Sur SAC' WHERE id = '" + id + "'");
        procesar(OffsetDateTime.now().plusMinutes(10));
        assertThat(comprobante(id).get("estado")).isEqualTo("ACEPTADO");
        assertThat(comprobante(id).get("fuera_de_plazo")).isEqualTo(true);
    }

    @Test
    void reenvioManual() {
        String venta = ventaConFactura("SIN RESPUESTA SAC", 100);
        Map<String, Object> c = comprobanteDeVenta(venta);
        Object id = c.get("id");
        // Sigue sin responder: queda PENDIENTE con un intento más.
        JsonNode r = exigir(post_(COMPROBANTES + "/" + id + "/reenvio", e.token(), null), 200);
        assertThat(r.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(r.path("intentos").asInt()).isEqualTo(2);

        sql(base(), "UPDATE comprobante SET cliente_nombre = 'Ferretería Sur SAC' WHERE id = '" + id + "'");
        JsonNode ok = exigir(post_(COMPROBANTES + "/" + id + "/reenvio", e.token(), null), 200);
        assertThat(ok.path("estado").asText()).isEqualTo("ACEPTADO");
        assertThat(ok.path("numeroCompleto").asText()).isEqualTo(c.get("serie") + "-" + c.get("numero"));
        List<Map<String, Object>> eventos = eventosDe(id);
        assertThat(eventos.get(eventos.size() - 1).get("origen")).isEqualTo("REENVIO");
        assertThat(filas(base(), "SELECT recurso_id, sede_id FROM auditoria WHERE accion = "
                + "'FACTURACION.COMPROBANTE_REENVIADO'")).hasSize(2)
                .allSatisfy(f -> assertThat(f.get("recurso_id")).isEqualTo(id.toString()));

        // Solo un PENDIENTE se reenvía; otro comprobante, 404; sin el permiso, 403.
        Respuesta otra = post_(COMPROBANTES + "/" + id + "/reenvio", e.token(), null);
        assertThat(otra.estado()).isEqualTo(409);
        assertThat(otra.codigo()).isEqualTo("COMPROBANTE_NO_PENDIENTE");
        assertThat(post_(COMPROBANTES + "/" + UUID.randomUUID() + "/reenvio", e.token(), null).estado())
                .isEqualTo(404);
        String consulta = usuario("Contador", java.util.Set.of("FACTURACION:CONSULTAR"));
        assertThat(post_(COMPROBANTES + "/" + id + "/reenvio", consulta, null).estado()).isEqualTo(403);
    }

    // ---------- Rechazo y nuevo comprobante ----------

    @Test
    void rechazoYNuevoComprobante() {
        siguiente("F001", 121);
        String p = producto("TALADRO", 100, 500, null, 10);
        String cliente = clienteRuc("RECHAZAR SAC");
        String venta = venderOk(cliente, "FACTURA", p, 1, 500);
        Map<String, Object> rechazada = comprobanteDeVenta(venta);
        assertThat(rechazada.get("serie") + "-" + rechazada.get("numero")).isEqualTo("F001-121");
        assertThat(rechazada.get("estado")).isEqualTo("RECHAZADO");
        assertThat(rechazada.get("codigo_respuesta")).isEqualTo("2800");
        assertThat(rechazada.get("mensaje_respuesta").toString()).contains("rechazado");
        assertThat(rechazada.get("cdr_ruta")).isNotNull();
        Map<String, Object> pe = porEmitir(venta);
        assertThat(pe.get("motivo")).isEqualTo("RECHAZADO");
        assertThat(pe.get("tipo")).isEqualTo("FACTURA");
        assertThat(pe.get("venta_numero")).isNotNull();

        // Se corrige el cliente y se emite para la misma venta un comprobante nuevo con otro correlativo.
        renombrarCliente(cliente, "Ferretería Sur SAC");
        JsonNode nueva = exigir(post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA")),
                201);
        assertThat(nueva.path("numeroCompleto").asText()).isEqualTo("F001-122");
        assertThat(nueva.path("clienteNombre").asText()).isEqualTo("Ferretería Sur SAC");
        assertThat(nueva.path("ventaId").asText()).isEqualTo(venta);
        assertThat(comprobantePorNumero("F001", 122).get("estado")).isEqualTo("ACEPTADO");
        assertThat(comprobantePorNumero("F001", 121).get("estado")).isEqualTo("RECHAZADO");
        assertThat(comprobantesDeVenta(venta)).hasSize(2);
        assertThat(porEmitir(venta)).isNull();
        assertThat(filas(base(), "SELECT id FROM auditoria WHERE accion = 'FACTURACION.COMPROBANTE_EMITIDO'"))
                .hasSize(1);

        // Con un comprobante vigente: 409; una venta que no existe: 404.
        Respuesta vigente = post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA"));
        assertThat(vigente.estado()).isEqualTo(409);
        assertThat(vigente.codigo()).isEqualTo("COMPROBANTE_VIGENTE");
        assertThat(post_(VENTAS + "/" + UUID.randomUUID() + "/comprobante", e.token(), Map.of("tipo", "FACTURA"))
                .estado()).isEqualTo(404);
    }

    @Test
    void ventaDeOtraSedeNoSeEncuentra() {
        String norte = nuevaSede("NORTE", "Norte");
        String p = producto("POLO", 10, 35, null, 50);
        formaDeEmision("A_PEDIDO", null);
        String venta = venderOk(null, null, p, 1, 35);
        String token = usuarioDeSede("Norte", java.util.Set.of("FACTURACION:EMITIR", "VENTAS:VER"), norte);
        assertThat(post_(VENTAS + "/" + venta + "/comprobante", token, Map.of("tipo", "BOLETA")).estado())
                .isEqualTo(404);
    }
}
