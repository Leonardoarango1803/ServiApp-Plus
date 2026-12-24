package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio notificaciones-y-tributos, tareas 3.1 a 3.3: perfil tributario, calendario con fechas relativas, marcas de
 * presentada y acceso. El cronograma de prueba sigue una fórmula fija, así que cargarlo varias veces no cambia nada.
 */
class TributosTest extends PruebaNotificaciones {

    @Test
    void bodegaEnElNrusYPasoAlRmt() {
        EmpresaPrueba b = empresaRuc10();
        cronograma(periodo(-6), periodo(0));
        JsonNode p = exigir(perfil(b.token(), "NRUS", periodo(-6), null, false), 200);
        assertThat(p.path("configurado").asBoolean()).isTrue();
        assertThat(p.path("regimenActual").asText()).isEqualTo("NRUS");

        p = exigir(perfil(b.token(), "RMT", periodo(-3), null, null), 200);
        assertThat(p.path("regimenActual").asText()).isEqualTo("RMT");
        assertThat(lista(p.path("regimenes"))).extracting(r -> r.path("regimen").asText())
                .containsExactly("NRUS", "RMT");

        List<JsonNode> cal = calendario(b.token(), null);
        assertThat(cal).filteredOn(o -> o.path("periodo").asText().compareTo(periodo(-3).toString()) < 0)
                .hasSize(3).allMatch(o -> o.path("obligacion").asText().equals("CUOTA_NRUS"));
        assertThat(cal).filteredOn(o -> o.path("periodo").asText().length() == 7
                        && o.path("periodo").asText().compareTo(periodo(-3).toString()) >= 0)
                .hasSize(4).allMatch(o -> o.path("obligacion").asText().equals("IGV_RENTA"));
    }

    @Test
    void unRuc20NoPuedeEstarEnElNrus() {
        Respuesta r = perfil(e.token(), "NRUS", periodo(-1), null, null);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains("regimen");
        assertThat(exigir(get_(TRIBUTOS + "/perfil", e.token()), 200).path("configurado").asBoolean()).isFalse();
    }

    @Test
    void cambioDeRegimenHaciaAtrasDeUnaDeclaracionEsConflicto() {
        cronograma(periodo(-5), periodo(0));
        exigir(perfil(e.token(), "RMT", periodo(-5), null, null), 200);
        exigir(marcar(e.token(), "IGV_RENTA", periodo(-2).toString(), Fechas.hoy(), null), 200);

        Respuesta r = perfil(e.token(), "GENERAL", periodo(-3), null, null);
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.cuerpo().toString()).contains(periodo(-2).toString());
        assertThat(perfil(e.token(), "GENERAL", periodo(-2), null, null).estado()).isEqualTo(409);
        assertThat(exigir(perfil(e.token(), "GENERAL", periodo(-1), null, null), 200)
                .path("regimenActual").asText()).isEqualTo("GENERAL");
    }

    @Test
    void obligacionesEstadosYRentaAnual() {
        int anioPasado = Fechas.hoy().getYear() - 1;
        cronograma(periodo(-14), periodo(0), anioPasado);
        exigir(perfil(e.token(), "RMT", periodo(-14), false, true), 200);

        List<JsonNode> pasado = calendario(e.token(), null).stream()
                .filter(o -> o.path("periodo").asText().equals(periodo(-3).toString())).toList();
        assertThat(pasado).extracting(o -> o.path("obligacion").asText())
                .containsExactlyInAnyOrder("IGV_RENTA", "PLAME");
        LocalDate esperado = vencimiento(baseMensual(periodo(-3)), e.ruc(), false);
        assertThat(pasado).allSatisfy(o -> {
            assertThat(o.path("vencimiento").asText()).isEqualTo(esperado.toString());
            assertThat(o.path("estado").asText()).isEqualTo("VENCIDA");
        });
        assertThat(obligacion(e.token(), "IGV_RENTA", periodo(0)).path("estado").asText()).isEqualTo("PENDIENTE");

        JsonNode renta = calendario(e.token(), "obligacion=RENTA_ANUAL").stream()
                .filter(o -> o.path("periodo").asText().equals(String.valueOf(anioPasado))).findFirst().orElseThrow();
        assertThat(renta.path("vencimiento").asText())
                .isEqualTo(vencimiento(baseAnual(anioPasado), e.ruc(), false).toString());

        exigir(perfil(e.token(), null, null, true, null), 200);
        assertThat(obligacion(e.token(), "IGV_RENTA", periodo(-3)).path("vencimiento").asText())
                .isEqualTo(vencimiento(baseMensual(periodo(-3)), e.ruc(), true).toString());
        assertThat(exigir(get_(TRIBUTOS + "/calendario", e.token()), 200).path("grupo").asText()).isEqualTo("BC");

        assertThat(calendario(e.token(), "estado=VENCIDA")).isNotEmpty()
                .allMatch(o -> o.path("estado").asText().equals("VENCIDA"));
        assertThat(calendario(e.token(), "anio=" + anioPasado)).isNotEmpty()
                .allMatch(o -> o.path("periodo").asText().startsWith(String.valueOf(anioPasado)));
    }

    @Test
    void periodosCerradosSinCronogramaYEmpresaSinPerfil() {
        Respuesta sinPerfil = get_(TRIBUTOS + "/calendario", e.token());
        assertThat(sinPerfil.estado()).isEqualTo(422);
        assertThat(sinPerfil.codigo()).isEqualTo("PERFIL_TRIBUTARIO_FALTANTE");

        // Nadie carga el cronograma de 2001: todos sus períodos cerrados quedan sin cronograma.
        exigir(perfil(e.token(), "GENERAL", YearMonth.of(2001, 1), null, null), 200);
        List<JsonNode> anio = calendario(e.token(), "anio=2001");
        assertThat(anio).hasSize(13).allSatisfy(o -> {
            assertThat(o.path("estado").asText()).isEqualTo("SIN_CRONOGRAMA");
            assertThat(o.path("vencimiento").isNull() || o.path("vencimiento").isMissingNode()).isTrue();
        });
    }

    @Test
    void marcaPresentadaATiempoFueraDePlazoYDeshecha() {
        cronograma(periodo(-3), periodo(0));
        exigir(perfil(e.token(), "RMT", periodo(-3), null, true), 200);
        LocalDate venc = vencimiento(baseMensual(periodo(-2)), e.ruc(), false);

        JsonNode igv = exigir(marcar(e.token(), "IGV_RENTA", periodo(-2).toString(), venc.minusDays(1), "750012345"), 200);
        assertThat(igv.path("estado").asText()).isEqualTo("PRESENTADA");
        assertThat(igv.path("numeroOrden").asText()).isEqualTo("750012345");
        assertThat(igv.path("fueraDePlazo").asBoolean()).isFalse();

        JsonNode plame = exigir(marcar(e.token(), "PLAME", periodo(-2).toString(), Fechas.hoy(), null), 200);
        assertThat(plame.path("estado").asText()).isEqualTo("PRESENTADA");
        assertThat(plame.path("fueraDePlazo").asBoolean()).isTrue();

        assertThat(marcar(e.token(), "IGV_RENTA", periodo(-2).toString(), Fechas.hoy(), null).estado()).isEqualTo(409);
        assertThat(marcar(e.token(), "IGV_RENTA", periodo(-1).toString(), Fechas.hoy().plusDays(1), null).estado())
                .isEqualTo(400);
        assertThat(marcar(e.token(), "CUOTA_NRUS", periodo(-1).toString(), Fechas.hoy(), null).estado()).isEqualTo(400);

        String contador = usuario("Contador", Set.of("NOTIFICACIONES:TRIBUTOS"));
        String id = igv.path("declaracionId").asText();
        assertThat(post_(TRIBUTOS + "/declaraciones/" + id + "/anulacion", contador,
                Map.of("motivo", "Error")).estado()).isEqualTo(403);
        assertThat(post_(TRIBUTOS + "/declaraciones/" + id + "/anulacion", e.token(), Map.of()).estado())
                .isEqualTo(400);
        JsonNode deshecha = exigir(post_(TRIBUTOS + "/declaraciones/" + id + "/anulacion", e.token(),
                Map.of("motivo", "Era el período anterior")), 200);
        assertThat(deshecha.path("estado").asText()).isEqualTo("VENCIDA");
        assertThat(lista(deshecha.path("historial"))).singleElement()
                .satisfies(h -> assertThat(h.path("motivo").asText()).isEqualTo("Era el período anterior"));
        // El contador vuelve a marcarla con su permiso.
        assertThat(marcar(contador, "IGV_RENTA", periodo(-2).toString(), Fechas.hoy(), null).estado()).isEqualTo(200);
    }

    @Test
    void accesoSegunPermisosYModulo() {
        cronograma(periodo(-1), periodo(0));
        exigir(perfil(e.token(), "RMT", periodo(-1), null, null), 200);
        String vendedor = usuario("Vendedor", Set.of("VENTAS:VER"));
        assertThat(get_(TRIBUTOS + "/calendario", vendedor).estado()).isEqualTo(403);
        String contador = usuario("Contador", Set.of("NOTIFICACIONES:TRIBUTOS"));
        assertThat(get_(TRIBUTOS + "/calendario", contador).estado()).isEqualTo(200);
        assertThat(get_(TRIBUTOS + "/perfil", contador).estado()).isEqualTo(200);
        assertThat(perfil(contador, "GENERAL", periodo(0), null, null).estado()).isEqualTo(403);

        exigir(patch_("/api/v1/modulos/NOTIFICACIONES", e.token(), Map.of("activo", false)), 200);
        assertThat(get_(TRIBUTOS + "/calendario", e.token()).estado()).isEqualTo(403);
        assertThat(get_(TRIBUTOS + "/perfil", e.token()).estado()).isEqualTo(403);
    }
}
