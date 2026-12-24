package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.caja.PruebaCaja;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;

/** Tareas 1.1 y 1.2: catálogo de la planilla y migración de una empresa existente. */
class PlanillaMigracionTest extends PruebaCaja {

    @Autowired
    MigradorEmpresas migrador;

    private JsonNode item(String lista, String codigo) {
        for (JsonNode i : get_("/api/v1/listas/" + lista + "?incluirInactivos=true", e.token()).cuerpo()) {
            if (i.path("codigo").asText().equals(codigo)) return i;
        }
        return null;
    }

    private List<String> permisos() {
        return mapper.convertValue(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"),
                mapper.getTypeFactory().constructCollectionType(List.class, String.class));
    }

    @Test
    void empresaNuevaTienePlanillaConSusPermisosListasYParametros() {
        assertThat(get_("/api/v1/modulos/disponibles", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("PLANILLA", "PERSONAL");
        assertThat(permisos()).contains("PLANILLA:VER", "PLANILLA:GESTIONAR", "PLANILLA:PAGAR", "PERSONAL:ASISTENCIA");
        assertThat(item("MEDIO_PAGO", "PLANILLA").path("atributos").path("planilla").asBoolean()).isTrue();
        JsonNode categoria = item("CATEGORIA_EGRESO_CAJA", "PAGO_PLANILLA");
        assertThat(categoria.path("atributos").path("naturaleza").asText()).isEqualTo("PAGO_PERSONAL");
        assertThat(categoria.path("atributos").path("sistema").asBoolean()).isTrue();
        // La categoría de sistema no se usa a mano en la caja
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        assertThat(movimiento(e.token(), sesion, "EGRESO", "PAGO_PLANILLA", 10, "Pago", null).estado()).isEqualTo(400);
    }

    @Test
    void empresaExistenteConservaAdelantosYRecibeCondicionesDesdeElPuesto() {
        String diaria = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Vendedora",
                "tipoRemuneracion", "DIARIA", "montoBase", 50, "vigenteDesde", "2026-01-01")).texto("id");
        String mensual = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Cajero",
                "tipoRemuneracion", "MENSUAL", "montoBase", 1200, "vigenteDesde", "2026-01-01")).texto("id");
        // Ingresó un miércoles: cobra los martes
        String angel = post_("/api/v1/personal/empleados", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "41000001", "nombres", "Ángel", "apellidos", "Ríos", "puestoId", diaria,
                "fechaIngreso", "2026-03-04")).texto("id");
        String cajero = post_("/api/v1/personal/empleados", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "41000002", "nombres", "Luis", "apellidos", "Paz", "puestoId", mensual,
                "fechaIngreso", "2026-03-01")).texto("id");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 200);
        assertThat(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 30, "Adelanto", angel).estado())
                .isEqualTo(201);

        String base = baseDe(e.id());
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
        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);

        JsonNode cargos = get_("/api/v1/personal/empleados/" + angel + "/cargos", e.token()).cuerpo();
        assertThat(cargos.path("cargos")).hasSize(1);
        assertThat(cargos.path("cargos").get(0).path("tipo").asText()).isEqualTo("ADELANTO");
        assertThat(cargos.path("cargos").get(0).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(cargos.path("totalPendiente"))).isEqualByComparingTo("30");

        JsonNode c = get_("/api/v1/personal/empleados/" + angel + "/condiciones-pago", e.token()).cuerpo();
        assertThat(c.path("frecuenciaPago").asText()).isEqualTo("SEMANAL");
        assertThat(c.path("diaPago").asInt()).isEqualTo(2);
        assertThat(c.path("vigente").path("modalidad").asText()).isEqualTo("POR_DIA");
        assertThat(d(c.path("vigente").path("tarifaCompleto"))).isEqualByComparingTo("50");
        assertThat(d(c.path("vigente").path("tarifaMedio"))).isEqualByComparingTo("25");
        // Los empleados existentes se pagan desde la migración, no desde su ingreso
        assertThat(c.path("inicioPagos").asText()).isEqualTo(pe.gestion.compartido.tiempo.Fechas.hoy().toString());

        JsonNode cc = get_("/api/v1/personal/empleados/" + cajero + "/condiciones-pago", e.token()).cuerpo();
        assertThat(cc.path("frecuenciaPago").asText()).isEqualTo("MENSUAL");
        assertThat(cc.path("vigente").path("modalidad").asText()).isEqualTo("SUELDO_FIJO");
        assertThat(d(cc.path("vigente").path("sueldo"))).isEqualByComparingTo("1200");
        assertThat(item("MEDIO_PAGO", "PLANILLA")).isNotNull();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "PAGO_PLANILLA")).isNotNull();
        assertThat(permisos()).contains("PERSONAL:ASISTENCIA");
    }
}
