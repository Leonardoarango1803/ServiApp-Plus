package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.plataforma.modulos.AccesoModulos;

/** Cambio limitar-espera-entre-operaciones, D3: lo que ya hizo la pasarela se guarda aunque pase el límite. */
@TestPropertySource(properties = "app.bd.espera-bloqueo=2s")
class EsperaPasarelaTest extends PruebaPagos {

    @Autowired
    FuentesDatosEmpresa fuentes;

    @Autowired
    AccesoModulos modulos;

    /** Ejecuta la acción con el cobro ocupado durante más que el límite. */
    private <T> T conCobroOcupado(UUID cobro, Supplier<T> accion) throws Exception {
        try (var c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute("SELECT 1 FROM cobro_en_linea WHERE id = '" + cobro + "' FOR UPDATE");
            CompletableFuture<T> f = CompletableFuture.supplyAsync(accion);
            Thread.sleep(4000);
            assertThat(f.isDone()).as("sigue esperando el cobro").isFalse();
            c.commit();
            return f.get(20, TimeUnit.SECONDS);
        }
    }

    @Test
    void reembolsoConElCobroOcupado() throws Exception {
        cuentaActiva();
        CobrosEnLinea.CobroCreado c = crearCobro("REF-R", "100.00", 30);
        simulada.resolver(idExterno(c), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        int antes = simulada.reembolsosPedidos();
        try (var x = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = x.createStatement()) {
            x.setAutoCommit(false);
            CompletableFuture<Void> ocupado = new CompletableFuture<>();
            // Otra operación ocupa el cobro justo cuando la pasarela devuelve el dinero.
            simulada.alReembolsar(() -> {
                try {
                    st.execute("SELECT 1 FROM cobro_en_linea WHERE id = '" + c.cobroId() + "' FOR UPDATE");
                    ocupado.complete(null);
                } catch (java.sql.SQLException ex) {
                    ocupado.completeExceptionally(ex);
                }
            });
            CompletableFuture<Respuesta> f = CompletableFuture.supplyAsync(() -> post_(COBROS + "/" + c.cobroId()
                    + "/reembolsos", e.token(), Map.of("motivo", "Talla faltante")));
            ocupado.get(20, TimeUnit.SECONDS);
            Thread.sleep(4000);
            assertThat(f.isDone()).as("sigue esperando el cobro").isFalse();
            x.commit();
            exigir(f.get(20, TimeUnit.SECONDS), 201);
        }
        assertThat(simulada.reembolsosPedidos() - antes).isEqualTo(1);
        JsonNode cobro = cobro(c.cobroId());
        assertThat(cobro.path("estado").asText()).isEqualTo("REEMBOLSADO");
        assertThat(cobro.path("reembolsos").size()).isEqualTo(1);
    }

    @Test
    void pagoAprobadoTrasVencerConElCobroOcupado() throws Exception {
        cuentaActiva();
        CobrosEnLinea.CobroCreado c = crearCobro("REF-V", "100.00", 10);
        enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(11)));
        assertThat(estadoCobro(c.cobroId())).isEqualTo("EXPIRADO");
        simulada.resolver(idExterno(c), "APROBADO", true);
        assertThat(conCobroOcupado(c.cobroId(), this::entregarUltima)).isEqualTo(200);
        assertThat(estadoCobro(c.cobroId())).isEqualTo("APROBADO");
    }

    /** Una consulta programada sí se corta: atiende a todas las empresas y se repite cada minuto. */
    @Test
    void consultaProgramadaConElCobroOcupado() throws Exception {
        cuentaActiva();
        CobrosEnLinea.CobroCreado c = crearCobro("REF-P", "100.00", 30);
        simulada.resolver(idExterno(c), "APROBADO", false);
        try (var x = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = x.createStatement()) {
            x.setAutoCommit(false);
            st.execute("SELECT 1 FROM cobro_en_linea WHERE id = '" + c.cobroId() + "' FOR UPDATE");
            CompletableFuture.runAsync(() -> enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(6))))
                    .get(20, TimeUnit.SECONDS);
        }
        assertThat(estadoCobro(c.cobroId())).isEqualTo("CREADO");
        enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(6)));
        assertThat(estadoCobro(c.cobroId())).isEqualTo("APROBADO");
    }

    @Test
    void unPedidoOcupadoNoDetieneLosDemasVencimientos() throws Exception {
        String gaseosa = producto("GASEOSA", 10, 20, null, 20);
        tiendaLista(gaseosa);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(idPedido(registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 2)), delivery(), 48))
                    .path("numero").asText()));
        }
        OffsetDateTime despues = OffsetDateTime.now().plusHours(30);
        try (var x = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = x.createStatement()) {
            x.setAutoCommit(false);
            st.execute("SELECT 1 FROM pedido_web WHERE id = '" + ids.get(0) + "' FOR UPDATE");
            CompletableFuture.runAsync(() -> procesarVencimientos(despues)).get(20, TimeUnit.SECONDS);
        }
        assertThat(ids).extracting(id -> detalle(id).path("estado").asText())
                .containsExactly("PENDIENTE", "VENCIDO", "VENCIDO");
        procesarVencimientos(despues);
        assertThat(detalle(ids.get(0)).path("estado").asText()).isEqualTo("VENCIDO");
    }

    /** Las rutas públicas consultan los módulos en un filtro, fuera del manejador de errores. */
    @Test
    void tiendaPublicaSinConexionesLibres() throws Exception {
        tiendaLista(producto("GASEOSA", 10, 20, null, 20));
        ((Cache<?, ?>) ReflectionTestUtils.getField(modulos, "activos")).invalidateAll();
        HikariDataSource pool = (HikariDataSource) fuentes.de(e.id());
        long antes = pool.getConnectionTimeout();
        List<Connection> tomadas = new ArrayList<>();
        pool.setConnectionTimeout(1000);
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) tomadas.add(pool.getConnection());
            Respuesta r = publico(get(pub("")), ipAzar(), null);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(503);
            assertThat(r.codigo()).isEqualTo("EMPRESA_OCUPADA");
        } finally {
            for (Connection c : tomadas) c.close();
            pool.setConnectionTimeout(antes);
        }
        exigir(publico(get(pub("")), ipAzar(), null), 200);
    }

    /** Un método nuevo que llame a una pasarela o a un proveedor debe quitar el límite antes de guardar. */
    @Test
    void quienLlamaAUnServicioExternoQuitaElLimite() {
        JavaClasses clases = new ClassFileImporter().importPackages("pe.gestion");
        assertThat(clases.stream().filter(c -> !c.getSimpleName().startsWith("Llamadas"))
                .flatMap(c -> c.getCodeUnits().stream())
                .filter(m -> m.getMethodCallsFromSelf().stream()
                        .anyMatch(x -> x.getTarget().getName().equals("ejecutar")
                                && x.getTargetOwner().getSimpleName().startsWith("Llamadas")))
                .filter(m -> !quitaElLimite(m)).map(EsperaPasarelaTest::nombre).distinct())
                .containsExactlyInAnyOrder(
                        // Solo verifican credenciales
                        "CuentasPasarelaServicio.verificarConPasarela", "CuentasPasarelaServicio.verificarGuardando",
                        "CuentasFacturacionServicio.verificarConProveedor",
                        // Un enlace de pago que no llegó a nadie
                        "CobrosServicio.crearCobro",
                        // Consultas que se repiten; el pago aprobado por notificación lo cuida CobrosServicio.transicion
                        // Pregunta por un reembolso ya anotado
                        "ReembolsosServicio.consultar",
                        "CobrosServicio.aplicar", "TicketsComprobantes.consultar", "ResumenDiarioServicio.consultar",
                        "BajasComprobantesServicio.consultar");
        // Los mensajes y correos guardan su resultado en otra transacción
        assertThat(clases.stream().flatMap(c -> c.getCodeUnits().stream()).filter(EsperaPasarelaTest::quitaElLimite)
                .map(EsperaPasarelaTest::nombre)).contains("CobrosServicio.transicion", "ReembolsosServicio.cerrar", "Envios.enviar",
                        "ResumenesServicio.cerrar", "AvisoPedidosListener.avisar");
    }

    private static boolean quitaElLimite(JavaCodeUnit m) {
        return m.getMethodCallsFromSelf().stream().anyMatch(x -> x.getTarget().getName().equals("sinLimite"));
    }

    private static String nombre(JavaCodeUnit m) {
        return m.getOwner().getSimpleName() + "." + m.getName();
    }
}
