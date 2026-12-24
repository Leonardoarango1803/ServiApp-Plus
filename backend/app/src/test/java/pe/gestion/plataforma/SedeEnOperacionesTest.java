package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Las operaciones que registran datos en una sede: 409 SEDE_INACTIVA en una sede cerrada y 403 SEDE_NO_PERMITIDA en
 * una sede que el usuario no tiene asignada (tarea 3.1, una operación por módulo).
 */
class SedeEnOperacionesTest extends PruebaIntegracion {

    /** Una operación de un módulo: método, ruta y cuerpo para la sede indicada. */
    record Operacion(String modulo, String metodo, Function<String, String> url,
                     Function<String, Map<String, Object>> cuerpo) {}

    private static Map<String, Object> mapa(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static Operacion post(String modulo, String url, Function<String, Map<String, Object>> cuerpo) {
        return new Operacion(modulo, "POST", s -> url, cuerpo);
    }

    private List<Operacion> operaciones(String puesto) {
        String hoy = Fechas.hoy().toString();
        String mes = java.time.YearMonth.from(Fechas.hoy()).toString();
        return List.of(
                post("caja", "/api/v1/cajas", s -> mapa("sedeId", s, "codigo", "C-X", "nombre", "Caja X")),
                post("fondo", "/api/v1/fondo-guardado/apartados", s -> mapa("sedeId", s, "nombre", "Ahorro")),
                new Operacion("ventas", "PUT", s -> "/api/v1/ventas/configuracion",
                        s -> mapa("sedeId", s, "modo", "DETALLADO")),
                new Operacion("pedidos", "POST", s -> "/api/v1/compras/listas/" + s + "/lineas",
                        s -> mapa("descripcion", "Arroz")),
                post("recepciones", "/api/v1/compras/recepciones", s -> mapa("sedeId", s, "origen", "ENCOMIENDA",
                        "agencia", "Shalom", "lugarEntrega", "TERMINAL")),
                post("personal", "/api/v1/personal/empleados", s -> mapa("sedeId", s, "tipoDocumento", "DNI",
                        "numeroDocumento", "45678912", "nombres", "Ana", "apellidos", "Prueba", "puestoId", puesto,
                        "fechaIngreso", "2026-01-01")),
                post("asistencia", "/api/v1/asistencia/propuesta", s -> mapa("sedeId", s, "desde", hoy, "hasta", hoy)),
                post("planilla", "/api/v1/planillas/periodos", s -> mapa("sedeId", s, "fecha", hoy)),
                post("cuentas", "/api/v1/cuentas-dinero", s -> mapa("sedeId", s, "nombre", "Banco X", "tipo", "BANCO",
                        "entidad", "BCP")),
                post("prestamos", "/api/v1/prestamos", s -> mapa("sedeId", s, "direccion", "RECIBIDO",
                        "contraparte", "Lucy", "telefono", "987654321", "fechaDesembolso", hoy, "capital", 500,
                        "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 10, "destino", "EXTERNO",
                        "medio", "Efectivo")),
                post("gastos fijos", "/api/v1/gastos-fijos", s -> mapa("sedeId", s, "nombre", "Luz",
                        "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15, "mesInicio", mes,
                        "forma", "RECIBO")),
                post("alquileres", "/api/v1/alquileres", s -> mapa("sedeId", s, "direccion", "PAGADO",
                        "contraparte", "Inmobiliaria", "espacio", "Local", "inicio", hoy, "diaPago", 1, "renta", 900)),
                new Operacion("parametros", "PUT", s -> "/api/v1/parametros/PLAZO_CREDITO_DIAS",
                        s -> mapa("sedeId", s, "valor", "15")));
    }

    private Respuesta ejecutar(Operacion o, String token, String sede) {
        String url = o.url().apply(sede);
        Map<String, Object> cuerpo = o.cuerpo().apply(sede);
        return "PUT".equals(o.metodo()) ? put_(url, token, cuerpo) : post_(url, token, cuerpo);
    }

    @Test
    void sedeInactivaYSedeAjenaEnCadaModulo() {
        EmpresaPrueba e = nuevaEmpresa();
        String miraflores = post_("/api/v1/sedes", e.token(), Map.of("codigo", "MIRAFLORES", "nombre", "Miraflores"))
                .texto("id");
        String surco = post_("/api/v1/sedes", e.token(), Map.of("codigo", "SURCO", "nombre", "Surco")).texto("id");
        assertThat(patch_("/api/v1/sedes/" + surco + "/estado", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(200);
        String puesto = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Vendedor",
                "tipoRemuneracion", "SEMANAL", "montoBase", 300, "vigenteDesde", "2026-01-01")).texto("id");

        // Un usuario con todos los permisos del administrador salvo el de todas las sedes; queda en la principal.
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Encargado", "permisos", permisos)).texto("id");
        String correo = "encargado" + e.ruc() + "@empresa.test";
        assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado",
                "claveTemporal", CLAVE, "roles", Set.of(rol))).estado()).isEqualTo(201);
        String encargado = tokenEmpresa(correo, CLAVE, e.id());

        List<String> fallas = new ArrayList<>();
        for (Operacion o : operaciones(puesto)) {
            Respuesta cerrada = ejecutar(o, e.token(), surco);
            if (cerrada.estado() != 409 || !"SEDE_INACTIVA".equals(cerrada.codigo())) {
                fallas.add(o.modulo() + " en sede inactiva: " + cerrada.estado() + " " + cerrada.cuerpo());
            }
            Respuesta ajena = ejecutar(o, encargado, miraflores);
            if (ajena.estado() != 403 || !"SEDE_NO_PERMITIDA".equals(ajena.codigo())) {
                fallas.add(o.modulo() + " en sede ajena: " + ajena.estado() + " " + ajena.cuerpo());
            }
        }
        assertThat(fallas).isEmpty();

        // La caja de una sede ajena tampoco abre sesión.
        String caja = post_("/api/v1/cajas", e.token(), Map.of("sedeId", miraflores, "codigo", "C-MIR",
                "nombre", "Caja Miraflores")).texto("id");
        Respuesta sesion = post_("/api/v1/cajas/sesiones", encargado, Map.of("cajaId", caja, "fondoInicial", 0));
        assertThat(sesion.estado()).isEqualTo(403);
        assertThat(sesion.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    private static List<String> ids(JsonNode lista) {
        List<String> r = new ArrayList<>();
        lista.forEach(n -> r.add(n.path("id").asText()));
        return r;
    }
}
