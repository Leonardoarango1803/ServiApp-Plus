package pe.gestion.almacenes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.util.RawValue;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio visor-3d-ubicaciones: specs tienda/plano-almacenes y tienda/almacenes-ubicaciones. */
class PlanoAlmacenesTest extends PruebaIntegracion {

    private EmpresaPrueba e;
    private String almacen;
    private String base;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        almacen = crear("/api/v1/almacenes", Map.of("codigo", "ALM-01", "nombre", "Principal", "tipo", "PRINCIPAL"));
        base = "/api/v1/almacenes/" + almacen;
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        Respuesta r = post_(url, e.token(), cuerpo);
        assertThat(r.estado()).as(url + " " + r.cuerpo()).isEqualTo(201);
        return r.texto("id");
    }

    private static Map<String, Object> espacio(Object x, Object y, Object z, Object giro) {
        Map<String, Object> m = new HashMap<>();
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        if (giro != null) m.put("giro", giro);
        return m;
    }

    private String ubicacion(String codigo, String nombre, String padreId, Map<String, Object> espacio) {
        Map<String, Object> m = new HashMap<>();
        m.put("codigo", codigo);
        m.put("nombre", nombre);
        if (padreId != null) m.put("padreId", padreId);
        if (espacio != null) m.put("espacio", espacio);
        return crear(base + "/ubicaciones", m);
    }

    private static String campo(Respuesta r) {
        return r.cuerpo().path("errores").get(0).path("campo").asText();
    }

    private String producto(String codigo, String nombre) {
        return crear("/api/v1/productos", Map.of("codigo", codigo, "nombre", nombre, "unidad", "UND", "costo", 1,
                "precio", 10));
    }

    private void ingreso(String ubicacionId, String producto, int cantidad) {
        ingreso(almacen, ubicacionId, producto, cantidad);
    }

    private void ingreso(String almacenId, String ubicacionId, String producto, int cantidad) {
        Map<String, Object> m = new HashMap<>();
        m.put("almacenId", almacenId);
        if (ubicacionId != null) m.put("ubicacionId", ubicacionId);
        m.put("motivo", "COMPRA");
        m.put("lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad, "costoUnitario", 1)));
        Respuesta r = post_("/api/v1/inventario/ingresos", e.token(), m);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    private JsonNode plano(String token, String sufijo) {
        Respuesta r = get_("/api/v1/inventario/almacenes/" + almacen + "/plano" + sufijo, token);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return r.cuerpo();
    }

    private static JsonNode enPlano(JsonNode plano, String ubicacionId) {
        for (JsonNode u : plano.path("ubicaciones")) {
            if (u.path("ubicacion").path("id").asText().equals(ubicacionId)) return u;
        }
        throw new AssertionError("La ubicación no está en el plano: " + ubicacionId);
    }

    private String usuarioDeSede(String nombre, Set<String> permisos, String sedeId) {
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", permisos))
                .texto("id");
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)));
        assertThat(inv.estado()).as(inv.cuerpo().toString()).isEqualTo(201);
        assertThat(put_("/api/v1/usuarios/" + inv.texto("id") + "/sedes", e.token(),
                Map.of("sedeIds", List.of(sedeId), "sedePorDefectoId", sedeId)).estado()).isEqualTo(200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    // ---------- Validación del espacio ----------

    @Test
    void elEspacioSeValidaAntesDeGuardar() {
        record Caso(Map<String, Object> espacio, String campo) {}
        Map<String, Object> medidasIncompletas = espacio(1, 0, 1, null);
        medidasIncompletas.put("ancho", 1);
        Map<String, Object> escala = new HashMap<>(Map.of("ancho", new RawValue("1.2345"), "alto", 1,
                "profundidad", 1));
        List<Caso> casos = List.of(
                new Caso(new HashMap<>(Map.of("x", 1, "z", 2)), "espacio.y"),
                new Caso(espacio(1500, 0, 0, null), "espacio.x"),
                new Caso(espacio(0, 0, 0, 360), "espacio.giro"),
                new Caso(espacio(0, 0, 0, new RawValue("12.25")), "espacio.giro"),
                new Caso(new HashMap<>(Map.of("ancho", 0, "alto", 1, "profundidad", 1)), "espacio.ancho"),
                new Caso(escala, "espacio.ancho"),
                new Caso(medidasIncompletas, "espacio.alto"),
                new Caso(espacio(new RawValue("1E+999999999"), 0, 0, null), "espacio.x"),
                new Caso(espacio(new RawValue("1E-999999999"), 0, 0, null), "espacio.x"));
        int i = 0;
        for (Caso c : casos) {
            long inicio = System.nanoTime();
            Respuesta r = post_(base + "/ubicaciones", e.token(),
                    Map.of("codigo", "U" + i++, "nombre", "Ubicación", "espacio", c.espacio()));
            assertThat(r.estado()).as(c.campo() + " " + r.cuerpo()).isEqualTo(400);
            assertThat(campo(r)).as(r.cuerpo().toString()).isEqualTo(c.campo());
            assertThat(System.nanoTime() - inicio).isLessThan(5_000_000_000L);
        }
        assertThat(get_(base + "/ubicaciones", e.token()).cuerpo()).isEmpty();
    }

    // ---------- Medidas del almacén ----------

    @Test
    void medidasDelAlmacen() {
        Respuesta r = put_(base + "/medidas", e.token(), Map.of("ancho", 20, "alto", 4.5, "profundidad", 12));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        JsonNode medidas = plano(e.token(), "").path("medidas");
        assertThat(medidas.path("ancho").decimalValue()).isEqualByComparingTo("20");
        assertThat(medidas.path("alto").decimalValue()).isEqualByComparingTo("4.5");
        assertThat(medidas.path("profundidad").decimalValue()).isEqualByComparingTo("12");

        Respuesta incompleta = put_(base + "/medidas", e.token(), Map.of("ancho", 30));
        assertThat(incompleta.estado()).isEqualTo(400);
        assertThat(campo(incompleta)).isEqualTo("alto");
        assertThat(get_(base, e.token()).cuerpo().path("medidas").path("ancho").decimalValue())
                .isEqualByComparingTo("20");

        assertThat(put_(base + "/medidas", e.token(), Map.of("ancho", 1001, "alto", 1, "profundidad", 1)).estado())
                .isEqualTo(400);

        Respuesta vacia = put_(base + "/medidas", e.token(), Map.of());
        assertThat(vacia.estado()).isEqualTo(400);
        assertThat(campo(vacia)).isEqualTo("ancho");
        assertThat(delete_(base + "/medidas", e.token()).estado()).isEqualTo(200);
        assertThat(get_(base, e.token()).cuerpo().path("medidas").isMissingNode()
                || get_(base, e.token()).cuerpo().path("medidas").isNull()).isTrue();

        assertThat(patch_(base + "/estado", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        Respuesta inactivo = put_(base + "/medidas", e.token(), Map.of("ancho", 20, "alto", 4, "profundidad", 12));
        assertThat(inactivo.estado()).isEqualTo(422);
        assertThat(inactivo.codigo()).isEqualTo("ALMACEN_INACTIVO");
    }

    // ---------- Edición de una ubicación ----------

    @Test
    void editarUnaUbicacion() {
        String g3 = ubicacion("G3", "Góndola 3", null, espacio(4, 0, 2, null));
        String r1 = ubicacion("R1", "Repisa 1", g3, espacio(1, 0.4, 0, null));

        Map<String, Object> girada = espacio(4, 0, 2, 90);
        girada.putAll(Map.of("ancho", 1.2, "alto", 1.8, "profundidad", 0.5));
        Respuesta r = put_(base + "/ubicaciones/" + g3, e.token(), Map.of("nombre", "Góndola tres",
                "espacio", girada, "codigo", "G3"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("nombre")).isEqualTo("Góndola tres");
        assertThat(r.cuerpo().path("espacio").path("giro").decimalValue()).isEqualByComparingTo("90");
        JsonNode repisa = get_(base + "/ubicaciones/" + r1, e.token()).cuerpo().path("espacio");
        assertThat(repisa.path("x").decimalValue()).isEqualByComparingTo("1");
        assertThat(repisa.path("y").decimalValue()).isEqualByComparingTo("0.4");

        String g4 = ubicacion("G4", "Góndola 4", null, null);
        Respuesta otroPadre = put_(base + "/ubicaciones/" + r1, e.token(), Map.of("nombre", "Repisa 1",
                "padreId", g4));
        assertThat(otroPadre.estado()).isEqualTo(400);
        assertThat(campo(otroPadre)).isEqualTo("padreId");
        assertThat(put_(base + "/ubicaciones/" + r1, e.token(), Map.of("nombre", "Repisa 1", "codigo", "R9"))
                .estado()).isEqualTo(400);
        assertThat(get_(base + "/ubicaciones/" + r1, e.token()).texto("ruta")).isEqualTo("Góndola tres, Repisa 1");

        String otro = crear("/api/v1/almacenes", Map.of("codigo", "ALM-02", "nombre", "Otro", "tipo", "SECUNDARIO"));
        assertThat(put_("/api/v1/almacenes/" + otro + "/ubicaciones/" + r1, e.token(), Map.of("nombre", "X"))
                .estado()).isEqualTo(404);

        // Quitar el espacio deja la ubicación sin datos espaciales.
        assertThat(put_(base + "/ubicaciones/" + g4, e.token(), Map.of("nombre", "Góndola 4")).estado())
                .isEqualTo(200);
        assertThat(get_(base + "/ubicaciones/" + g4, e.token()).cuerpo().has("espacio")).isFalse();
    }

    // ---------- Edición del plano ----------

    @Test
    void guardarElPlanoEsTodoONada() {
        String g3 = ubicacion("G3", "Góndola 3", null, espacio(1, 0, 1, null));
        String g4 = ubicacion("G4", "Góndola 4", null, espacio(3, 0, 1, null));
        String g5 = ubicacion("G5", "Góndola 5", null, espacio(5, 0, 1, null));
        String url = base + "/plano";

        Respuesta ok = put_(url, e.token(), Map.of("ubicaciones", List.of(
                Map.of("id", g3, "espacio", espacio(7, 0, 2, null)),
                Map.of("id", g4, "espacio", espacio(3, 0, 1, 90)))));
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(200);
        JsonNode p = plano(e.token(), "");
        assertThat(enPlano(p, g3).path("ubicacion").path("espacio").path("x").decimalValue())
                .isEqualByComparingTo("7");
        assertThat(enPlano(p, g4).path("ubicacion").path("giroAbsoluto").decimalValue()).isEqualByComparingTo("90");

        Respuesta mal = put_(url, e.token(), Map.of("ubicaciones", List.of(
                Map.of("id", g3, "espacio", espacio(9, 0, 9, null)),
                Map.of("id", g4, "espacio", espacio(9, 0, 9, null)),
                Map.of("id", g5, "espacio", espacio(9, 0, 9, 400)))));
        assertThat(mal.estado()).isEqualTo(400);
        assertThat(campo(mal)).isEqualTo("ubicaciones[2].espacio.giro");
        p = plano(e.token(), "");
        assertThat(enPlano(p, g3).path("ubicacion").path("espacio").path("x").decimalValue())
                .isEqualByComparingTo("7");
        assertThat(enPlano(p, g5).path("ubicacion").path("espacio").path("x").decimalValue())
                .isEqualByComparingTo("5");

        String otro = crear("/api/v1/almacenes", Map.of("codigo", "ALM-02", "nombre", "Otro", "tipo", "SECUNDARIO"));
        String ajena = crear("/api/v1/almacenes/" + otro + "/ubicaciones", Map.of("codigo", "A", "nombre", "Ajena"));
        Respuesta deOtro = put_(url, e.token(), Map.of("ubicaciones", List.of(
                Map.of("id", g3, "espacio", espacio(8, 0, 8, null)), Map.of("id", ajena))));
        assertThat(deOtro.estado()).isEqualTo(400);
        assertThat(campo(deOtro)).isEqualTo("ubicaciones[1].id");
        assertThat(enPlano(plano(e.token(), ""), g3).path("ubicacion").path("espacio").path("x").decimalValue())
                .isEqualByComparingTo("7");

        Respuesta repetida = put_(url, e.token(), Map.of("ubicaciones", List.of(Map.of("id", g3), Map.of("id", g3))));
        assertThat(repetida.estado()).isEqualTo(400);
        assertThat(campo(repetida)).isEqualTo("ubicaciones[1].id");

        List<Map<String, Object>> muchas = new ArrayList<>();
        for (int i = 0; i < 501; i++) muchas.add(Map.of("id", g3));
        assertThat(put_(url, e.token(), Map.of("ubicaciones", muchas)).estado()).isEqualTo(400);

        assertThat(patch_(base + "/estado", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        Respuesta inactivo = put_(url, e.token(), Map.of("ubicaciones", List.of(Map.of("id", g3))));
        assertThat(inactivo.estado()).isEqualTo(422);
        assertThat(inactivo.codigo()).isEqualTo("ALMACEN_INACTIVO");
    }

    // ---------- Plano con stock ----------

    @Test
    void planoConGeometriaYStock() {
        String g3 = ubicacion("G3", "Góndola 3", null, espacio(4, 0, 2, 90));
        String r1 = ubicacion("R1", "Repisa 1", g3, espacio(1, 0.4, 0, null));
        String r2 = ubicacion("R2", "Repisa 2", g3, espacio(1, 1.2, 0, null));
        String g4 = ubicacion("G4", "Góndola 4", null, espacio(10, 0, 5, 270));
        String g4r = ubicacion("R1", "Repisa 1", g4, espacio(0, 0, 0, 180));
        String z9 = ubicacion("Z9", "Zona 9", null, null);
        String z9a = ubicacion("A", "Estante A", z9, espacio(1, 0, 1, null));

        String polo = producto("POLO-M", "Polo básico M");
        String gorra = producto("GORRA", "Gorra azul");
        String caja = producto("CAJA", "Caja de cartón");
        ingreso(r1, polo, 10);
        ingreso(r1, gorra, 4);
        ingreso(r2, polo, 6);
        ingreso(null, caja, 15);
        // Un dato anterior a la validación, con la posición a medias.
        String vieja = ubicacion("V1", "Vieja", null, espacio(2, 0, 2, null));
        sql(baseDe(e.id()), "UPDATE ubicacion SET pos_y = NULL WHERE id = '" + vieja + "'");

        JsonNode p = plano(e.token(), "");
        assertThat(p.path("almacen").path("codigo").asText()).isEqualTo("ALM-01");
        assertThat(p.path("niveles")).hasSizeGreaterThanOrEqualTo(2);

        // Repisa dentro de una góndola girada.
        JsonNode repisa = enPlano(p, r1).path("ubicacion");
        assertThat(repisa.path("ruta").asText()).isEqualTo("Góndola 3, Repisa 1");
        assertThat(repisa.path("espacio").path("x").decimalValue()).isEqualByComparingTo("1");
        assertThat(repisa.path("posicionAbsoluta").path("x").decimalValue()).isEqualByComparingTo("4");
        assertThat(repisa.path("posicionAbsoluta").path("y").decimalValue()).isEqualByComparingTo("0.4");
        assertThat(repisa.path("posicionAbsoluta").path("z").decimalValue()).isEqualByComparingTo("1");
        assertThat(repisa.path("giroAbsoluto").decimalValue()).isEqualByComparingTo("90");
        // Los giros se suman módulo 360.
        assertThat(enPlano(p, g4r).path("ubicacion").path("giroAbsoluto").decimalValue()).isEqualByComparingTo("90");
        // Dentro de una ubicación sin posición: relativa sí, absoluta no.
        JsonNode sinAbsoluta = enPlano(p, z9a).path("ubicacion");
        assertThat(sinAbsoluta.path("espacio").path("x").decimalValue()).isEqualByComparingTo("1");
        assertThat(sinAbsoluta.path("posicionAbsoluta").isNull() || sinAbsoluta.path("posicionAbsoluta").isMissingNode())
                .isTrue();
        JsonNode aMedias = enPlano(p, vieja).path("ubicacion").path("posicionAbsoluta");
        assertThat(aMedias.isNull() || aMedias.isMissingNode()).isTrue();

        // Stock por góndola: nada propio, 20 unidades de 2 productos con sus hijas.
        JsonNode gondola = enPlano(p, g3);
        assertThat(gondola.path("propio").path("unidades").decimalValue()).isEqualByComparingTo("0");
        assertThat(gondola.path("propio").path("productos").asInt()).isZero();
        assertThat(gondola.path("conHijas").path("unidades").decimalValue()).isEqualByComparingTo("20");
        assertThat(gondola.path("conHijas").path("productos").asInt()).isEqualTo(2);
        assertThat(enPlano(p, r1).path("propio").path("unidades").decimalValue()).isEqualByComparingTo("14");
        assertThat(enPlano(p, r1).path("propio").path("productos").asInt()).isEqualTo(2);
        // Stock sin ubicación.
        assertThat(p.path("sinUbicacion").path("unidades").decimalValue()).isEqualByComparingTo("15");
        assertThat(p.path("sinUbicacion").path("productos").asInt()).isEqualTo(1);

        // Dónde están los polos.
        JsonNode polos = plano(e.token(), "?productoId=" + polo).path("producto");
        assertThat(polos.path("total").decimalValue()).isEqualByComparingTo("16");
        assertThat(polos.path("sinUbicacion").decimalValue()).isEqualByComparingTo("0");
        Map<String, String> porUbicacion = new HashMap<>();
        polos.path("ubicaciones").forEach(u -> porUbicacion.put(u.path("ubicacionId").asText(),
                u.path("cantidad").decimalValue().stripTrailingZeros().toPlainString()));
        assertThat(porUbicacion).isEqualTo(Map.of(r1, "10", r2, "6"));

        String sinStock = producto("NADA", "Sin stock");
        JsonNode nada = plano(e.token(), "?productoId=" + sinStock).path("producto");
        assertThat(nada.path("total").decimalValue()).isEqualByComparingTo("0");
        assertThat(nada.path("ubicaciones")).isEmpty();
        Respuesta inexistente = get_("/api/v1/inventario/almacenes/" + almacen + "/plano?productoId="
                + java.util.UUID.randomUUID(), e.token());
        assertThat(inexistente.estado()).isEqualTo(400);
        assertThat(campo(inexistente)).isEqualTo("productoId");

        // Qué hay en la góndola G3: por ruta y luego por nombre.
        String productos = "/api/v1/inventario/almacenes/" + almacen + "/ubicaciones/" + g3 + "/productos";
        JsonNode lista = get_(productos, e.token()).cuerpo();
        assertThat(lista.path("total").asLong()).isEqualTo(3);
        List<String> filas = new ArrayList<>();
        lista.path("contenido").forEach(f -> filas.add(f.path("nombre").asText() + "@" + f.path("ubicacionId").asText()
                + "=" + f.path("cantidad").decimalValue().stripTrailingZeros().toPlainString()));
        assertThat(filas).containsExactly("Gorra azul@" + r1 + "=4", "Polo básico M@" + r1 + "=10",
                "Polo básico M@" + r2 + "=6");
        JsonNode pagina2 = get_(productos + "?pagina=1&tamano=2", e.token()).cuerpo();
        assertThat(pagina2.path("contenido")).hasSize(1);
        assertThat(pagina2.path("contenido").get(0).path("ubicacionId").asText()).isEqualTo(r2);

        String otro = crear("/api/v1/almacenes", Map.of("codigo", "ALM-02", "nombre", "Otro", "tipo", "SECUNDARIO"));
        assertThat(get_("/api/v1/inventario/almacenes/" + otro + "/ubicaciones/" + g3 + "/productos", e.token())
                .estado()).isEqualTo(404);
        // Un almacén sin ubicaciones: lista vacía y su stock sin ubicación.
        ingreso(otro, null, caja, 5);
        JsonNode vacio = get_("/api/v1/inventario/almacenes/" + otro + "/plano", e.token()).cuerpo();
        assertThat(vacio.path("ubicaciones")).isEmpty();
        assertThat(vacio.path("sinUbicacion").path("unidades").decimalValue()).isEqualByComparingTo("5");
        assertThat(vacio.path("sinUbicacion").path("productos").asInt()).isEqualTo(1);
        assertThat(get_("/api/v1/inventario/almacenes/" + java.util.UUID.randomUUID() + "/plano", e.token()).estado())
                .isEqualTo(404);
    }

    // ---------- Permisos y sedes ----------

    @Test
    void permisosYSedes() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String centro = null;
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        String norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        String g3 = ubicacion("G3", "Góndola 3", null, espacio(4, 0, 2, null));

        // Usuario sin permiso de inventario.
        String soloAlmacenes = usuarioDeSede("Mirador", Set.of("ALMACENES:VER"), centro);
        assertThat(get_("/api/v1/inventario/almacenes/" + almacen + "/plano", soloAlmacenes).estado())
                .isEqualTo(403);

        // Usuario de NORTE sobre un almacén de CENTRO.
        String delNorte = usuarioDeSede("Norteno", Set.of("ALMACENES:VER", "ALMACENES:EDITAR", "INVENTARIO:VER"),
                norte);
        assertThat(get_("/api/v1/inventario/almacenes/" + almacen + "/plano", delNorte).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/inventario/almacenes/" + almacen + "/ubicaciones/" + g3 + "/productos", delNorte)
                .estado()).isEqualTo(404);

        List<Respuesta> escrituras = List.of(
                put_(base + "/plano", delNorte, Map.of("ubicaciones",
                        List.of(Map.of("id", g3, "espacio", espacio(9, 0, 9, null))))),
                put_(base + "/medidas", delNorte, Map.of("ancho", 20, "alto", 4, "profundidad", 12)),
                delete_(base + "/medidas", delNorte),
                post_(base + "/ubicaciones", delNorte, Map.of("codigo", "X", "nombre", "Intrusa")),
                put_(base + "/ubicaciones/" + g3, delNorte, Map.of("nombre", "Cambiada")),
                patch_(base + "/ubicaciones/" + g3 + "/estado", delNorte, Map.of("activo", false)),
                patch_(base + "/ubicaciones/" + g3 + "/estado", delNorte, Map.of("activo", true)),
                // Sin acceso a la sede no se distingue si la ubicación existe.
                put_(base + "/ubicaciones/" + java.util.UUID.randomUUID(), delNorte, Map.of("nombre", "X")));
        for (Respuesta r : escrituras) {
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
            assertThat(r.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        }
        JsonNode p = plano(e.token(), "");
        assertThat(p.path("ubicaciones")).hasSize(1);
        JsonNode u = enPlano(p, g3).path("ubicacion");
        assertThat(u.path("nombre").asText()).isEqualTo("Góndola 3");
        assertThat(u.path("activo").asBoolean()).isTrue();
        assertThat(u.path("espacio").path("x").decimalValue()).isEqualByComparingTo("4");
        assertThat(p.path("medidas").isNull() || p.path("medidas").isMissingNode()).isTrue();

        // Un usuario con acceso total sigue pudiendo editar el almacén de CENTRO.
        assertThat(put_(base + "/medidas", e.token(), Map.of("ancho", 20, "alto", 4, "profundidad", 12)).estado())
                .isEqualTo(200);
        assertThat(put_(base + "/plano", e.token(), Map.of("ubicaciones",
                List.of(Map.of("id", g3, "espacio", espacio(9, 0, 9, null))))).estado()).isEqualTo(200);
        assertThat(put_(base + "/ubicaciones/" + g3, e.token(), Map.of("nombre", "Góndola tres")).estado())
                .isEqualTo(200);

        // En su propia sede sí puede.
        String almNorte = crear("/api/v1/almacenes", Map.of("codigo", "ALM-N", "nombre", "Norte", "tipo",
                "SECUNDARIO", "sedeId", norte));
        assertThat(post_("/api/v1/almacenes/" + almNorte + "/ubicaciones", delNorte,
                Map.of("codigo", "N1", "nombre", "Norte 1")).estado()).isEqualTo(201);
        assertThat(get_("/api/v1/inventario/almacenes/" + almNorte + "/plano", delNorte).estado()).isEqualTo(200);
    }
}
