package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.notificaciones.envios.ResumenesServicio;

/** Cambio limitar-espera-entre-operaciones (issue #54), con un límite de 2 segundos. */
@TestPropertySource(properties = "app.bd.espera-bloqueo=2s")
class EsperaEntreOperacionesTest extends PruebaGastosAlquileres {

    private static final String CONTADOR = "/api/v1/avisos/cantidad-no-leidos";

    @Autowired
    FuentesDatosEmpresa fuentes;

    @Autowired
    ResumenesServicio resumenes;

    /** Un hilo por operación: el grupo común de Java tiene menos hilos que conexiones la empresa. */
    private final ExecutorService hilos = Executors.newCachedThreadPool();

    @AfterEach
    void cerrarHilos() {
        hilos.shutdown();
    }

    private CompletableFuture<Respuesta> enParalelo(Supplier<Respuesta> operacion) {
        return CompletableFuture.supplyAsync(operacion, hilos);
    }

    private Connection conexion() throws Exception {
        Connection c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
        c.setAutoCommit(false);
        return c;
    }

    private static void ejecutarEn(Connection c, String sql) throws Exception {
        try (var st = c.createStatement()) {
            st.execute(sql);
        }
    }

    private int esperando() {
        return filas(baseDe(e.id()), "SELECT pid FROM pg_stat_activity WHERE datname = current_database() "
                + "AND wait_event_type = 'Lock'").size();
    }

    private void hastaQueEsperen(int n) throws Exception {
        for (int i = 0; i < 100 && esperando() < n; i++) Thread.sleep(20);
        assertThat(esperando()).isGreaterThanOrEqualTo(n);
    }

    private static Respuesta de(CompletableFuture<Respuesta> f) throws Exception {
        return f.get(20, TimeUnit.SECONDS);
    }

    private String nuevoContrato(String espacio) {
        return contratoOk("direccion", "COBRADO", "contraparte", "Rosa Huamán", "espacio", espacio, "inicio",
                mes(-1) + "-01", "diaPago", 1, "renta", 300).path("id").asText();
    }

    private void ocupada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("OPERACION_OCUPADA");
        assertThat(r.cuerpo().path("detail").asText()).contains("Vuelva a intentarlo");
        assertThat(r.cuerpo().toString()).doesNotContainIgnoringCase("select").doesNotContain("lock");
    }

    @Test
    void esperaCumplidaNoGuardaNadaYSePuedeRepetir() throws Exception {
        String bcp = banco("BCP", 1000, hoy().toString());
        String c = nuevoContrato("S1");
        Map<String, Object> cobro = mapa("monto", 10, "origen", "CUENTA", "cuentaId", bcp);
        Supplier<Respuesta> cobrar = () -> postClave(ALQUILERES + "/" + c + "/pagos", "clave-1", cobro);
        try (Connection x = conexion()) {
            ejecutarEn(x, fila("cuenta_dinero", bcp));
            ocupada(de(enParalelo(cobrar)));
        }
        assertThat(filas(baseDe(e.id()), "SELECT id FROM alquiler_pago")).isEmpty();
        exigir(cobrar.get(), 201);
        exigir(cobrar.get(), 200);
        assertThat(filas(baseDe(e.id()), "SELECT id FROM alquiler_pago")).hasSize(1);
        assertThat(saldo(bcp)).isEqualByComparingTo("1010");
    }

    @Test
    void elTurnoTambienTieneLimite() throws Exception {
        String c = nuevoContrato("S1");
        try (Connection x = conexion()) {
            ejecutarEn(x, "SELECT pg_advisory_xact_lock(hashtextextended('FINANZAS:GASTOS_Y_ALQUILERES', 0))");
            ocupada(de(enParalelo(() -> cobrar(c, "monto", 10, "origen", "EXTERNO"))));
        }
        exigir(cobrar(c, "monto", 10, "origen", "EXTERNO"), 201);
    }

    @Test
    void elRestoDeLaEmpresaSigueTrabajando() throws Exception {
        String bcp = banco("BCP", 1000, hoy().toString());
        List<CompletableFuture<Respuesta>> cobros = new ArrayList<>();
        List<String> contratos = new ArrayList<>();
        for (int i = 0; i < 5; i++) contratos.add(nuevoContrato("S" + i));
        try (Connection x = conexion()) {
            ejecutarEn(x, fila("cuenta_dinero", bcp));
            for (String c : contratos) {
                cobros.add(enParalelo(() -> cobrar(c, "monto", 10, "origen", "CUENTA", "cuentaId", bcp)));
            }
            hastaQueEsperen(5);
            // La cuenta sigue ocupada cuando llegan las respuestas
            exigir(de(enParalelo(() -> get_("/api/v1/productos", e.token()))), 200);
            for (var c : cobros) ocupada(de(c));
        }
    }

    @Test
    void dosOperacionesQueSeEsperanEntreSi() throws Exception {
        String a = banco("BCP", 1000, hoy().toString());
        String b = banco("Interbank", 1000, hoy().toString());
        boolean orden = UUID.fromString(a).compareTo(UUID.fromString(b)) < 0;
        String primera = orden ? a : b;
        String segunda = orden ? b : a;
        try (Connection x = conexion()) {
            // Así la espera cruzada la detecta el traslado y no esta conexión
            ejecutarEn(x, "SET deadlock_timeout = '30s'");
            ejecutarEn(x, fila("cuenta_dinero", segunda));
            var traslado = enParalelo(() -> post_(CUENTAS + "/traslados", e.token(),
                    mapa("desdeId", a, "haciaId", b, "monto", 50)));
            hastaQueEsperen(1);
            ejecutarEn(x, fila("cuenta_dinero", primera));
            ocupada(de(traslado));
        }
        assertThat(saldo(a)).isEqualByComparingTo("1000");
        assertThat(saldo(b)).isEqualByComparingTo("1000");
    }

    @Test
    void sinConexionesLibres() throws Exception {
        HikariDataSource pool = (HikariDataSource) fuentes.de(e.id());
        long antes = pool.getConnectionTimeout();
        List<Connection> tomadas = new ArrayList<>();
        pool.setConnectionTimeout(1000);
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) tomadas.add(pool.getConnection());
            Respuesta r = get_(ALQUILERES, e.token());
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(503);
            assertThat(r.codigo()).isEqualTo("EMPRESA_OCUPADA");
            assertThat(r.cuerpo().toString()).doesNotContain("empresa-").doesNotContain("Connection");
        } finally {
            for (Connection c : tomadas) c.close();
            pool.setConnectionTimeout(antes);
        }
        exigir(get_(ALQUILERES, e.token()), 200);
    }

    @Test
    void elContadorDeAvisosOcupaUnaSolaConexion() throws Exception {
        String c = nuevoContrato("S1");
        String antes = exigir(get_(CONTADOR, e.token()), 200).toString();
        assertThat(antes).containsPattern("[1-9]");
        List<CompletableFuture<Respuesta>> contadores = new ArrayList<>();
        try (Connection x = conexion()) {
            ejecutarEn(x, fila("alquiler_contrato", c));
            contadores.add(enParalelo(() -> get_(CONTADOR, e.token())));
            hastaQueEsperen(1);
            for (int i = 0; i < 4; i++) {
                contadores.add(enParalelo(() -> get_(CONTADOR, e.token())));
            }
            for (int i = 1; i < 5; i++) {
                assertThat(exigir(de(contadores.get(i)), 200).toString()).isEqualTo(antes);
            }
            assertThat(esperando()).isEqualTo(1);
            assertThat(exigir(de(contadores.get(0)), 200).toString()).isEqualTo(antes);
        }
        assertThat(exigir(get_(CONTADOR, e.token()), 200).toString()).isEqualTo(antes);
    }

    /** El envío del día es uno solo: con una fuente ocupada espera a la próxima vuelta en vez de salir incompleto. */
    @Test
    void resumenDiarioConUnaFuenteOcupada() throws Exception {
        String c = nuevoContrato("S1");
        exigir(put_("/api/v1/avisos/preferencias", e.token(), Map.of("correo", true)), 200);
        LocalDateTime manana = LocalDateTime.of(hoy(), LocalTime.of(8, 0));
        Supplier<Integer> procesar = () -> resumenes.procesar(manana, List.of(e.id())).envios();
        try (Connection x = conexion()) {
            ejecutarEn(x, fila("alquiler_contrato", c));
            assertThat(CompletableFuture.supplyAsync(procesar, hilos).get(20, TimeUnit.SECONDS)).isZero();
        }
        assertThat(procesar.get()).isEqualTo(1);
        assertThat(filas(baseDe(e.id()), "SELECT estado FROM envio_notificacion")).singleElement()
                .satisfies(f -> assertThat(f.get("estado")).isEqualTo("ENVIADO"));
    }

    @Test
    void controlYMigracionesSinLimite() throws Exception {
        assertThat(limite((HikariDataSource) fuentes.de(e.id()))).isEqualTo("2s");
        try (HikariDataSource otro = fuentes.crearPool(baseDe(e.id()), 1, "migracion-prueba")) {
            assertThat(limite(otro)).isEqualTo("0");
        }
    }

    private static String limite(HikariDataSource ds) throws Exception {
        try (Connection c = ds.getConnection(); var st = c.createStatement();
             var r = st.executeQuery("SHOW lock_timeout")) {
            r.next();
            return r.getString(1);
        }
    }
}
