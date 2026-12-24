package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.EsquemaAnterior;
import pe.gestion.plataforma.empresas.MigradorEmpresas;

/** Tareas 1.1, 3.1 a 3.4: catálogo, migración, cajas, categorías con naturaleza y apertura de sesiones. */
class CajaConfiguracionTest extends PruebaCaja {

    @Autowired
    MigradorEmpresas migrador;

    private JsonNode item(String lista, String codigo) {
        for (JsonNode i : get_("/api/v1/listas/" + lista + "?incluirInactivos=true", e.token()).cuerpo()) {
            if (i.path("codigo").asText().equals(codigo)) return i;
        }
        return null;
    }

    @Test
    void empresaNuevaRecibeCategoriasConNaturalezaYEfectivoMarcado() {
        assertThat(item("CATEGORIA_EGRESO_CAJA", "PAGO_PERSONAL").path("atributos").path("naturaleza").asText())
                .isEqualTo("PAGO_PERSONAL");
        assertThat(item("CATEGORIA_EGRESO_CAJA", "INTERES_PRESTAMO").path("atributos").path("naturaleza").asText())
                .isEqualTo("GASTO_FINANCIERO");
        assertThat(item("CATEGORIA_INGRESO_CAJA", "PRESTAMO_RECIBIDO").path("atributos").path("naturaleza").asText())
                .isEqualTo("FINANCIAMIENTO");
        assertThat(item("MEDIO_PAGO", "EFECTIVO").path("atributos").path("efectivo").asBoolean()).isTrue();
        List<String> permisos = mapper.convertValue(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"),
                mapper.getTypeFactory().constructCollectionType(List.class, String.class));
        assertThat(permisos).contains("CAJA:VER", "CAJA:OPERAR", "CAJA:SUPERVISAR", "CAJA:CONFIGURAR");
    }

    @Test
    void empresaExistenteRecibeCategoriasYAtributoAlMigrar() {
        String base = baseDe(e.id());
        // Simula una empresa aprovisionada antes de este cambio: sin tablas de caja ni adelantos, sin categorías.
        sql(base, EsquemaAnterior.SIN_MULTI_SEDE);
        sql(base, EsquemaAnterior.SIN_MESA_AYUDA);
        sql(base, EsquemaAnterior.SIN_PAGOS_EN_LINEA);
        sql(base, EsquemaAnterior.SIN_PROMOCIONES_POR_CANAL);
        sql(base, EsquemaAnterior.SIN_TIENDA_WEB);
        sql(base, EsquemaAnterior.SIN_VARIANTES);
        sql(base, EsquemaAnterior.SIN_REPORTES);
        sql(base, EsquemaAnterior.SIN_SIMULADORES);
        sql(base, EsquemaAnterior.SIN_PRECIOS);
        sql(base, EsquemaAnterior.SIN_NOTIFICACIONES);
        sql(base, EsquemaAnterior.SIN_GASTOS_ALQUILERES);
        sql(base, EsquemaAnterior.SIN_FINANZAS);
        sql(base, EsquemaAnterior.SIN_COMPRAS);
        sql(base, EsquemaAnterior.SIN_PLANILLA);
        sql(base, """
                DROP TABLE caja_movimiento, caja_sesion, caja, fondo_movimiento, fondo_apartado, fondo_guardado,
                           adelanto CASCADE;
                DROP TABLE cobro_aplicacion, cobro, cuenta_cobrar;
                ALTER TABLE cliente DROP COLUMN limite_credito;
                DELETE FROM flyway_schema_history WHERE version IN ('1.9', '1.10', '1.11');
                DELETE FROM lista_valor_item WHERE lista IN ('CATEGORIA_EGRESO_CAJA', 'CATEGORIA_INGRESO_CAJA');
                UPDATE lista_valor_item SET atributos = NULL WHERE lista = 'MEDIO_PAGO' AND codigo = 'EFECTIVO';
                """);
        assertThat(item("CATEGORIA_EGRESO_CAJA", "GUARDADO")).isNull();

        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);

        assertThat(item("CATEGORIA_EGRESO_CAJA", "GUARDADO").path("atributos").path("naturaleza").asText())
                .isEqualTo("TRASLADO");
        assertThat(item("CATEGORIA_INGRESO_CAJA", "APORTE_DUENO").path("origen").asText()).isEqualTo("GLOBAL");
        assertThat(item("MEDIO_PAGO", "EFECTIVO").path("atributos").path("efectivo").asBoolean()).isTrue();
        String caja = caja("CAJA-1");
        assertThat(abrir(e.token(), caja, 50).estado()).isEqualTo(201);
    }

    @Test
    void listaSinValidadorSeEditaComoAntes() {
        assertThat(post_("/api/v1/listas/UNIDAD_MEDIDA", e.token(), Map.of("codigo", "SACO", "nombre", "Saco",
                "atributos", Map.of("cualquiera", 1))).estado()).isEqualTo(201);
        Respuesta r = put_("/api/v1/listas/UNIDAD_MEDIDA/items/SACO", e.token(), Map.of("nombre", "Saco de 50 kg",
                "orden", 9, "atributos", Map.of("otro", "x")));
        assertThat(r.estado()).isEqualTo(200);
        JsonNode i = item("UNIDAD_MEDIDA", "SACO");
        assertThat(i.path("nombre").asText()).isEqualTo("Saco de 50 kg");
        assertThat(i.path("atributos").path("otro").asText()).isEqualTo("x");
        assertThat(put_("/api/v1/listas/UNIDAD_MEDIDA/items/NOEXISTE", e.token(), Map.of("nombre", "X")).estado())
                .isEqualTo(404);
    }

    @Test
    void altaCodigoRepetidoYDesactivacionConSesionAbierta() {
        String caja = caja("CAJA-1");
        JsonNode lista = get_("/api/v1/cajas", e.token()).cuerpo();
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).path("activo").asBoolean()).isTrue();

        Respuesta repetida = post_("/api/v1/cajas", e.token(), Map.of("codigo", "CAJA-1", "nombre", "Otra"));
        assertThat(repetida.estado()).isEqualTo(409);

        String sesion = abrirOk(e.token(), caja, 100);
        Respuesta desactivar = put_("/api/v1/cajas/" + caja, e.token(), Map.of("activo", false));
        assertThat(desactivar.estado()).isEqualTo(409);
        assertThat(desactivar.codigo()).isEqualTo("CAJA_CON_SESION_ABIERTA");
        assertThat(desactivar.texto("sesionId")).isEqualTo(sesion);

        String cajero = cajero("Cajero1");
        assertThat(post_("/api/v1/cajas", cajero, Map.of("codigo", "CAJA-2", "nombre", "Caja 2")).estado())
                .isEqualTo(403);
    }

    @Test
    void categoriaPropiaSinNaturalezaYCambioConMovimientos() {
        Respuesta propia = post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "CEBADA",
                "nombre", "Cebada para la casa", "atributos", Map.of("naturaleza", "GASTO")));
        assertThat(propia.estado()).isEqualTo(201);

        Respuesta sinNaturaleza = post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "OTRO",
                "nombre", "Otro"));
        assertThat(sinNaturaleza.estado()).isEqualTo(400);
        Respuesta noPermitida = post_("/api/v1/listas/CATEGORIA_INGRESO_CAJA", e.token(), Map.of("codigo", "VENTA_X",
                "nombre", "Venta", "atributos", Map.of("naturaleza", "GASTO")));
        assertThat(noPermitida.estado()).isEqualTo(400);

        assertThat(post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "MERCADO",
                "nombre", "Mercadería del mercado", "atributos", Map.of("naturaleza", "COMPRA_MERCADERIA"))).estado())
                .isEqualTo(201);
        // Sin movimientos la naturaleza todavía puede corregirse
        assertThat(put_("/api/v1/listas/CATEGORIA_EGRESO_CAJA/items/CEBADA", e.token(),
                Map.of("atributos", Map.of("naturaleza", "GASTO_FINANCIERO"))).estado()).isEqualTo(200);

        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        egreso(e.token(), sesion, "CEBADA", 6, "Cebada");
        egreso(e.token(), sesion, "MERCADO", 100, "Verduras");
        Respuesta cambio = put_("/api/v1/listas/CATEGORIA_EGRESO_CAJA/items/MERCADO", e.token(),
                Map.of("atributos", Map.of("naturaleza", "GASTO")));
        assertThat(cambio.estado()).isEqualTo(409);
        assertThat(cambio.codigo()).isEqualTo("ELEMENTO_EN_USO");
        // Cambiar solo el nombre sí se permite
        assertThat(put_("/api/v1/listas/CATEGORIA_EGRESO_CAJA/items/MERCADO", e.token(),
                Map.of("nombre", "Mercado", "atributos", Map.of("naturaleza", "COMPRA_MERCADERIA"))).estado())
                .isEqualTo(200);
        // Los elementos de la plataforma no se editan
        assertThat(put_("/api/v1/listas/CATEGORIA_EGRESO_CAJA/items/GASTO_MENOR", e.token(),
                Map.of("atributos", Map.of("naturaleza", "TRASLADO"))).estado()).isEqualTo(409);
        assertThat(delete_("/api/v1/listas/CATEGORIA_EGRESO_CAJA/items/MERCADO", e.token()).codigo())
                .isEqualTo("ELEMENTO_EN_USO");
        JsonNode resumen = sesion(e.token(), sesion).path("resumen");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("GASTO_FINANCIERO"))).isEqualByComparingTo("6");
    }

    @Test
    void aperturaConFondoHeredadoDistintoYPrimeraVez() {
        String caja = caja("CAJA-1");
        Respuesta primera = abrir(e.token(), caja, 100);
        assertThat(primera.estado()).isEqualTo(201);
        assertThat(primera.texto("estado")).isEqualTo("ABIERTA");
        assertThat(primera.decimal("fondoInicial")).isEqualByComparingTo("100");
        assertThat(primera.decimal("diferenciaApertura")).isEqualByComparingTo("0");
        assertThat(cerrar(e.token(), primera.texto("id"), Map.of("contado", 100, "guardado", 61.10)).estado())
                .isEqualTo(200);
        assertThat(d(get_("/api/v1/cajas", e.token()).cuerpo().get(0).path("fondoPropuesto")))
                .isEqualByComparingTo("38.90");

        Respuesta igual = abrir(e.token(), caja, 38.90);
        assertThat(igual.decimal("fondoPropuesto")).isEqualByComparingTo("38.90");
        assertThat(igual.decimal("diferenciaApertura")).isEqualByComparingTo("0");
        assertThat(cerrar(e.token(), igual.texto("id"), Map.of("contado", 38.90)).estado()).isEqualTo(200);

        Respuesta distinta = abrir(e.token(), caja, 30);
        assertThat(distinta.estado()).isEqualTo(201);
        assertThat(distinta.decimal("fondoInicial")).isEqualByComparingTo("30");
        assertThat(distinta.decimal("diferenciaApertura")).isEqualByComparingTo("-8.90");
    }

    @Test
    void cajaYaAbiertaYUsuarioConOtraSesion() {
        String caja1 = caja("CAJA-1");
        String caja2 = caja("CAJA-2");
        String sesion = abrirOk(e.token(), caja1, 50);
        String otro = cajero("Otro");

        Respuesta ocupada = abrir(otro, caja1, 10);
        assertThat(ocupada.estado()).isEqualTo(409);
        assertThat(ocupada.codigo()).isEqualTo("CAJA_YA_ABIERTA");
        assertThat(ocupada.texto("usuarioId")).isNotBlank();

        Respuesta segunda = abrir(e.token(), caja2, 10);
        assertThat(segunda.estado()).isEqualTo(409);
        assertThat(segunda.codigo()).isEqualTo("SESION_ABIERTA");
        assertThat(segunda.texto("sesionId")).isEqualTo(sesion);
    }

    @Test
    void dosAperturasSimultaneasDeLaMismaCaja() throws Exception {
        String caja = caja("CAJA-1");
        String a = cajero("Ana");
        String b = cajero("Beto");
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> r = new ArrayList<>();
            for (String token : List.of(a, b)) {
                Callable<Integer> tarea = () -> {
                    salida.await();
                    return abrir(token, caja, 20).estado();
                };
                r.add(pool.submit(tarea));
            }
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : r) estados.add(f.get());
            assertThat(estados).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
    }
}
