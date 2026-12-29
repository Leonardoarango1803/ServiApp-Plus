package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.caja.PruebaCaja;
import pe.gestion.compartido.tiempo.Fechas;

/** Utilidades para las pruebas de asistencia, consumos y planilla. */
public abstract class PruebaPlanilla extends PruebaCaja {

    private int dni = 50000000;

    protected static LocalDate hoy() {
        return Fechas.hoy();
    }

    /** El día de la semana indicado, dos semanas antes del último que pasó (siempre en el pasado). */
    protected static LocalDate pasado(DayOfWeek dia) {
        return hoy().with(TemporalAdjusters.previous(dia)).minusWeeks(2);
    }

    protected String puesto(String nombre, String tipo, Object monto) {
        Respuesta r = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", nombre, "tipoRemuneracion", tipo,
                "montoBase", monto, "vigenteDesde", "2025-01-01"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    protected Respuesta altaEmpleado(String nombres, String puesto, LocalDate ingreso, Map<String, Object> condiciones,
                                     Map<String, Object> extra) {
        Map<String, Object> s = new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", String.valueOf(++dni),
                "nombres", nombres, "apellidos", "Prueba", "puestoId", puesto, "fechaIngreso", ingreso.toString()));
        if (condiciones != null) s.put("condicionesPago", condiciones);
        if (extra != null) s.putAll(extra);
        return post_("/api/v1/personal/empleados", e.token(), s);
    }

    /** Empleado por día con tarifas propias, frecuencia SEMANAL y el día de pago indicado. */
    protected String porDia(String nombres, LocalDate ingreso, Object completo, Object medio, Object horaExtra,
                            DayOfWeek diaPago) {
        Map<String, Object> c = new HashMap<>(Map.of("modalidad", "POR_DIA", "tarifaCompleto", completo,
                "tarifaMedio", medio, "tarifaHoraExtra", horaExtra));
        if (diaPago != null) {
            c.put("frecuenciaPago", "SEMANAL");
            c.put("diaPago", diaPago.getValue());
        }
        Respuesta r = altaEmpleado(nombres, puesto("Puesto " + nombres, "DIARIA", completo), ingreso, c, null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    protected Respuesta marcar(String empleado, LocalDate fecha, String marca) {
        return marcar(empleado, fecha, Map.of("marca", marca));
    }

    protected Respuesta marcar(String empleado, LocalDate fecha, Map<String, Object> datos) {
        return put_("/api/v1/asistencia/empleados/" + empleado + "/dias/" + fecha, e.token(), datos);
    }

    protected void marcarOk(String empleado, LocalDate desde, String... marcas) {
        for (int i = 0; i < marcas.length; i++) {
            if (marcas[i] == null) continue;
            Respuesta r = marcar(empleado, desde.plusDays(i), marcas[i]);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        }
    }

    /** Paga con {@code Idempotency-Key}; sin clave si es nula. */
    protected Respuesta pagarPlanilla(String clave, List<String> periodos, String origen) {
        var peticion = MockMvcRequestBuilders.post("/api/v1/planillas/pagos");
        if (clave != null) peticion.header("Idempotency-Key", clave);
        Map<String, Object> datos = new HashMap<>(Map.of("periodos", periodos, "origen", origen));
        if ("EXTERNO".equals(origen)) datos.put("medio", "Yape");
        return ejecutar(peticion, e.token(), datos);
    }

    protected JsonNode cargos(String empleado) {
        return get_("/api/v1/personal/empleados/" + empleado + "/cargos", e.token()).cuerpo();
    }
}
