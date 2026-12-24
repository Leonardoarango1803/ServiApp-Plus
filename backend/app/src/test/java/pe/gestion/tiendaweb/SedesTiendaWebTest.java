package pe.gestion.tiendaweb;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Cambio corregir-hallazgos-medios-seguridad, tarea 6.3: la configuración de entregas y los pedidos web respetan las
 * sedes del usuario. El supervisor solo tiene la sede principal (CENTRO); NORTE es ajena.
 */
class SedesTiendaWebTest extends PruebaTiendaWeb {

    private String norte;
    private String almacenNorte;
    private String supervisor;

    private void preparar() {
        norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")), 201)
                .path("id").asText();
        almacenNorte = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte)), 201).path("id").asText();
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Supervisor", "permisos", permisos)), 201)
                .path("id").asText();
        String correo = "supervisor" + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Supervisor",
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sede),
                "sedePorDefectoId", sede)), 200);
        supervisor = tokenEmpresa(correo, CLAVE, e.id());
    }

    private static void ajena(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    private String base() {
        return baseDe(e.id());
    }

    private Object sedeDeZona(String id) {
        return filas(base(), "SELECT sede_id::text AS s FROM tienda_web_zona WHERE id = '" + id + "'").get(0).get("s");
    }

    @Test
    void configuracionDeEntregasEnSedesAjenas() {
        preparar();
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);

        // Con todas las sedes, el dueño habilita el recojo y una zona en NORTE.
        exigir(put_(TW + "/recojos/" + norte, e.token(), Map.of("almacenId", almacenNorte)), 200);
        String zonaNorte = exigir(post_(TW + "/zonas", e.token(), Map.of("nombre", "Comas", "costoEnvio", 6,
                "sedeId", norte, "almacenId", almacenNorte)), 201).path("id").asText();

        // El supervisor no cambia ni quita el recojo de NORTE.
        ajena(put_(TW + "/recojos/" + norte, supervisor, Map.of("almacenId", almacenNorte)));
        ajena(delete_(TW + "/recojos/" + norte, supervisor));
        assertThat(filas(base(), "SELECT 1 FROM tienda_web_recojo WHERE sede_id = '" + norte + "'")).hasSize(1);

        // Ni crea una zona atendida por NORTE, ni cambia la que NORTE atiende hoy.
        ajena(post_(TW + "/zonas", supervisor, Map.of("nombre", "Independencia", "costoEnvio", 5,
                "sedeId", norte, "almacenId", almacenNorte)));
        assertThat(filas(base(), "SELECT 1 FROM tienda_web_zona WHERE nombre = 'Independencia'")).isEmpty();
        ajena(put_(TW + "/zonas/" + zonaNorte, supervisor, Map.of("nombre", "Comas", "costoEnvio", 1,
                "sedeId", sede, "almacenId", tienda)));
        assertThat(sedeDeZona(zonaNorte)).isEqualTo(norte);
        assertThat(filas(base(), "SELECT costo_envio FROM tienda_web_zona WHERE id = '" + zonaNorte + "'").get(0)
                .get("costo_envio").toString()).isEqualTo("6.00");

        // Ni mueve a NORTE una zona de CENTRO.
        ajena(put_(TW + "/zonas/" + zona, supervisor, Map.of("nombre", "Miraflores", "costoEnvio", 8,
                "sedeId", norte, "almacenId", almacenNorte)));
        assertThat(sedeDeZona(zona)).isEqualTo(sede);

        // En su propia sede sí trabaja.
        exigir(put_(TW + "/zonas/" + zona, supervisor, Map.of("nombre", "Miraflores", "costoEnvio", 9, "minimo", 30,
                "sedeId", sede, "almacenId", tienda)), 200);
        exigir(put_(TW + "/recojos/" + sede, supervisor, Map.of("almacenId", tienda)), 200);
    }

    @Test
    void pedidosDeOtraSede() {
        preparar();
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(idPedido(registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5))
                    .path("numero").asText()));
        }
        // Tres de los cinco pedidos son de NORTE.
        for (String id : ids.subList(2, 5)) {
            sql(base(), "UPDATE pedido_web SET sede_id = '" + norte + "' WHERE id = '" + id + "'");
        }
        assertThat(exigir(get_(PW + "/cantidad-pendientes", supervisor), 200).path("cantidad").asLong()).isEqualTo(2);
        assertThat(exigir(get_(PW + "/cantidad-pendientes", e.token()), 200).path("cantidad").asLong()).isEqualTo(5);

        // El detalle de un pedido de NORTE no sale, ni los datos del cliente.
        String ajeno = ids.get(2);
        Respuesta d = get_(PW + "/" + ajeno, supervisor);
        ajena(d);
        assertThat(d.cuerpo().toString()).doesNotContain("Cliente Prueba").doesNotContain("+519");
        exigir(get_(PW + "/" + ids.get(0), supervisor), 200);

        // El dueño lo confirma (reserva stock); el supervisor no lo puede cambiar y la reserva queda igual.
        exigir(post_(PW + "/" + ajeno + "/confirmacion", e.token(), Map.of()), 200);
        String foto = "SELECT estado, con_reserva, reserva_vence_en::text AS vence FROM pedido_web WHERE id = '"
                + ajeno + "'";
        var antes = filas(base(), foto);
        java.math.BigDecimal stock = stockTienda(arroz);
        String linea = detalle(ajeno).path("lineas").get(0).path("id").asText();
        ajena(post_(PW + "/" + ajeno + "/ajuste", supervisor, Map.of("lineas",
                List.of(Map.of("lineaId", linea, "cantidad", 0)), "motivo", "Sin stock")));
        ajena(post_(PW + "/" + ajeno + "/confirmacion", supervisor, Map.of()));
        ajena(post_(PW + "/" + ajeno + "/renovacion-reserva", supervisor, null));
        ajena(patch_(PW + "/" + ajeno + "/estado", supervisor, Map.of("estado", "LISTO")));
        ajena(post_(PW + "/" + ajeno + "/cancelacion", supervisor, Map.of("motivo", "Cliente no responde")));
        ajena(post_(PW + "/" + ajeno + "/entrega", supervisor, null));
        assertThat(filas(base(), foto)).isEqualTo(antes);
        assertThat(stockTienda(arroz)).isEqualByComparingTo(stock);
    }
}
