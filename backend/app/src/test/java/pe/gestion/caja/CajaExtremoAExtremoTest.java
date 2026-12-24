package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tareas 5.1 y 5.2: las hojas del cuaderno de la tienda reproducidas de punta a punta. */
class CajaExtremoAExtremoTest extends PruebaCaja {

    @Test
    void hojaDel01DeSetiembreEnModoReporteDiario() {
        modoVentas("REPORTE_DIARIO");
        String leonardo = empleado("Leonardo", "41000001");
        String angel = empleado("Ángel", "41000002");
        String casa = apartado("Casa semana 1", 500, null);
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 40.90);

        assertThat(movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 280, "Pago Leonardo", leonardo).estado())
                .isEqualTo(201);
        assertThat(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto Ángel", angel).estado())
                .isEqualTo(201);
        egreso(e.token(), sesion, "GASTO_MENOR", 17, "Encomienda");
        egreso(e.token(), sesion, "GASTO_MENOR", 6, "Cebada");
        egreso(e.token(), sesion, "GASTO_MENOR", 6, "Gaseosa");
        egreso(e.token(), sesion, "SERVICIOS", 20, "Luz y agua");
        egreso(e.token(), sesion, "GASTO_MENOR", 20, "Menú");
        egreso(e.token(), sesion, "INTERES_PRESTAMO", 100, "Interés del préstamo");
        assertThat(separar(e.token(), sesion, 100, casa).estado()).isEqualTo(201);

        Respuesta cierre = cerrar(e.token(), sesion, Map.of("contado", 1141.90, "declarados", Map.of("TARJETA", 115),
                "guardado", 1100, "observaciones", "Hoja del 01/09"));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        assertThat(cierre.decimal("ventasEfectivoCalculadas")).isEqualByComparingTo("1700");
        assertThat(cierre.decimal("queda")).isEqualByComparingTo("41.90");
        assertThat(d(cierre.cuerpo().path("resumen").path("totalEgresos"))).isEqualByComparingTo("599");
        assertThat(d(cierre.cuerpo().path("resumen").path("gastoNegocio"))).isEqualByComparingTo("449");

        String hoy = cierre.texto("fecha");
        JsonNode reporte = get_("/api/v1/ventas/reportes-diarios?desde=" + hoy + "&hasta=" + hoy, e.token())
                .cuerpo().get(0);
        assertThat(d(reporte.path("pagos").path("EFECTIVO"))).isEqualByComparingTo("1700");
        assertThat(d(reporte.path("pagos").path("TARJETA"))).isEqualByComparingTo("115");
        assertThat(d(reporte.path("total"))).isEqualByComparingTo("1815");

        assertThat(d(get_("/api/v1/personal/empleados/" + angel + "/adelantos", e.token()).cuerpo()
                .path("totalPendiente"))).isEqualByComparingTo("50");

        Respuesta siguiente = abrir(e.token(), caja, 41.90);
        assertThat(siguiente.decimal("fondoPropuesto")).isEqualByComparingTo("41.90");
        assertThat(siguiente.decimal("diferenciaApertura")).isEqualByComparingTo("0");

        JsonNode f = fondo();
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo("1100");
        assertThat(d(apartadoDe(f, casa).path("saldo"))).isEqualByComparingTo("100");
        assertThat(d(f.path("saldoTotal"))).isEqualByComparingTo("1200");
    }

    @Test
    void fondoGuardadoHastaQueNoQuedaNada() {
        sinFinanzas();
        for (Object[] dia : new Object[][] {{"CAJA-1", 2050}, {"CAJA-2", 650}}) {
            String sesion = abrirOk(e.token(), caja((String) dia[0]), dia[1]);
            assertThat(cerrar(e.token(), sesion, Map.of("contado", dia[1], "guardado", dia[1])).estado())
                    .isEqualTo(200);
        }
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("2700");

        assertThat(post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 2000, "responsable", "Melany", "banco", "BCP", "numeroOperacion", "784512",
                "motivo", "Depósito")).estado()).isEqualTo(201);
        assertThat(post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 700, "responsable", "Rosa", "banco", "BCP", "numeroOperacion", "784530",
                "motivo", "Depósito")).estado()).isEqualTo(201);

        JsonNode f = fondo();
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo("0");
        assertThat(d(f.path("saldoTotal"))).isEqualByComparingTo("0");
        String hoy = Fechas.hoy().toString();
        JsonNode movs = get_("/api/v1/fondo-guardado/movimientos?desde=" + hoy + "&hasta=" + hoy, e.token()).cuerpo();
        assertThat(movs.path("movimientos")).hasSize(4);
        assertThat(d(movs.path("salidasPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("2700");

        // Otra empresa no ve nada de esto
        EmpresaPrueba otra = nuevaEmpresa();
        JsonNode ajeno = get_("/api/v1/fondo-guardado", otra.token()).cuerpo();
        assertThat(d(ajeno.path("saldoTotal"))).isEqualByComparingTo("0");
        assertThat(get_("/api/v1/fondo-guardado/movimientos", otra.token()).cuerpo().path("movimientos")).isEmpty();
        assertThat(get_("/api/v1/cajas", otra.token()).cuerpo()).isEmpty();
        String sesionAjena = movs.path("movimientos").get(0).path("sesionId").asText();
        assertThat(get_("/api/v1/cajas/sesiones/" + sesionAjena, otra.token()).estado()).isEqualTo(404);
    }
}
