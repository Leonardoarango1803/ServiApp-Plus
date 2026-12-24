package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import pe.gestion.soporte.PruebaIntegracion;

/** Ayudas comunes de las pruebas del cambio backoffice-plataforma. */
abstract class PruebaBackoffice extends PruebaIntegracion {

    record OperadorPrueba(UUID id, String correo, String token) {}

    protected static final String HOY = LocalDate.now().toString();

    /** Crea un operador con el rol indicado y devuelve su token. */
    protected OperadorPrueba operador(String rol) {
        String correo = rol.toLowerCase() + UUID.randomUUID().toString().substring(0, 8) + "@plataforma.test";
        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", correo,
                "nombre", "Operador " + rol, "rol", rol, "clave", CLAVE));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return new OperadorPrueba(r.id(), correo, login(correo, CLAVE).texto("tokenAcceso"));
    }

    /** Registra por la plataforma una empresa con el plan indicado y la aprovisiona. */
    protected EmpresaPrueba empresaConPlan(String plan) {
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of(
                "empresa", solicitudRegistro(ruc, "GENERAL", correo), "plan", plan, "prioritaria", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        aprovisionador.procesarPendientes();
        return new EmpresaPrueba(r.id(), ruc, correo, tokenEmpresa(correo, CLAVE, r.id()));
    }

    protected Respuesta pagar(UUID empresa, String token, String plan, Object monto, String ciclo, String observacion) {
        Map<String, Object> cuerpo = new HashMap<>(Map.of("fecha", HOY, "monto", monto, "medio", "YAPE", "plan", plan));
        if (ciclo != null) cuerpo.put("ciclo", ciclo);
        if (observacion != null) cuerpo.put("observacion", observacion);
        return post_("/api/v1/plataforma/empresas/" + empresa + "/pagos", token, cuerpo);
    }

    protected Respuesta pagar(UUID empresa, String plan, Object monto) {
        Respuesta r = pagar(empresa, tokenOperador(), plan, monto, null, null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r;
    }

    protected int vencimientos() {
        return post_("/api/v1/plataforma/vencimientos/ejecucion", tokenOperador(), null).cuerpo().path("vencidas").asInt();
    }

    protected Respuesta ficha(UUID empresa) {
        return get_("/api/v1/plataforma/empresas/" + empresa, tokenOperador());
    }

    protected String estado(UUID empresa) {
        return ficha(empresa).texto("estado");
    }

    /** Crea un plan pagado propio de la prueba (para no tocar los planes que usan otras pruebas). */
    protected String planPropio(BigDecimal precio, BigDecimal precioAnual, Map<String, Integer> limites) {
        String codigo = "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        Map<String, Object> cuerpo = new HashMap<>(Map.of("codigo", codigo, "nombre", "Plan " + codigo,
                "precio", precio, "esPrueba", false,
                "modulos", java.util.Set.of("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS"),
                "limites", limites));
        if (precioAnual != null) cuerpo.put("precioAnual", precioAnual);
        Respuesta r = post_("/api/v1/plataforma/planes", tokenOperador(), cuerpo);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return codigo;
    }

    protected String crearProducto(String token, String codigo) {
        Respuesta r = post_("/api/v1/productos", token, Map.of("codigo", codigo, "nombre", "Producto " + codigo,
                "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }
}
