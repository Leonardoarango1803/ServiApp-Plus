package pe.gestion.notificaciones;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.PruebaGastosAlquileres;

/** Utilidades de las pruebas de notificaciones y tributos. */
public abstract class PruebaNotificaciones extends PruebaGastosAlquileres {

    protected static final String CRONOGRAMA = "/api/v1/plataforma/cronograma-tributario";
    protected static final String TRIBUTOS = "/api/v1/tributos";
    protected static final String AVISOS = "/api/v1/avisos";

    /**
     * Las fechas especiales de la plataforma sin campaña avisan según el día en que corre la prueba (por ejemplo,
     * Navidad en diciembre); se ocultan para que los conteos de avisos no dependan de la fecha.
     */
    @org.junit.jupiter.api.BeforeEach
    void ocultarFechasDePlataforma() {
        sql(baseDe(e.id()), "UPDATE fecha_especial SET oculta = TRUE WHERE origen = 'PLATAFORMA'");
    }

    protected List<JsonNode> modulos() {
        return lista(exigir(get_("/api/v1/modulos", e.token()), 200));
    }

    /** Fechas de un período: el dígito d vence en base + d días y los buenos contribuyentes en base + 10. */
    protected static Map<String, Object> fechas(LocalDate base) {
        Map<String, Object> f = new LinkedHashMap<>();
        for (int d = 0; d <= 9; d++) {
            f.put(String.valueOf(d), base.plusDays(d).toString());
        }
        f.put("BC", base.plusDays(10).toString());
        return f;
    }

    protected Respuesta registrarPeriodo(String tipo, String periodo, Map<String, Object> fechas) {
        return put_(CRONOGRAMA + "/" + tipo + "/periodos/" + periodo, tokenOperador(), Map.of("fechas", fechas));
    }

    protected Respuesta importarCronograma(String csv) {
        return ejecutar(post(CRONOGRAMA + "/importacion").contentType("text/csv").content(csv), tokenOperador(), null);
    }

    // ---------- Cronograma con fechas relativas ----------

    /** Base del cronograma de prueba: el período M vence el 12 del mes siguiente más el dígito (BC: más 10). */
    protected static LocalDate baseMensual(YearMonth periodo) {
        return periodo.plusMonths(1).atDay(12);
    }

    protected static LocalDate baseAnual(int anio) {
        return LocalDate.of(anio + 1, 3, 20);
    }

    /** Vencimiento esperado en el cronograma de prueba para una empresa según su RUC o si es buen contribuyente. */
    protected static LocalDate vencimiento(LocalDate base, String ruc, boolean bc) {
        return base.plusDays(bc ? 10 : Character.getNumericValue(ruc.charAt(ruc.length() - 1)));
    }

    /** Carga con la fórmula de prueba los períodos MENSUALES del rango y los ANUALES indicados (idempotente). */
    protected void cronograma(YearMonth desde, YearMonth hasta, int... anios) {
        StringBuilder csv = new StringBuilder();
        for (YearMonth m = desde; !m.isAfter(hasta); m = m.plusMonths(1)) {
            csv.append(fila("MENSUAL", m.toString(), baseMensual(m)));
        }
        for (int a : anios) {
            csv.append(fila("ANUAL", String.valueOf(a), baseAnual(a)));
        }
        exigir(importarCronograma(csv.toString()), 200);
    }

    protected static String fila(String tipo, String periodo, LocalDate base) {
        StringBuilder s = new StringBuilder(tipo + "," + periodo);
        for (int d = 0; d <= 10; d++) {
            s.append(',').append(base.plusDays(d));
        }
        return s.append('\n').toString();
    }

    protected static YearMonth periodo(int desplazamiento) {
        return YearMonth.from(Fechas.hoy()).plusMonths(desplazamiento);
    }

    // ---------- Tributos ----------

    protected Respuesta perfil(String token, String regimen, YearMonth desde, Boolean bc, Boolean plame) {
        Map<String, Object> d = new LinkedHashMap<>();
        if (regimen != null) d.put("regimen", regimen);
        if (desde != null) d.put("desde", desde.toString());
        if (bc != null) d.put("buenContribuyente", bc);
        if (plame != null) d.put("plame", plame);
        return put_(TRIBUTOS + "/perfil", token, d);
    }

    protected List<JsonNode> calendario(String token, String filtros) {
        return lista(exigir(get_(TRIBUTOS + "/calendario" + (filtros == null ? "" : "?" + filtros), token), 200)
                .path("obligaciones"));
    }

    protected JsonNode obligacion(String token, String obligacion, YearMonth periodo) {
        return calendario(token, "obligacion=" + obligacion).stream()
                .filter(o -> o.path("periodo").asText().equals(periodo.toString())).findFirst().orElseThrow();
    }

    protected Respuesta marcar(String token, String obligacion, String periodo, LocalDate fecha, String orden) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("obligacion", obligacion);
        d.put("periodo", periodo);
        d.put("fecha", fecha.toString());
        if (orden != null) d.put("numeroOrden", orden);
        return post_(TRIBUTOS + "/declaraciones", token, d);
    }

    /** Registra y aprovisiona una empresa con RUC 10 (persona natural). */
    protected EmpresaPrueba empresaRuc10() {
        String ruc = "10" + nuevoRuc().substring(2);
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(ruc, "GENERAL", correo));
        if (r.estado() != 202) {
            throw new IllegalStateException("Registro fallido: " + r.cuerpo());
        }
        UUID id = UUID.fromString(r.texto("empresaId"));
        aprovisionador.procesarPendientes();
        return new EmpresaPrueba(id, ruc, correo, tokenEmpresa(correo, CLAVE, id));
    }
}
