package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio notificaciones-y-tributos, tareas 2.1 y 2.2: cronograma de SUNAT de la plataforma. El cronograma es global y
 * todas las pruebas lo comparten, así que cada prueba usa años propios.
 */
class CronogramaTributarioTest extends PruebaNotificaciones {

    @Test
    void registraElPeriodoConSusOnceFechas() {
        Map<String, Object> f = fechas(LocalDate.parse("2053-02-12"));
        f.put("9", "2053-02-25");
        f.put("BC", "2053-02-26");
        JsonNode p = exigir(registrarPeriodo("MENSUAL", "2053-01", f), 200);
        assertThat(p.path("fechas").size()).isEqualTo(11);
        assertThat(p.path("fechas").path("0").asText()).isEqualTo("2053-02-12");
        assertThat(p.path("fechas").path("9").asText()).isEqualTo("2053-02-25");
        assertThat(p.path("fechas").path("BC").asText()).isEqualTo("2053-02-26");
        assertThat(p.path("registradoPor").isNull()).isFalse();
    }

    @Test
    void rechazaDigitoFaltanteYFechaAntesDelCierre() {
        Map<String, Object> sin7 = fechas(LocalDate.parse("2053-03-12"));
        sin7.remove("7");
        Respuesta r = registrarPeriodo("MENSUAL", "2053-02", sin7);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains("dígito 7");

        Map<String, Object> antes = fechas(LocalDate.parse("2053-04-12"));
        antes.put("4", "2053-03-20");
        assertThat(registrarPeriodo("MENSUAL", "2053-03", antes).estado()).isEqualTo(400);
        assertThat(lista(exigir(get_(CRONOGRAMA + "?anio=2053", tokenOperador()), 200)))
                .noneMatch(p -> p.path("periodo").asText().equals("2053-02") || p.path("periodo").asText().equals("2053-03"));

        assertThat(registrarPeriodo("SEMANAL", "2053-03", fechas(LocalDate.parse("2053-04-12"))).estado()).isEqualTo(400);
        assertThat(registrarPeriodo("ANUAL", "2053-03", fechas(LocalDate.parse("2054-03-12"))).estado()).isEqualTo(400);
    }

    @Test
    void laCorreccionReemplazaLaFechaYGuardaElCambio() {
        exigir(registrarPeriodo("MENSUAL", "2054-01", fechas(LocalDate.parse("2054-02-12"))), 200);
        Map<String, Object> f = fechas(LocalDate.parse("2054-02-12"));
        f.put("3", "2054-02-27");
        JsonNode p = exigir(registrarPeriodo("MENSUAL", "2054-01", f), 200);
        assertThat(p.path("fechas").path("3").asText()).isEqualTo("2054-02-27");
        assertThat(p.path("fechas").path("2").asText()).isEqualTo("2054-02-14");
        assertThat(lista(p.path("cambios"))).singleElement().satisfies(c -> {
            assertThat(c.path("grupo").asText()).isEqualTo("3");
            assertThat(c.path("anterior").asText()).isEqualTo("2054-02-15");
            assertThat(c.path("nuevo").asText()).isEqualTo("2054-02-27");
        });
        // Registrar las mismas fechas no agrega cambios.
        assertThat(lista(exigir(registrarPeriodo("MENSUAL", "2054-01", f), 200).path("cambios"))).hasSize(1);
    }

    @Test
    void importaElCronogramaCompletoDelAnio() {
        StringBuilder csv = new StringBuilder("tipo,periodo,d0,d1,d2,d3,d4,d5,d6,d7,d8,d9,bc\n");
        for (int m = 1; m <= 12; m++) {
            csv.append(fila("MENSUAL", YearMonth.of(2052, m).toString(), YearMonth.of(2052, m).plusMonths(1).atDay(12)));
        }
        csv.append(fila("ANUAL", "2051", LocalDate.parse("2052-03-20")));
        JsonNode r = exigir(importarCronograma(csv.toString()), 200);
        assertThat(r.path("periodos").asInt()).isEqualTo(13);
        List<JsonNode> anio = lista(exigir(get_(CRONOGRAMA + "?anio=2052", tokenOperador()), 200));
        assertThat(anio).filteredOn(p -> p.path("tipo").asText().equals("MENSUAL")).hasSize(12);
        assertThat(lista(exigir(get_(CRONOGRAMA + "?anio=2051", tokenOperador()), 200)))
                .anyMatch(p -> p.path("tipo").asText().equals("ANUAL") && p.path("fechas").path("BC").asText().equals("2052-03-30"));
    }

    @Test
    void unaFilaConFechaInvalidaRechazaTodaLaImportacion() {
        StringBuilder csv = new StringBuilder("tipo,periodo,d0,d1,d2,d3,d4,d5,d6,d7,d8,d9,bc\n");
        for (int m = 1; m <= 5; m++) {
            csv.append(fila("MENSUAL", YearMonth.of(2055, m).toString(), YearMonth.of(2055, m).plusMonths(1).atDay(12)));
        }
        String texto = csv.toString().replace("2055-05-12", "2055-13-01");
        Respuesta r = importarCronograma(texto);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(lista(r.cuerpo().path("errores"))).singleElement().satisfies(e -> {
            assertThat(e.path("fila").asInt()).isEqualTo(5);
            assertThat(e.path("mensaje").asText()).contains("2055-13-01");
        });
        assertThat(lista(exigir(get_(CRONOGRAMA + "?anio=2055", tokenOperador()), 200))).isEmpty();
    }

    @Test
    void listaLosPeriodosPorCargarHastaDosMesesDespues() {
        StringBuilder csv = new StringBuilder();
        for (int m = 1; m <= 10; m++) {
            csv.append(fila("MENSUAL", YearMonth.of(2057, m).toString(), YearMonth.of(2057, m).plusMonths(1).atDay(12)));
        }
        csv.append(fila("ANUAL", "2056", LocalDate.parse("2057-03-20")));
        exigir(importarCronograma(csv.toString()), 200);
        List<JsonNode> pendientes = lista(exigir(get_(CRONOGRAMA + "/pendientes?fecha=2057-11-20", tokenOperador()), 200));
        assertThat(pendientes).extracting(p -> p.path("tipo").asText() + " " + p.path("periodo").asText())
                .containsExactly("MENSUAL 2057-11", "MENSUAL 2057-12", "MENSUAL 2058-01", "ANUAL 2057");
    }

    @Test
    void unUsuarioDeEmpresaNoAccedeAlCronograma() {
        assertThat(get_(CRONOGRAMA + "?anio=2052", e.token()).estado()).isEqualTo(403);
        assertThat(put_(CRONOGRAMA + "/MENSUAL/periodos/2058-01", e.token(),
                Map.of("fechas", fechas(LocalDate.parse("2058-02-12")))).estado()).isEqualTo(403);
        assertThat(get_(CRONOGRAMA + "/pendientes", e.token()).estado()).isEqualTo(403);
    }
}
