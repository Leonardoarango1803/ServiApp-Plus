package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PruebaPrecios;

/**
 * Gestión multi-sede de punta a punta (tarea 8.1) con dos locales: la cajera vende en su sede sin indicarla, el
 * supervisor no ve la otra sede, la central despacha un traslado que la sucursal recibe con daños, el precio de la
 * sucursal se aplica en la venta, el aviso de cobro aparece solo en su sede y el dueño ve el comparativo.
 */
class MultiSedeExtremoAExtremoTest extends PruebaPrecios {

    private String usuario(String nombre, String sedeId) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos)), 201)
                .path("id").asText();
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedeId),
                "sedePorDefectoId", sedeId)), 200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private String cliente(String nombre, String dni) {
        return exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento", dni,
                "nombre", nombre, "limiteCredito", 1000)), 201).path("id").asText();
    }

    private String aCredito(String token, String clienteId, String producto, Object monto) {
        String venta = exigir(post_(VENTAS, token, Map.of("clienteId", clienteId, "lineas",
                List.of(linea(producto, 1)), "pagos", List.of(pago("A_CUENTA", monto)))), 201).path("id").asText();
        sql(baseDe(e.id()), "UPDATE cuenta_cobrar SET vencimiento = current_date - 1 WHERE venta_id = '" + venta + "'");
        return venta;
    }

    private Set<String> contrapartes(String token) {
        Set<String> r = new HashSet<>();
        exigir(get_("/api/v1/avisos?fuente=CUENTA_POR_COBRAR", token), 200).path("avisos")
                .forEach(a -> r.add(a.path("contraparte").asText()));
        return r;
    }

    @Test
    void dosLocales() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String centro = sede;
        String miraflores = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "MIRAFLORES",
                "nombre", "Miraflores")), 201).path("id").asText();
        exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-MIR", "nombre", "Tienda Miraflores",
                "tipo", "TIENDA", "sedeId", miraflores)), 201);
        String cajera = usuario("Cajera", miraflores);
        String supervisor = usuario("Supervisor", centro);
        String martillo = producto("MART-01", 20, 28, null, 50);
        exigir(put_("/api/v1/productos/" + martillo + "/precios-sede/" + miraflores, e.token(),
                Map.of("precio", 32, "motivo", "Precio de la sucursal")), 200);

        // La central despacha 10 y la sucursal recibe 9: una llegó rota.
        JsonNode t = exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tienda,
                "sedeDestinoId", miraflores, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 10)))), 201);
        assertThat(get_("/api/v1/inventario/traslados?estado=EN_TRANSITO", cajera).cuerpo()).hasSize(1);
        JsonNode recibido = exigir(post_("/api/v1/inventario/traslados/" + t.path("id").asText() + "/recepcion",
                cajera, Map.of("lineas", List.of(Map.of("lineaId", t.path("lineas").get(0).path("id").asText(),
                        "cantidadRecibida", 9, "motivoDiferencia", "DANADO")))), 200);
        assertThat(recibido.path("estado").asText()).isEqualTo("RECIBIDO_CON_DIFERENCIAS");

        // La cajera vende sin indicar sede: queda en MIRAFLORES y al precio de la sucursal.
        Map<String, Object> venta = new HashMap<>(venta(List.of(linea(martillo, 1)), null, 32));
        JsonNode vendida = exigir(post_(VENTAS, cajera, venta), 201);
        assertThat(vendida.path("sedeId").asText()).isEqualTo(miraflores);
        assertThat(vendida.path("total").decimalValue()).isEqualByComparingTo("32");

        // Cobros vencidos en cada local: cada uno ve solo el suyo.
        aCredito(cajera, cliente("Cliente Miraflores", "41000001"), martillo, 32);
        aCredito(e.token(), cliente("Cliente Centro", "41000002"), martillo, 28);
        assertThat(contrapartes(cajera)).containsExactly("Cliente Miraflores");
        assertThat(contrapartes(supervisor)).containsExactly("Cliente Centro");
        assertThat(contrapartes(e.token())).containsExactlyInAnyOrder("Cliente Miraflores", "Cliente Centro");

        // El supervisor no ve la otra sede.
        Respuesta ajena = get_(VENTAS + "/resumen?sedeId=" + miraflores, supervisor);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        assertThat(exigir(get_(VENTAS + "/resumen", supervisor), 200).path("total").decimalValue())
                .isEqualByComparingTo("28");

        // El dueño compara los dos locales.
        String hoy = Fechas.hoy().toString();
        JsonNode c = exigir(get_("/api/v1/sedes/comparativo?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(c.path("sedes")).hasSize(2);
        JsonNode mira = null;
        for (JsonNode f : c.path("sedes")) if (f.path("sedeId").asText().equals(miraflores)) mira = f;
        assertThat(mira).isNotNull();
        assertThat(mira.path("ventas").decimalValue()).isEqualByComparingTo("64");
        assertThat(mira.path("traslados").path("unidadesPerdidas").decimalValue()).isEqualByComparingTo("1");
        assertThat(c.path("total").path("ventas").decimalValue()).isEqualByComparingTo("92");
    }
}
