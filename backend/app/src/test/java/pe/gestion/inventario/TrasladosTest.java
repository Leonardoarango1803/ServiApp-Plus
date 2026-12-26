package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Traslados entre sedes: despacho, tránsito, recepción con diferencias, anulación y solicitudes (grupo 4). */
class TrasladosTest extends PruebaIntegracion {

    private EmpresaPrueba e;
    private String centro;
    private String miraflores;
    private String surco;
    private String almCentro;
    private String tiendaMira;
    private String martillo;

    private String crear(String url, Map<String, Object> cuerpo) {
        Respuesta r = post_(url, e.token(), cuerpo);
        assertThat(r.estado()).as(url + " " + r.cuerpo()).isEqualTo(201);
        return r.texto("id");
    }

    private void preparar() {
        e = nuevaEmpresa();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        miraflores = crear("/api/v1/sedes", Map.of("codigo", "MIRAFLORES", "nombre", "Miraflores"));
        surco = crear("/api/v1/sedes", Map.of("codigo", "SURCO", "nombre", "Surco"));
        almCentro = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        tiendaMira = crear("/api/v1/almacenes", Map.of("codigo", "T-MIR", "nombre", "Tienda Miraflores",
                "tipo", "TIENDA", "sedeId", miraflores));
        martillo = producto("MART-01");
        ingreso(almCentro, martillo, 50, 5);
    }

    private String producto(String codigo) {
        return crear("/api/v1/productos", Map.of("codigo", codigo, "nombre", "Producto " + codigo, "unidad", "UND",
                "costo", 1, "precio", 10));
    }

    private void ingreso(String almacen, String producto, int cantidad, int costo) {
        assertThat(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad, "costoUnitario", costo))))
                .estado()).isEqualTo(201);
    }

    private Respuesta despachar(String token, String almacen, String destino, String producto, int cantidad) {
        return post_("/api/v1/inventario/traslados", token, Map.of("almacenOrigenId", almacen,
                "sedeDestinoId", destino, "lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad))));
    }

    private double stockEn(String producto, String almacen) {
        double total = 0;
        for (JsonNode d : get_("/api/v1/inventario/productos/" + producto + "/stock", e.token()).cuerpo()
                .path("detalle")) {
            if (d.path("almacenId").asText().equals(almacen)) total += d.path("cantidad").asDouble();
        }
        return total;
    }

    private String costo(String producto) {
        return dec(get_("/api/v1/productos/" + producto, e.token()).cuerpo().path("costo").asText())
                .stripTrailingZeros().toPlainString();
    }

    @Test
    void despachoTransitoYRecepcionCompleta() {
        preparar();
        // Validaciones del despacho.
        Respuesta misma = despachar(e.token(), almCentro, centro, martillo, 5);
        assertThat(misma.estado()).isEqualTo(400);
        assertThat(misma.cuerpo().toString()).contains("transferencia entre almacenes");
        Respuesta falta = despachar(e.token(), almCentro, miraflores, martillo, 80);
        assertThat(falta.estado()).isEqualTo(409);
        assertThat(falta.codigo()).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(falta.cuerpo().path("faltantes").get(0).path("codigo").asText()).isEqualTo("MART-01");
        Respuesta directa = post_("/api/v1/inventario/transferencias", e.token(), Map.of(
                "origenAlmacenId", almCentro, "destinoAlmacenId", tiendaMira,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 5))));
        assertThat(directa.estado()).isEqualTo(409);
        assertThat(directa.codigo()).isEqualTo("TRASLADO_REQUERIDO");
        assertThat(stockEn(martillo, almCentro)).isEqualTo(50.0);

        // Despacho: sale del origen y queda en tránsito, sin almacén.
        ingreso(almCentro, martillo, 50, 7); // 100 unidades a costo promedio 6
        assertThat(costo(martillo)).isEqualTo("6");
        Respuesta t = despachar(e.token(), almCentro, miraflores, martillo, 20);
        assertThat(t.estado()).as(t.cuerpo().toString()).isEqualTo(201);
        assertThat(t.texto("numero")).isEqualTo("TR-PRINCIPAL-000001");
        assertThat(t.texto("estado")).isEqualTo("EN_TRANSITO");
        String id = t.texto("id");
        assertThat(stockEn(martillo, almCentro)).isEqualTo(80.0);
        assertThat(stockEn(martillo, tiendaMira)).isEqualTo(0.0);
        JsonNode disp = get_("/api/v1/inventario/productos/" + martillo + "/disponibilidad?sedeId=" + miraflores,
                e.token()).cuerpo();
        assertThat(disp.path("enTienda").asDouble()).isZero();
        assertThat(disp.path("enTransito")).hasSize(1);
        assertThat(disp.path("enTransito").get(0).path("sedeDestino").asText()).isEqualTo("Miraflores");
        assertThat(disp.path("enTransito").get(0).path("cantidad").asDouble()).isEqualTo(20.0);
        assertThat(disp.path("totalEmpresa").asDouble()).isEqualTo(100.0);
        assertThat(despachar(e.token(), almCentro, miraflores, martillo, 1).texto("numero"))
                .isEqualTo("TR-PRINCIPAL-000002");

        // Recepción completa en la TIENDA por defecto; el costo promedio no cambia.
        Respuesta r = post_("/api/v1/inventario/traslados/" + id + "/recepcion", e.token(), Map.of());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("estado")).isEqualTo("RECIBIDO");
        assertThat(r.texto("almacenDestinoId")).isEqualTo(tiendaMira);
        assertThat(stockEn(martillo, tiendaMira)).isEqualTo(20.0);
        assertThat(costo(martillo)).isEqualTo("6");

        // Kárdex de origen y destino con el número del traslado.
        JsonNode kOrigen = get_("/api/v1/inventario/productos/" + martillo + "/kardex?almacenId=" + almCentro,
                e.token()).cuerpo();
        assertThat(kOrigen.findValuesAsText("motivo")).contains("TRASLADO_ENVIO");
        assertThat(kOrigen.findValuesAsText("documentoRef")).contains("TR-PRINCIPAL-000001");
        JsonNode kDestino = get_("/api/v1/inventario/productos/" + martillo + "/kardex?almacenId=" + tiendaMira,
                e.token()).cuerpo();
        assertThat(kDestino.findValuesAsText("motivo")).containsExactly("TRASLADO_RECEPCION");
        assertThat(dec(kDestino.get(0).path("costoUnitario").asText())).isEqualByComparingTo("6");

        // Ya recibido: no se anula ni se recibe otra vez.
        assertThat(post_("/api/v1/inventario/traslados/" + id + "/anulacion", e.token(), Map.of("motivo", "x"))
                .estado()).isEqualTo(409);
        assertThat(post_("/api/v1/inventario/traslados/" + id + "/recepcion", e.token(), Map.of()).estado())
                .isEqualTo(409);
    }

    @Test
    void diferenciasAnulacionYRecepcionSimultanea() throws Exception {
        preparar();
        JsonNode t = despachar(e.token(), almCentro, miraflores, martillo, 20).cuerpo();
        String id = t.path("id").asText();
        String linea = t.path("lineas").get(0).path("id").asText();
        String url = "/api/v1/inventario/traslados/" + id + "/recepcion";

        Respuesta mas = post_(url, e.token(), Map.of("lineas", List.of(Map.of("lineaId", linea,
                "cantidadRecibida", 25))));
        assertThat(mas.estado()).isEqualTo(400);
        Respuesta sinMotivo = post_(url, e.token(), Map.of("lineas", List.of(Map.of("lineaId", linea,
                "cantidadRecibida", 18))));
        assertThat(sinMotivo.estado()).isEqualTo(400);
        assertThat(sinMotivo.cuerpo().toString()).contains("motivoDiferencia");
        assertThat(get_("/api/v1/inventario/traslados/" + id, e.token()).texto("estado")).isEqualTo("EN_TRANSITO");

        // Dos recepciones a la vez: solo una pasa.
        Map<String, Object> danado = Map.of("lineas", List.of(Map.of("lineaId", linea, "cantidadRecibida", 18,
                "motivoDiferencia", "DANADO")));
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        List<Callable<Respuesta>> tareas = List.of(() -> post_(url, e.token(), danado),
                () -> post_(url, e.token(), danado));
        List<Integer> estados = new ArrayList<>();
        for (Future<Respuesta> f : hilos.invokeAll(tareas)) estados.add(f.get().estado());
        hilos.shutdown();
        assertThat(estados).containsExactlyInAnyOrder(200, 409);
        assertThat(stockEn(martillo, tiendaMira)).isEqualTo(18.0);
        JsonNode recibido = get_("/api/v1/inventario/traslados/" + id, e.token()).cuerpo();
        assertThat(recibido.path("estado").asText()).isEqualTo("RECIBIDO_CON_DIFERENCIAS");
        assertThat(recibido.path("lineas").get(0).path("diferencia").asDouble()).isEqualTo(2.0);

        // La pérdida queda registrada con su costo (2 x 5).
        JsonNode perdidas = get_("/api/v1/inventario/traslados/perdidas?sedeDestinoId=" + miraflores, e.token())
                .cuerpo();
        assertThat(perdidas).hasSize(1);
        assertThat(perdidas.get(0).path("motivo").asText()).isEqualTo("DANADO");
        assertThat(dec(perdidas.get(0).path("costoTotal").asText())).isEqualByComparingTo("10");
        assertThat(get_("/api/v1/inventario/traslados/perdidas?sedeDestinoId=" + surco, e.token()).cuerpo())
                .isEmpty();

        // Anulación de un traslado en tránsito: el stock vuelve al origen.
        String otro = despachar(e.token(), almCentro, surco, martillo, 10).texto("id");
        assertThat(stockEn(martillo, almCentro)).isEqualTo(20.0);
        assertThat(post_("/api/v1/inventario/traslados/" + otro + "/anulacion", e.token(), Map.of()).estado())
                .isEqualTo(400);
        Respuesta anulado = post_("/api/v1/inventario/traslados/" + otro + "/anulacion", e.token(),
                Map.of("motivo", "Envío cancelado"));
        assertThat(anulado.estado()).as(anulado.cuerpo().toString()).isEqualTo(200);
        assertThat(anulado.texto("estado")).isEqualTo("ANULADO");
        assertThat(stockEn(martillo, almCentro)).isEqualTo(30.0);
        assertThat(costo(martillo)).isEqualTo("5");
    }

    @Test
    void solicitudesYConsultaPorSede() {
        preparar();
        // Encargado de MIRAFLORES: todos los permisos salvo acceso total.
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Encargado", "permisos", permisos)).texto("id");
        String correo = "encargado" + e.ruc() + "@empresa.test";
        String usuario = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado",
                "claveTemporal", CLAVE, "roles", Set.of(rol))).texto("id");
        assertThat(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(miraflores),
                "sedePorDefectoId", miraflores)).estado()).isEqualTo(200);
        String encargado = tokenEmpresa(correo, CLAVE, e.id());

        // No despacha desde una sede ajena.
        Respuesta ajeno = despachar(encargado, almCentro, miraflores, martillo, 5);
        assertThat(ajeno.estado()).isEqualTo(403);
        assertThat(ajeno.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        // Pide 50 a CENTRO; CENTRO atiende con 40.
        Respuesta pedido = post_("/api/v1/inventario/solicitudes-traslado", encargado, Map.of("sedeOrigenId", centro,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 50))));
        assertThat(pedido.estado()).as(pedido.cuerpo().toString()).isEqualTo(201);
        assertThat(pedido.texto("sedeSolicitanteId")).isEqualTo(miraflores);
        assertThat(pedido.texto("estado")).isEqualTo("PENDIENTE");
        Respuesta atendido = post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", almCentro,
                "solicitudId", pedido.texto("id"), "lineas", List.of(Map.of("productoId", martillo, "cantidad", 40))));
        assertThat(atendido.estado()).as(atendido.cuerpo().toString()).isEqualTo(201);
        assertThat(atendido.texto("sedeDestinoId")).isEqualTo(miraflores);
        JsonNode solicitudes = get_("/api/v1/inventario/solicitudes-traslado", encargado).cuerpo();
        assertThat(solicitudes).hasSize(1);
        assertThat(solicitudes.get(0).path("estado").asText()).isEqualTo("ATENDIDA");
        assertThat(solicitudes.get(0).path("trasladoId").asText()).isEqualTo(atendido.texto("id"));
        // Ya atendida: no se atiende otra vez.
        assertThat(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", almCentro,
                "solicitudId", pedido.texto("id"), "lineas", List.of(Map.of("productoId", martillo, "cantidad", 1))))
                .estado()).isEqualTo(409);

        // Rechazo y cancelación.
        String segunda = post_("/api/v1/inventario/solicitudes-traslado", encargado, Map.of("sedeOrigenId", centro,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 5)))).texto("id");
        assertThat(post_("/api/v1/inventario/solicitudes-traslado/" + segunda + "/rechazo", encargado,
                Map.of("motivo", "Sin stock")).estado()).isEqualTo(403);
        Respuesta rechazo = post_("/api/v1/inventario/solicitudes-traslado/" + segunda + "/rechazo", e.token(),
                Map.of("motivo", "Sin stock"));
        assertThat(rechazo.texto("estado")).isEqualTo("RECHAZADA");
        assertThat(rechazo.texto("motivoRechazo")).isEqualTo("Sin stock");
        String tercera = post_("/api/v1/inventario/solicitudes-traslado", encargado, Map.of("sedeOrigenId", centro,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 5)))).texto("id");
        assertThat(post_("/api/v1/inventario/solicitudes-traslado/" + tercera + "/cancelacion", encargado, Map.of())
                .texto("estado")).isEqualTo("CANCELADA");
        assertThat(stockEn(martillo, almCentro)).isEqualTo(10.0);

        // Consulta: el encargado ve lo que va o sale de MIRAFLORES, no CENTRO -> SURCO.
        despachar(e.token(), almCentro, surco, martillo, 5);
        JsonNode suyos = get_("/api/v1/inventario/traslados?estado=EN_TRANSITO", encargado).cuerpo();
        assertThat(suyos).hasSize(1);
        assertThat(suyos.get(0).path("sedeDestinoId").asText()).isEqualTo(miraflores);
        assertThat(get_("/api/v1/inventario/traslados?estado=EN_TRANSITO", e.token()).cuerpo()).hasSize(2);
        assertThat(get_("/api/v1/inventario/traslados?sedeId=" + surco, encargado).estado()).isEqualTo(403);

        // El encargado recibe en su sede.
        Respuesta recibe = post_("/api/v1/inventario/traslados/" + atendido.texto("id") + "/recepcion", encargado,
                Map.of());
        assertThat(recibe.estado()).as(recibe.cuerpo().toString()).isEqualTo(200);

        // Sede con traslados sin recibir: no se desactiva.
        Respuesta cierre = patch_("/api/v1/sedes/" + surco + "/estado", e.token(), Map.of("activo", false));
        assertThat(cierre.estado()).isEqualTo(409);
        assertThat(cierre.cuerpo().path("motivos").toString()).contains("TRASLADOS");

        // Sin el módulo INVENTARIO, los traslados se rechazan.
        assertThat(patch_("/api/v1/modulos/INVENTARIO", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        assertThat(despachar(e.token(), almCentro, miraflores, martillo, 1).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/inventario/solicitudes-traslado", e.token()).estado()).isEqualTo(403);
    }

    /** Cambio cuadrar-stock-al-revertir-y-mudar (issue #41): el detalle de un traslado ajeno es 404, no 403. */
    @Test
    void detalleDeUnTrasladoDeOtraSede() {
        preparar();
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Encargado", "permisos", permisos)).texto("id");
        String correo = "encargado" + e.ruc() + "@empresa.test";
        String usuario = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado",
                "claveTemporal", CLAVE, "roles", Set.of(rol))).texto("id");
        assertThat(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(miraflores),
                "sedePorDefectoId", miraflores)).estado()).isEqualTo(200);
        String encargado = tokenEmpresa(correo, CLAVE, e.id());

        String ajeno = despachar(e.token(), almCentro, surco, martillo, 5).texto("id");
        String propio = despachar(e.token(), almCentro, miraflores, martillo, 5).texto("id");

        Respuesta deOtraSede = get_("/api/v1/inventario/traslados/" + ajeno, encargado);
        Respuesta inexistente = get_("/api/v1/inventario/traslados/" + java.util.UUID.randomUUID(), encargado);
        assertThat(deOtraSede.estado()).as(deOtraSede.cuerpo().toString()).isEqualTo(404);
        assertThat(deOtraSede.cuerpo().path("detail").asText()).isEqualTo(inexistente.cuerpo().path("detail").asText());
        assertThat(inexistente.estado()).isEqualTo(404);

        Respuesta haciaMiSede = get_("/api/v1/inventario/traslados/" + propio, encargado);
        assertThat(haciaMiSede.estado()).as(haciaMiSede.cuerpo().toString()).isEqualTo(200);
        assertThat(haciaMiSede.texto("sedeDestinoId")).isEqualTo(miraflores);

        // Cambiarlo sin acceso sigue en 403.
        Respuesta anular = post_("/api/v1/inventario/traslados/" + ajeno + "/anulacion", encargado,
                Map.of("motivo", "Error"));
        assertThat(anular.estado()).isEqualTo(403);
        assertThat(anular.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    /** Cambio no-redondear-cantidades-del-inventario (issue #34): cantidades con más de 3 decimales. */
    @Test
    void cantidadesConDecimalesDeMasEnTraslados() {
        preparar();
        String url = "/api/v1/inventario/traslados";
        int antes = get_(url, e.token()).cuerpo().size();

        Respuesta despacho = post_(url, e.token(), Map.of("almacenOrigenId", almCentro, "sedeDestinoId", miraflores,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", new java.math.BigDecimal("2.0005")))));
        assertThat(despacho.estado()).as(despacho.cuerpo().toString()).isEqualTo(400);
        assertThat(despacho.cuerpo().toString()).contains("\"linea\":1").contains("\"campo\":\"cantidad\"");
        assertThat(get_(url, e.token()).cuerpo().size()).isEqualTo(antes);
        assertThat(stockEn(martillo, almCentro)).isEqualTo(50.0);

        Respuesta pedido = post_("/api/v1/inventario/solicitudes-traslado", e.token(), Map.of("sedeOrigenId", miraflores,
                "sedeSolicitanteId", centro, "lineas", List.of(Map.of("productoId", martillo,
                        "cantidad", new java.math.BigDecimal("0.0004")))));
        assertThat(pedido.estado()).as(pedido.cuerpo().toString()).isEqualTo(400);
        assertThat(pedido.cuerpo().toString()).contains("\"campo\":\"cantidad\"");
        assertThat(get_("/api/v1/inventario/solicitudes-traslado", e.token()).cuerpo()).isEmpty();

        JsonNode t = despachar(e.token(), almCentro, miraflores, martillo, 6).cuerpo();
        String lineaId = t.path("lineas").get(0).path("id").asText();
        Respuesta recibe = post_(url + "/" + t.path("id").asText() + "/recepcion", e.token(), Map.of("lineas",
                List.of(Map.of("lineaId", lineaId, "cantidadRecibida", new java.math.BigDecimal("5.9999"),
                        "motivoDiferencia", "FALTANTE"))));
        assertThat(recibe.estado()).as(recibe.cuerpo().toString()).isEqualTo(400);
        assertThat(recibe.cuerpo().toString()).contains("\"campo\":\"cantidadRecibida\"");
        assertThat(get_(url + "/" + t.path("id").asText(), e.token()).texto("estado")).isEqualTo("EN_TRANSITO");
        assertThat(stockEn(martillo, tiendaMira)).isEqualTo(0.0);
    }
}
