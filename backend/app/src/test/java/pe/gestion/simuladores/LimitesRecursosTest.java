package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio limitar-rangos-y-ejecuciones (issue #18), tarea 1.1: los topes de días de los simuladores, las campañas, la
 * búsqueda de sesiones y el listado de reportes diarios; el tope de líneas antes de procesar el ingreso masivo y los
 * ajustes; y el mes de inicio de un régimen tributario. Cada tope tiene su caso de borde, que sigue como hoy.
 */
class LimitesRecursosTest extends PruebaSimuladores {

    private final LocalDate hoy = Fechas.hoy();

    private static void rechazo(Respuesta r, String campo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains(campo);
    }

    private Map<String, Object> promo(String polo, LocalDate desde, LocalDate hasta) {
        Map<String, Object> p = promocion("Polo 10", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(polo)));
        p.put("desde", desde.toString());
        p.put("hasta", hasta.toString());
        return p;
    }

    // ---------- Simuladores y campañas ----------

    @Test
    void simularUnaPromocionDeMasDe366DiasResponde400() {
        String polo = producto("POLO", 22, 40, null, 100);
        Respuesta larga = post_(SIMULADORES + "/simulacion-promocion", e.token(),
                Map.of("promocion", promo(polo, hoy.plusDays(1), hoy.plusYears(3))));
        rechazo(larga, "promocion.hasta");
        assertThat(larga.cuerpo().toString()).contains("366");

        // 366 días, como hoy.
        exigir(post_(SIMULADORES + "/simulacion-promocion", e.token(),
                Map.of("promocion", promo(polo, hoy.plusDays(1), hoy.plusDays(366)))), 200);
    }

    @Test
    void campanaDeMasDe366DiasNoSeGuardaNiSeSimula() {
        String polo = producto("POLO", 22, 40, null, 100);
        Respuesta larga = post_("/api/v1/campanas", e.token(), Map.of("codigo", "LARGA", "nombre", "Larga",
                "desde", hoy.plusDays(1).toString(), "hasta", hoy.plusYears(2).toString()));
        rechazo(larga, "hasta");

        String regalos = crearPromocion("Regalos", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(polo)));
        String campana = exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "ANIO", "nombre", "Un año",
                "desde", hoy.plusDays(1).toString(), "hasta", hoy.plusDays(366).toString(),
                "promociones", List.of(regalos))), 201).path("id").asText();
        exigir(post_(SIMULADORES + "/simulacion-campana", e.token(), Map.of("campanaId", campana)), 200);

        // Una campaña guardada antes del tope, más larga, no se simula.
        sql(baseDe(e.id()), "UPDATE campana SET hasta = DATE '" + hoy.plusYears(3) + "' WHERE id = '" + campana + "'");
        rechazo(post_(SIMULADORES + "/simulacion-campana", e.token(), Map.of("campanaId", campana)), "campanaId");
    }

    // ---------- Listados por rango ----------

    @Test
    void busquedaDeSesionesHasta92Dias() {
        rechazo(get_("/api/v1/cajas/sesiones?desde=" + hoy.minusDays(365) + "&hasta=" + hoy, e.token()), "hasta");
        exigir(get_("/api/v1/cajas/sesiones?desde=" + hoy.minusDays(91) + "&hasta=" + hoy, e.token()), 200);
    }

    @Test
    void listadoDeReportesDiariosHasta92Dias() {
        String url = "/api/v1/ventas/reportes-diarios?desde=";
        rechazo(get_(url + hoy.minusYears(2) + "&hasta=" + hoy, e.token()), "hasta");
        rechazo(get_(url + hoy + "&hasta=" + hoy.minusDays(1), e.token()), "hasta");
        exigir(get_(url + hoy.minusDays(91) + "&hasta=" + hoy, e.token()), 200);
    }

    // ---------- Líneas antes de procesar ----------

    @Test
    void ingresoMasivoYAjusteDeMasDe10000LineasSeRechazanAntesDeProcesar() {
        List<Map<String, Object>> lineas = new ArrayList<>();
        List<Map<String, Object>> conteos = new ArrayList<>();
        for (int i = 0; i <= 10_000; i++) {
            lineas.add(Map.of("codigo", "NO-EXISTE-" + i, "cantidad", 1, "costoUnitario", 1));
            conteos.add(Map.of("productoId", UUID.randomUUID().toString(), "cantidadContada", 1));
        }
        Respuesta masivo = post_("/api/v1/inventario/ingresos/masivo", e.token(),
                Map.of("almacenId", tienda, "motivo", "COMPRA", "lineas", lineas));
        rechazo(masivo, "lineas");
        assertThat(masivo.cuerpo().toString()).contains("10000").doesNotContain("NO-EXISTE");

        Respuesta ajuste = post_("/api/v1/inventario/ajustes", e.token(),
                Map.of("almacenId", tienda, "motivo", "CONTEO", "conteos", conteos));
        rechazo(ajuste, "conteos");
        assertThat(ajuste.cuerpo().toString()).contains("10000");
    }

    // ---------- Tributos ----------

    @Test
    void inicioDeUnRegimenEntre2000YDoceMesesAdelante() {
        Map<String, Object> d = new HashMap<>(Map.of("regimen", "RMT", "desde", "0000-01"));
        rechazo(put_("/api/v1/tributos/perfil", e.token(), d), "desde");
        d.put("desde", YearMonth.from(hoy).plusMonths(25).toString());
        rechazo(put_("/api/v1/tributos/perfil", e.token(), d), "desde");

        d.put("desde", "2000-01");
        exigir(put_("/api/v1/tributos/perfil", e.token(), d), 200);
        d.put("desde", YearMonth.from(hoy).plusMonths(12).toString());
        exigir(put_("/api/v1/tributos/perfil", e.token(), d), 200);
    }
}
