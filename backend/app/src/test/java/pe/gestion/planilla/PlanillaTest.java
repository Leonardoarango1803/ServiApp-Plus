package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 5.2 a 5.9: periodos, cálculo, cargos, confirmación, pagos, consultas, liquidación y acceso. */
class PlanillaTest extends PruebaPlanilla {

    private static final String P = "/api/v1/planillas";

    private JsonNode generar(String empleado) {
        Respuesta r = post_(P + "/periodos", e.token(), Map.of("empleadoId", empleado));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo().get(0);
    }

    private Respuesta pagar(String clave, Map<String, Object> datos) {
        var peticion = MockMvcRequestBuilders.post(P + "/pagos");
        if (clave != null) peticion.header("Idempotency-Key", clave);
        return ejecutar(peticion, e.token(), datos);
    }

    private Respuesta confirmar(String periodo, Map<String, Object> datos) {
        return post_(P + "/periodos/" + periodo + "/confirmacion", e.token(), datos == null ? Map.of() : datos);
    }

    private JsonNode periodo(String id) {
        return get_(P + "/periodos/" + id, e.token()).cuerpo();
    }

    private JsonNode cargo(String empleado, String tipo) {
        for (JsonNode c : cargos(empleado).path("cargos")) {
            if (c.path("tipo").asText().equals(tipo)) return c;
        }
        throw new AssertionError("Cargo " + tipo + " no encontrado");
    }

    private List<JsonNode> movimientosPlanilla(String sesion) {
        List<JsonNode> r = new java.util.ArrayList<>();
        for (JsonNode m : sesion(e.token(), sesion).path("movimientos")) {
            if (m.path("categoria").asText().equals("PAGO_PLANILLA")) r.add(m);
        }
        return r;
    }

    private void adelanto(String sesion, String empleado, Object monto) {
        Respuesta r = movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", monto, "Adelanto", empleado);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    @Test
    void semanaDeBrigidaDesdeElBorradorHastaLaAnulacion() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        LocalDate martes = w.plusDays(6);
        String brigida = porDia("Brígida", w, 40, 20, 6, DayOfWeek.TUESDAY);
        String showy = porDia("Showy", w.plusDays(1), 40, 20, 0, DayOfWeek.TUESDAY);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        adelanto(sesion, brigida, 41);
        marcarOk(brigida, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "MEDIO_DIA", "DESCANSO");
        marcarOk(showy, w.plusDays(1), "COMPLETO", "COMPLETO", "DESCANSO", "COMPLETO", "COMPLETO", "DESCANSO");

        // Pagos por hacer: ambos periodos vencidos y sin generar
        JsonNode porHacer = get_(P + "/por-hacer?fecha=" + martes, e.token()).cuerpo();
        assertThat(porHacer).hasSize(2);
        for (JsonNode x : porHacer) {
            assertThat(x.path("hasta").asText()).isEqualTo(martes.toString());
            assertThat(x.path("generado").asBoolean()).isFalse();
        }
        assertThat(get_(P + "/por-hacer", e.token()).cuerpo().get(0).path("atrasado").asBoolean()).isTrue();

        // Generación en lote hasta el martes: Brígida de miércoles a martes; Showy desde su ingreso (jueves)
        Respuesta lote = post_(P + "/periodos", e.token(), Map.of("fecha", martes.toString()));
        assertThat(lote.estado()).as(lote.cuerpo().toString()).isEqualTo(201);
        assertThat(lote.cuerpo()).hasSize(2);
        JsonNode pb = null;
        JsonNode ps = null;
        for (JsonNode x : lote.cuerpo()) {
            if (x.path("empleadoId").asText().equals(brigida)) pb = x;
            if (x.path("empleadoId").asText().equals(showy)) ps = x;
        }
        assertThat(pb.path("desde").asText()).isEqualTo(w.toString());
        assertThat(pb.path("hasta").asText()).isEqualTo(martes.toString());
        assertThat(pb.path("estado").asText()).isEqualTo("BORRADOR");
        assertThat(pb.path("diasCompletos").asInt()).isEqualTo(5);
        assertThat(pb.path("mediosDias").asInt()).isEqualTo(1);
        assertThat(pb.path("descansos").asInt()).isEqualTo(1);
        assertThat(d(pb.path("base"))).isEqualByComparingTo("220");
        assertThat(d(pb.path("cargosPendientes"))).isEqualByComparingTo("41");
        assertThat(d(pb.path("descuentoCargos"))).isEqualByComparingTo("41");
        assertThat(d(pb.path("neto"))).isEqualByComparingTo("179");
        assertThat(ps.path("desde").asText()).isEqualTo(w.plusDays(1).toString());
        assertThat(d(ps.path("neto"))).isEqualByComparingTo("160");
        // Duplicado: el siguiente periodo de Brígida ya es otro
        assertThat(generar(brigida).path("desde").asText()).isEqualTo(martes.plusDays(1).toString());

        // Confirmar y pagar en un paso desde la caja, con idempotencia
        String periodo = pb.path("id").asText();
        Map<String, Object> pago = Map.of("periodos", List.of(periodo), "origen", "CAJA");
        Respuesta pagado = pagar("pago-brigida", pago);
        assertThat(pagado.estado()).as(pagado.cuerpo().toString()).isEqualTo(201);
        assertThat(pagado.cuerpo().path("periodos").get(0).path("estado").asText()).isEqualTo("PAGADO");
        String pagoId = pagado.cuerpo().path("pagos").get(0).path("id").asText();
        assertThat(d(pagado.cuerpo().path("total"))).isEqualByComparingTo("179");
        Respuesta repetido = pagar("pago-brigida", pago);
        assertThat(repetido.estado()).isEqualTo(200);
        assertThat(repetido.cuerpo().path("pagos").get(0).path("id").asText()).isEqualTo(pagoId);
        List<JsonNode> egresos = movimientosPlanilla(sesion);
        assertThat(egresos).hasSize(1);
        assertThat(egresos.get(0).path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(egresos.get(0).path("naturaleza").asText()).isEqualTo("PAGO_PERSONAL");
        assertThat(egresos.get(0).path("empleadoId").asText()).isEqualTo(brigida);
        assertThat(d(egresos.get(0).path("monto"))).isEqualByComparingTo("179");
        assertThat(cargo(brigida, "ADELANTO").path("estado").asText()).isEqualTo("DESCONTADO");
        assertThat(d(cargo(brigida, "ADELANTO").path("saldo"))).isEqualByComparingTo("0");

        // La asistencia queda cerrada y la grilla marca el día de pago
        Respuesta cerrada = marcar(brigida, w, "FALTA_INJUSTIFICADA");
        assertThat(cerrada.estado()).isEqualTo(422);
        assertThat(cerrada.codigo()).isEqualTo("ASISTENCIA_CERRADA");
        JsonNode grilla = get_("/api/v1/asistencia/grilla?desde=" + hoy() + "&hasta=" + hoy(), e.token()).cuerpo();
        for (JsonNode fila : grilla.path("empleados")) {
            if (fila.path("empleadoId").asText().equals(brigida)) {
                assertThat(fila.path("dias").get(0).path("pago").asBoolean()).isTrue();
            }
        }

        // Boleta y resumen del martes
        JsonNode boleta = get_(P + "/periodos/" + periodo + "/boleta", e.token()).cuerpo();
        assertThat(boleta.path("ruc").asText()).isEqualTo(e.ruc());
        assertThat(boleta.path("sede").asText()).isNotBlank();
        assertThat(boleta.path("empleado").path("nombres").asText()).isEqualTo("Brígida");
        assertThat(boleta.path("empleado").path("puesto").asText()).isEqualTo("Puesto Brígida");
        assertThat(boleta.path("empleado").path("regimenLaboral").asText()).isEqualTo("SIN_PLANILLA");
        assertThat(boleta.path("periodo").path("dias")).hasSize(7);
        assertThat(d(boleta.path("periodo").path("base"))).isEqualByComparingTo("220");
        JsonNode cargoBoleta = boleta.path("periodo").path("cargos").get(0);
        assertThat(d(cargoBoleta.path("descuento"))).isEqualByComparingTo("41");
        assertThat(cargoBoleta.path("fecha").asText()).isEqualTo(hoy().toString());
        assertThat(d(boleta.path("periodo").path("neto"))).isEqualByComparingTo("179");
        assertThat(boleta.path("pago").path("origen").asText()).isEqualTo("CAJA");
        JsonNode resumen = get_(P + "/resumen?fecha=" + martes, e.token()).cuerpo();
        assertThat(d(resumen.path("neto"))).isEqualByComparingTo("339");
        assertThat(d(resumen.path("pagado"))).isEqualByComparingTo("179");
        assertThat(d(resumen.path("porPagar"))).isEqualByComparingTo("160");
        assertThat(get_(P + "/empleados/" + brigida + "/pagos", e.token()).cuerpo()).hasSize(1);

        // Anulaciones: primero el pago, luego el periodo
        Respuesta conPago = post_(P + "/periodos/" + periodo + "/anulacion", e.token(), Map.of("motivo", "Error"));
        assertThat(conPago.estado()).isEqualTo(409);
        assertThat(post_(P + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of()).estado()).isEqualTo(400);
        Respuesta anulado = post_(P + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of("motivo", "Pagó dos veces"));
        assertThat(anulado.estado()).as(anulado.cuerpo().toString()).isEqualTo(200);
        assertThat(anulado.texto("estado")).isEqualTo("ANULADO");
        assertThat(periodo(periodo).path("estado").asText()).isEqualTo("CONFIRMADO");
        List<JsonNode> conReversion = movimientosPlanilla(sesion);
        assertThat(conReversion).hasSize(2);
        assertThat(conReversion.stream().filter(m -> m.path("reversion").asBoolean()).findFirst().orElseThrow()
                .path("tipo").asText()).isEqualTo("INGRESO");
        Respuesta anularPeriodo = post_(P + "/periodos/" + periodo + "/anulacion", e.token(),
                Map.of("motivo", "Se marcó mal la semana"));
        assertThat(anularPeriodo.estado()).as(anularPeriodo.cuerpo().toString()).isEqualTo(200);
        assertThat(anularPeriodo.texto("estado")).isEqualTo("ANULADO");
        assertThat(cargo(brigida, "ADELANTO").path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(cargo(brigida, "ADELANTO").path("saldo"))).isEqualByComparingTo("41");
        assertThat(marcar(brigida, w, "FALTA_INJUSTIFICADA").estado()).isEqualTo(200);
    }

    @Test
    void cargosConceptosRecalculoYPeriodoEnCurso() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String melany = porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        adelanto(sesion, melany, 10);
        String prenda = producto("PRENDA-1", 35, 5);
        assertThat(post_("/api/v1/ventas", e.token(), Map.of("empleadoId", melany,
                "lineas", List.of(Map.of("productoId", prenda, "cantidad", 1)),
                "pagos", List.of(pago("PLANILLA", 35)))).estado()).isEqualTo(201);
        marcarOk(melany, w, "COMPLETO", null, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "DESCANSO");

        JsonNode p = generar(melany);
        String id = p.path("id").asText();
        assertThat(d(p.path("base"))).isEqualByComparingTo("200");
        assertThat(p.path("sinMarcar").asInt()).isEqualTo(1);
        assertThat(p.path("diasSinMarcar").get(0).asText()).isEqualTo(w.plusDays(1).toString());
        assertThat(d(p.path("descuentoCargos"))).isEqualByComparingTo("45");
        assertThat(p.path("cargos")).hasSize(2);
        assertThat(d(p.path("neto"))).isEqualByComparingTo("155");

        Respuesta incompleta = confirmar(id, null);
        assertThat(incompleta.estado()).isEqualTo(422);
        assertThat(incompleta.codigo()).isEqualTo("ASISTENCIA_INCOMPLETA");
        assertThat(incompleta.cuerpo().toString()).contains(w.plusDays(1).toString());

        Respuesta bono = post_(P + "/periodos/" + id + "/conceptos", e.token(),
                Map.of("tipo", "BONO", "descripcion", "Inventario", "monto", 30));
        assertThat(bono.estado()).isEqualTo(201);
        assertThat(d(bono.cuerpo().path("neto"))).isEqualByComparingTo("185");
        Respuesta negativo = post_(P + "/periodos/" + id + "/conceptos", e.token(),
                Map.of("tipo", "DESCUENTO", "descripcion", "Rotura", "monto", 500));
        assertThat(negativo.codigo()).isEqualTo("NETO_NEGATIVO");

        // La asistencia cambió después del cálculo: hay que recalcular, y el bono se conserva
        marcarOk(melany, w.plusDays(1), "COMPLETO");
        assertThat(confirmar(id, null).codigo()).isEqualTo("PERIODO_DESACTUALIZADO");
        JsonNode recalculado = post_(P + "/periodos/" + id + "/recalculo", e.token(), null).cuerpo();
        assertThat(d(recalculado.path("base"))).isEqualByComparingTo("240");
        assertThat(d(recalculado.path("bonos"))).isEqualByComparingTo("30");
        assertThat(d(recalculado.path("neto"))).isEqualByComparingTo("225");

        // El encargado reduce el descuento a 20.00: el adelanto (más antiguo) se descuenta completo
        Respuesta reducido = patch_(P + "/periodos/" + id, e.token(), Map.of("descuentoCargos", 20));
        assertThat(d(reducido.cuerpo().path("neto"))).isEqualByComparingTo("250");
        assertThat(patch_(P + "/periodos/" + id, e.token(), Map.of("descuentoCargos", 46)).estado()).isEqualTo(400);
        Respuesta ok = confirmar(id, null);
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(200);
        assertThat(ok.texto("estado")).isEqualTo("CONFIRMADO");
        JsonNode adelanto = cargo(melany, "ADELANTO");
        assertThat(adelanto.path("estado").asText()).isEqualTo("DESCONTADO");
        JsonNode consumo = cargo(melany, "CONSUMO");
        assertThat(consumo.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(consumo.path("saldo"))).isEqualByComparingTo("25");
        assertThat(consumo.path("descuentos").get(0).path("periodoId").asText()).isEqualTo(id);
        assertThat(d(consumo.path("descuentos").get(0).path("monto"))).isEqualByComparingTo("10");
        // Un periodo confirmado ya no admite conceptos
        assertThat(post_(P + "/periodos/" + id + "/conceptos", e.token(),
                Map.of("tipo", "BONO", "descripcion", "Tarde", "monto", 5)).estado()).isEqualTo(409);

        // Periodo en curso: un empleado que cobra mañana
        String nuevo = porDia("Nuevo", hoy(), 40, 20, 0, hoy().plusDays(1).getDayOfWeek());
        Respuesta enCurso = post_(P + "/periodos", e.token(), Map.of("empleadoId", nuevo));
        assertThat(enCurso.estado()).isEqualTo(422);
        assertThat(enCurso.codigo()).isEqualTo("PERIODO_EN_CURSO");
    }

    @Test
    void pagosACuentaDiariosYReuso() {
        Respuesta apoyo = altaEmpleado("Leonardo", puesto("Apoyo", "DIARIA", 240), hoy(),
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", 240, "frecuenciaPago", "DIARIA"), null);
        String leo = apoyo.texto("id");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        Respuesta aCuenta = movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 100, "A cuenta", leo);
        assertThat(aCuenta.estado()).isEqualTo(201);
        String mov = aCuenta.texto("id");
        marcarOk(leo, hoy(), "COMPLETO");

        JsonNode p = generar(leo);
        String id = p.path("id").asText();
        assertThat(p.path("desde").asText()).isEqualTo(hoy().toString());
        assertThat(p.path("hasta").asText()).isEqualTo(hoy().toString());
        assertThat(d(p.path("pagosACuenta"))).isEqualByComparingTo("100");
        assertThat(p.path("pagosACuentaDetalle").get(0).path("movimientoCajaId").asText()).isEqualTo(mov);
        assertThat(d(p.path("neto"))).isEqualByComparingTo("140");
        JsonNode excluido = patch_(P + "/periodos/" + id, e.token(),
                Map.of("pagosACuentaExcluidos", List.of(mov))).cuerpo();
        assertThat(d(excluido.path("neto"))).isEqualByComparingTo("240");
        assertThat(d(patch_(P + "/periodos/" + id, e.token(), Map.of("pagosACuentaExcluidos", List.of())).cuerpo()
                .path("neto"))).isEqualByComparingTo("140");

        // Pagado: el egreso de planilla no cuenta como pago a cuenta de nadie
        assertThat(pagar(null, Map.of("periodos", List.of(id), "origen", "CAJA")).estado()).isEqualTo(201);
        assertThat(movimientosPlanilla(sesion)).hasSize(1);
        String pagoId = get_(P + "/empleados/" + leo + "/pagos", e.token()).cuerpo().get(0).path("id").asText();
        post_(P + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of("motivo", "Corrección"));
        post_(P + "/periodos/" + id + "/anulacion", e.token(), Map.of("motivo", "Corrección"));
        // Anulado el periodo, el pago a cuenta queda disponible para el que se genere de nuevo
        JsonNode otraVez = generar(leo);
        assertThat(d(otraVez.path("pagosACuenta"))).isEqualByComparingTo("100");
        assertThat(otraVez.path("pagosACuentaDetalle")).hasSize(1);
    }

    @Test
    void sueldoFijoProrrateadoYConFaltas() {
        Respuesta cajero = altaEmpleado("Cajero", puesto("Cajero", "MENSUAL", 1200), LocalDate.parse("2026-01-21"),
                null, null);
        assertThat(cajero.estado()).as(cajero.cuerpo().toString()).isEqualTo(201);
        String id = cajero.texto("id");
        JsonNode enero = generar(id);
        assertThat(enero.path("modalidad").asText()).isEqualTo("SUELDO_FIJO");
        assertThat(enero.path("desde").asText()).isEqualTo("2026-01-21");
        assertThat(enero.path("hasta").asText()).isEqualTo("2026-01-31");
        assertThat(d(enero.path("base"))).isEqualByComparingTo("440");

        marcarOk(id, LocalDate.parse("2026-02-02"), "FALTA_INJUSTIFICADA", "FALTA_JUSTIFICADA", "MEDIO_DIA",
                "DESCANSO");
        JsonNode febrero = generar(id);
        assertThat(febrero.path("desde").asText()).isEqualTo("2026-02-01");
        assertThat(febrero.path("hasta").asText()).isEqualTo("2026-02-28");
        assertThat(d(febrero.path("base"))).isEqualByComparingTo("1200");
        assertThat(d(febrero.path("descuentoFaltas"))).isEqualByComparingTo("80");
        assertThat(d(febrero.path("descuentoMedios"))).isEqualByComparingTo("20");
        assertThat(d(febrero.path("neto"))).isEqualByComparingTo("1100");
    }

    @Test
    void liquidacionesConAdelantoYCondonacion() {
        LocalDate viernes = pasado(DayOfWeek.FRIDAY);
        String leo = porDia("Leonardo", viernes.minusDays(6), 40, 20, 0, DayOfWeek.FRIDAY);
        marcarOk(leo, viernes.minusDays(6), "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "DESCANSO",
                "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        String primero = generar(leo).path("id").asText();
        assertThat(confirmar(primero, null).texto("estado")).isEqualTo("CONFIRMADO");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        adelanto(sesion, leo, 50);

        Respuesta activo = post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", leo));
        assertThat(activo.estado()).isEqualTo(422);
        assertThat(activo.codigo()).isEqualTo("EMPLEADO_NO_CESADO");
        Respuesta cese = post_("/api/v1/personal/empleados/" + leo + "/cese", e.token(),
                Map.of("fecha", viernes.plusDays(3).toString(), "motivo", "Renuncia"));
        assertThat(cese.estado()).isEqualTo(200);
        assertThat(cese.cuerpo().path("liquidacionPendiente").asBoolean()).isTrue();
        assertThat(d(cese.cuerpo().path("cargosPendientes"))).isEqualByComparingTo("50");
        assertThat(get_(P + "/por-hacer", e.token()).cuerpo().findValuesAsText("tipo")).contains("LIQUIDACION");

        Respuesta liq = post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", leo));
        assertThat(liq.estado()).as(liq.cuerpo().toString()).isEqualTo(201);
        assertThat(liq.texto("tipo")).isEqualTo("LIQUIDACION");
        assertThat(liq.texto("desde")).isEqualTo(viernes.plusDays(1).toString());
        assertThat(liq.texto("hasta")).isEqualTo(viernes.plusDays(3).toString());
        assertThat(liq.decimal("base")).isEqualByComparingTo("120");
        assertThat(liq.decimal("descuentoCargos")).isEqualByComparingTo("50");
        assertThat(liq.decimal("neto")).isEqualByComparingTo("70");
        assertThat(post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", leo)).estado()).isEqualTo(409);

        // Personal de apoyo al terminar, con cargos mayores que su pago
        Respuesta apoyo = altaEmpleado("Ángel", puesto("Apoyo", "DIARIA", 35), hoy().minusDays(4),
                Map.of("tipoEmpleado", "EVENTUAL", "modalidad", "POR_DIA", "tarifaCompleto", 35,
                        "frecuenciaPago", "AL_TERMINO"), null);
        String angel = apoyo.texto("id");
        marcarOk(angel, hoy().minusDays(4), "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        adelanto(sesion, angel, 200);
        assertThat(post_(P + "/periodos", e.token(), Map.of("empleadoId", angel)).codigo()).isEqualTo("PAGO_AL_TERMINO");
        post_("/api/v1/personal/empleados/" + angel + "/cese", e.token(),
                Map.of("fecha", hoy().minusDays(1).toString(), "motivo", "Terminó la campaña"));
        Respuesta la = post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", angel));
        assertThat(la.decimal("base")).isEqualByComparingTo("140");
        assertThat(la.decimal("descuentoCargos")).isEqualByComparingTo("140");
        assertThat(la.decimal("cargosNoCubiertos")).isEqualByComparingTo("60");
        assertThat(la.decimal("neto")).isEqualByComparingTo("0");
        String idLa = la.texto("id");
        assertThat(confirmar(idLa, null).estado()).isEqualTo(400);
        Respuesta condonada = confirmar(idLa, Map.of("condonarNoCubierto", true, "motivoCondonacion", "Acuerdo"));
        assertThat(condonada.estado()).as(condonada.cuerpo().toString()).isEqualTo(200);
        assertThat(condonada.texto("estado")).isEqualTo("PAGADO");
        assertThat(cargo(angel, "ADELANTO").path("estado").asText()).isEqualTo("CONDONADO");
        assertThat(d(cargo(angel, "ADELANTO").path("saldo"))).isEqualByComparingTo("60");
        // Anular la liquidación revierte la condonación y el descuento
        assertThat(post_(P + "/periodos/" + idLa + "/anulacion", e.token(), Map.of("motivo", "Revisión")).estado())
                .isEqualTo(200);
        assertThat(cargo(angel, "ADELANTO").path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(cargo(angel, "ADELANTO").path("saldo"))).isEqualByComparingTo("200");
    }

    @Test
    void pagosDesdeElFondoExternosYCajaNoDisponible() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String[] periodos = new String[3];
        for (int i = 0; i < 3; i++) {
            String emp = porDia("Vendedor" + i, w, 40, 20, 0, DayOfWeek.TUESDAY);
            marcarOk(emp, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
            periodos[i] = generar(emp).path("id").asText();
        }
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 600, "motivo", "Aporte")).estado()).isEqualTo(201);

        Respuesta fondo = pagar("fondo-1", Map.of("periodos", List.of(periodos[0], periodos[1]), "origen", "FONDO"));
        assertThat(fondo.estado()).as(fondo.cuerpo().toString()).isEqualTo(201);
        assertThat(fondo.cuerpo().path("pagos")).hasSize(2);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("40");
        Respuesta insuficiente = pagar(null, Map.of("periodos", List.of(periodos[2]), "origen", "FONDO"));
        assertThat(insuficiente.estado()).isEqualTo(422);
        assertThat(insuficiente.codigo()).isEqualTo("SALDO_INSUFICIENTE");
        assertThat(periodo(periodos[2]).path("estado").asText()).isEqualTo("BORRADOR");

        Respuesta sinSesion = pagar(null, Map.of("periodos", List.of(periodos[2]), "origen", "CAJA"));
        assertThat(sinSesion.codigo()).isEqualTo("CAJA_NO_ABIERTA");
        assertThat(pagar(null, Map.of("periodos", List.of(periodos[2]), "origen", "EXTERNO")).estado()).isEqualTo(400);

        Map<String, Object> externo = new HashMap<>(Map.of("periodos", List.of(periodos[2]), "origen", "EXTERNO",
                "medio", "Transferencia BCP", "numeroOperacion", "123456"));
        Respuesta transferencia = pagar(null, externo);
        assertThat(transferencia.estado()).as(transferencia.cuerpo().toString()).isEqualTo(201);
        JsonNode pe = transferencia.cuerpo().path("pagos").get(0);
        assertThat(pe.path("medio").asText()).isEqualTo("Transferencia BCP");
        assertThat(pe.path("numeroOperacion").asText()).isEqualTo("123456");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("40");

        // Anular un pago del fondo devuelve el dinero al saldo general
        String pagoFondo = fondo.cuerpo().path("pagos").get(0).path("id").asText();
        assertThat(post_(P + "/pagos/" + pagoFondo + "/anulacion", e.token(), Map.of("motivo", "Error")).estado())
                .isEqualTo(200);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("320");

        // Sin el módulo de caja, solo se paga por medio externo
        post_(P + "/pagos/" + pe.path("id").asText() + "/anulacion", e.token(), Map.of("motivo", "Error"));
        assertThat(patch_("/api/v1/modulos/CAJA", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        Respuesta sinCaja = pagar(null, Map.of("periodos", List.of(periodos[2]), "origen", "FONDO"));
        assertThat(sinCaja.estado()).isEqualTo(422);
        assertThat(sinCaja.codigo()).isEqualTo("CAJA_NO_DISPONIBLE");
    }

    @Test
    void accesoPorModuloPermisoYEmpresa() {
        String emp = porDia("Vendedor", pasado(DayOfWeek.WEDNESDAY), 40, 20, 0, DayOfWeek.TUESDAY);
        String periodo = generar(emp).path("id").asText();

        String gestor = usuario("Gestor", Set.of("PLANILLA:VER", "PLANILLA:GESTIONAR"));
        assertThat(get_(P + "/periodos/" + periodo, gestor).estado()).isEqualTo(200);
        assertThat(post_(P + "/pagos", gestor, Map.of("periodos", List.of(periodo), "origen", "EXTERNO",
                "medio", "Yape")).estado()).isEqualTo(403);

        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_(P + "/periodos/" + periodo, otra.token()).estado()).isEqualTo(404);

        assertThat(patch_("/api/v1/modulos/PLANILLA", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        assertThat(get_(P + "/por-hacer", e.token()).estado()).isEqualTo(403);
        // La asistencia sigue disponible con el módulo de personal
        assertThat(get_("/api/v1/asistencia/alertas", e.token()).estado()).isEqualTo(200);
    }

    @Test
    void aumentoDeTarifaAMitadDeSemana() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String brigida = porDia("Brígida", w, 40, 20, 6, DayOfWeek.TUESDAY);
        assertThat(put_("/api/v1/personal/empleados/" + brigida + "/condiciones-pago", e.token(),
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", 45, "tarifaMedio", 22.5, "tarifaHoraExtra", 6,
                        "vigenteDesde", w.plusDays(5).toString())).estado()).isEqualTo(200);
        marcarOk(brigida, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        JsonNode p = generar(brigida);
        assertThat(d(p.path("base"))).isEqualByComparingTo("290");
        assertThat(d(p.path("dias").get(4).path("tarifa"))).isEqualByComparingTo("40");
        assertThat(d(p.path("dias").get(5).path("tarifa"))).isEqualByComparingTo("45");
    }

    @Test
    void cargosMayoresQueElPagoYCargosCambiados() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String brigida = porDia("Brígida", w, 40, 20, 6, DayOfWeek.TUESDAY);
        adelanto(sesion, brigida, 300);
        marcarOk(brigida, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "MEDIO_DIA", "DESCANSO");
        JsonNode p = generar(brigida);
        assertThat(d(p.path("descuentoCargos"))).isEqualByComparingTo("220");
        assertThat(d(p.path("neto"))).isEqualByComparingTo("0");
        Respuesta ok = confirmar(p.path("id").asText(), null);
        assertThat(ok.texto("estado")).isEqualTo("PAGADO");
        assertThat(ok.cuerpo().path("pagos")).isEmpty();
        assertThat(cargo(brigida, "ADELANTO").path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(cargo(brigida, "ADELANTO").path("saldo"))).isEqualByComparingTo("80");

        // El consumo que el periodo iba a descontar se anuló con su venta: hay que recalcular
        String melany = porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY);
        String prenda = producto("PRENDA-1", 35, 5);
        Respuesta venta = post_("/api/v1/ventas", e.token(), Map.of("empleadoId", melany,
                "lineas", List.of(Map.of("productoId", prenda, "cantidad", 1)), "pagos", List.of(pago("PLANILLA", 35))));
        marcarOk(melany, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "DESCANSO");
        String pm = generar(melany).path("id").asText();
        assertThat(post_("/api/v1/ventas/" + venta.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Devolución")).estado()).isEqualTo(200);
        Respuesta cambiados = confirmar(pm, null);
        assertThat(cambiados.estado()).isEqualTo(422);
        assertThat(cambiados.codigo()).isEqualTo("PERIODO_DESACTUALIZADO");
        assertThat(d(post_(P + "/periodos/" + pm + "/recalculo", e.token(), null).cuerpo().path("neto")))
                .isEqualByComparingTo("240");
    }
}
