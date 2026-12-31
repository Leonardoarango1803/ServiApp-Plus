package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 6.1 a 6.5: registro, contenido, llegada, gastos, conteo, visto bueno, ingreso al stock y anulación. */
class RecepcionesTest extends PruebaCompras {

    private static Map<String, Object> encomienda(Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.putIfAbsent("origen", "ENCOMIENDA");
        m.putIfAbsent("agencia", "SHALOM");
        m.putIfAbsent("lugarEntrega", "TIENDA");
        return m;
    }

    private static Map<String, Object> manual(String descripcion, Object cantidad, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("descripcion", descripcion);
        m.put("cantidad", cantidad);
        return m;
    }

    private JsonNode contar(String id, List<Map<String, Object>> lineas, List<Map<String, Object>> noEsperadas,
                            String token) {
        return exigir(put_("/api/v1/compras/recepciones/" + id + "/conteo", token,
                mapa("lineas", lineas, "noEsperadas", noEsperadas)), 200);
    }

    private static Map<String, Object> conteo(JsonNode linea, String partes) {
        return Map.of("lineaId", linea.path("id").asText(), "partes", partes);
    }

    private JsonNode accion(String id, String accion, Object cuerpo) {
        return exigir(post_("/api/v1/compras/recepciones/" + id + "/" + accion, e.token(), cuerpo), 200);
    }

    @Test
    void registroDeEncomiendaYEntregaDirecta() {
        Respuesta sinAgencia = post_("/api/v1/compras/recepciones", e.token(), Map.of("origen", "ENCOMIENDA",
                "lugarEntrega", "TERMINAL"));
        assertThat(sinAgencia.estado()).isEqualTo(400);
        assertThat(sinAgencia.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("agencia");

        JsonNode r = recibir(encomienda("lugarEntrega", "TERMINAL", "guia", "0045-778812", "bultos", 3,
                "lineas", List.of(manual("Polo", 10))));
        assertThat(r.path("numero").asText()).isEqualTo("R-0001");
        assertThat(r.path("estado").asText()).isEqualTo("EN_CAMINO");
        assertThat(r.path("agenciaNombre").asText()).isEqualTo("Shalom");
        assertThat(r.path("guia").asText()).isEqualTo("0045-778812");
        assertThat(r.path("bultosEnviados").asInt()).isEqualTo(3);
        assertThat(r.path("almacenId").asText()).isEqualTo(tienda);

        String rosita = proveedor("Confecciones Rosita");
        JsonNode directa = recibir(mapa("origen", "ENTREGA_DIRECTA", "proveedorId", rosita,
                "lineas", List.of(manual("Short", 5))));
        assertThat(directa.path("numero").asText()).isEqualTo("R-0002");
        assertThat(directa.path("estado").asText()).isEqualTo("RECIBIDA");
        assertThat(directa.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
    }

    @Test
    void contenidoDesdeComprasYLineasManuales() {
        String rosita = proveedor("Confecciones Rosita");
        JsonNode dueno = comprarOk(mapa("pagos", List.of(pagoCompra("EXTERNO", 1840, "medio", "Dinero del dueño")),
                "lineas", List.of(lineaCompra("Polo negro varón", 80, 9.50), lineaCompra("Polo blanco varón", 120, 9))));
        JsonNode deRosita = comprarOk(mapa("proveedorId", rosita, "lineas",
                List.of(lineaCompra("Polera dama", 35, 22))));
        JsonNode r = recibir(encomienda("compras", List.of(dueno.path("id").asText(), deRosita.path("id").asText())));
        assertThat(r.path("lineas")).hasSize(3);
        JsonNode blanco = lineaRecepcion(r, "Polo blanco varón");
        assertThat(d(blanco.path("cantidadEsperada"))).isEqualByComparingTo("120");
        assertThat(d(blanco.path("costoUnitario"))).isEqualByComparingTo("9");
        assertThat(r.path("compras")).hasSize(2);
        assertThat(exigir(get_("/api/v1/compras/" + dueno.path("id").asText(), e.token()), 200)
                .path("recepcion").asText()).isEqualTo("R-0001");

        Respuesta otra = post_("/api/v1/compras/recepciones", e.token(), encomienda("compras",
                List.of(dueno.path("id").asText())));
        assertThat(otra.estado()).isEqualTo(409);

        JsonNode aMano = recibir(encomienda("lineas", List.of(manual("Camisa varón", 20),
                manual("Polo negro varón", 80))));
        assertThat(aMano.path("lineas")).hasSize(2);
        JsonNode camisa = lineaRecepcion(aMano, "Camisa varón");
        assertThat(d(camisa.path("cantidadEsperada"))).isEqualByComparingTo("20");
        assertThat(camisa.path("costoUnitario").isMissingNode() || camisa.path("costoUnitario").isNull()).isTrue();

        // Al anular la recepción sus compras quedan libres para otra
        JsonNode anulada = accion(r.path("id").asText(), "anulacion", Map.of("motivo", "Duplicada"));
        assertThat(anulada.path("estado").asText()).isEqualTo("ANULADA");
        JsonNode nueva = recibir(encomienda("compras", List.of(dueno.path("id").asText())));
        assertThat(nueva.path("lineas")).hasSize(2);
    }

    @Test
    void llegadaTerminalTiendaBultosYGastos() {
        modoVentas("DETALLADO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 200);
        String angel = empleado("Ángel", "41000001");
        JsonNode r = recibir(encomienda("lugarEntrega", "TERMINAL", "bultos", 3, "lineas", List.of(manual("Polo", 10))));
        String id = r.path("id").asText();
        Respuesta directa = post_("/api/v1/compras/recepciones/" + id + "/llegada-tienda", e.token(), Map.of());
        assertThat(directa.estado()).isEqualTo(422);

        JsonNode terminal = accion(id, "llegada-terminal", Map.of());
        assertThat(terminal.path("estado").asText()).isEqualTo("EN_TERMINAL");
        exigir(post_("/api/v1/compras/recepciones/" + id + "/gastos", e.token(), Map.of("categoria",
                "PASAJES_MERCADERIA", "monto", 6, "cajaId", caja, "empleadoId", angel, "nota", "Ida y vuelta")), 201);
        exigir(post_("/api/v1/compras/recepciones/" + id + "/gastos", e.token(), Map.of("categoria", "ENCOMIENDA",
                "monto", 30, "cajaId", caja, "nota", "Flete en el terminal")), 201);
        Respuesta retiro = post_("/api/v1/compras/recepciones/" + id + "/gastos", e.token(), Map.of("categoria",
                "RETIRO_DUENO", "monto", 10, "cajaId", caja));
        assertThat(retiro.estado()).isEqualTo(400);
        assertThat(retiro.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("categoria");

        JsonNode tienda = accion(id, "llegada-tienda", Map.of("recibidoPor", "Ángel", "bultosRecibidos", 2));
        assertThat(tienda.path("estado").asText()).isEqualTo("RECIBIDA");
        assertThat(tienda.path("llegadaTerminalEn").asText()).isNotBlank();
        assertThat(tienda.path("llegadaTiendaEn").asText()).isNotBlank();
        assertThat(tienda.path("recibidoPor").asText()).isEqualTo("Ángel");
        assertThat(tienda.path("bultosFaltantes").asInt()).isEqualTo(1);
        assertThat(tienda.path("historial").findValuesAsText("tipo")).contains("EN_CAMINO", "EN_TERMINAL", "RECIBIDA",
                "DIFERENCIA_BULTOS");
        assertThat(tienda.path("gastos")).hasSize(2);
        assertThat(d(tienda.path("costo").path("gastos"))).isEqualByComparingTo("36");

        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("164");
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("GASTO"))).isEqualByComparingTo("36");
        assertThat(d(s.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("36");
        long ligados = 0;
        for (JsonNode m : s.path("movimientos")) {
            if (m.path("referenciaId").asText().equals(id)) ligados++;
        }
        assertThat(ligados).isEqualTo(2);

        // Anular un gasto devuelve el dinero a la caja
        String gasto = tienda.path("gastos").get(1).path("id").asText();
        JsonNode sinGasto = exigir(post_("/api/v1/compras/recepciones/gastos/" + gasto + "/anulacion", e.token(),
                Map.of("motivo", "Se pagó dos veces", "cajaId", caja)), 200);
        assertThat(d(sinGasto.path("costo").path("gastos"))).isEqualByComparingTo("6");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("194");
    }

    @Test
    void conteoACiegasComparacionObservacionYAprobacion() {
        String polo = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-BL",
                "nombre", "Polo blanco varón", "unidad", "UND", "costo", 10, "precio", 20)), 201).path("id").asText();
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", polo, "cantidad", 6, "costoUnitario", 10))));
        String camisa = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "CAM-VA",
                "nombre", "Camisa varón", "unidad", "UND", "costo", 25, "precio", 50)), 201).path("id").asText();
        JsonNode compra = comprarOk(mapa("pagos", List.of(pagoCompra("EXTERNO", 1520, "medio", "Dinero del dueño")),
                "lineas", List.of(lineaCompra(null, 120, 9, "productoId", polo),
                        lineaCompra("Polos deportivos dama", 26, 10), lineaCompra("Shorts varón", 18, 10))));
        JsonNode r = recibir(encomienda("compras", List.of(compra.path("id").asText()),
                "lineas", List.of(manual(null, 20, "productoId", camisa))));
        String id = r.path("id").asText();
        accion(id, "llegada-tienda", Map.of());

        // El cajero solo recibe: no ve lo esperado
        String cajero = usuario("Cajero", Set.of("COMPRAS:RECIBIR"));
        JsonNode ciego = recepcion(id, cajero);
        assertThat(ciego.path("conteoACiegas").asBoolean()).isTrue();
        assertThat(ciego.path("lineas").get(0).path("cantidadEsperada").isMissingNode()).isTrue();
        assertThat(ciego.path("comparacion").isMissingNode()).isTrue();
        assertThat(recepcion(id, e.token()).path("lineas").get(0).path("cantidadEsperada").isMissingNode()).isFalse();

        JsonNode blanco = lineaRecepcion(r, "Polo blanco varón");
        JsonNode dep = lineaRecepcion(r, "Polos deportivos dama");
        JsonNode shorts = lineaRecepcion(r, "Shorts varón");
        JsonNode cam = lineaRecepcion(r, "Camisa varón");
        Respuesta mal = put_("/api/v1/compras/recepciones/" + id + "/conteo", cajero,
                Map.of("lineas", List.of(conteo(dep, "12+-3"))));
        assertThat(mal.estado()).isEqualTo(400);
        assertThat(mal.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("lineas[0].partes");

        JsonNode contado = contar(id, List.of(conteo(blanco, "60+54"), conteo(dep, "12+14"), conteo(shorts, "8+5+5"),
                conteo(cam, "20")), List.of(Map.of("descripcion", "Short playero dama", "partes", "4")), cajero);
        assertThat(d(lineaRecepcion(contado, "Polos deportivos dama").path("cantidadContada"))).isEqualByComparingTo("26");
        assertThat(lineaRecepcion(contado, "Polos deportivos dama").path("partes").asText()).isEqualTo("12+14");
        assertThat(d(lineaRecepcion(contado, "Shorts varón").path("cantidadContada"))).isEqualByComparingTo("18");
        JsonNode playero = lineaRecepcion(contado, "Short playero dama");
        assertThat(playero.path("esperada").asBoolean()).isFalse();
        assertThat(d(playero.path("cantidadContada"))).isEqualByComparingTo("4");

        JsonNode porAprobar = exigir(post_("/api/v1/compras/recepciones/" + id + "/conteo/fin", cajero, null), 200);
        assertThat(porAprobar.path("estado").asText()).isEqualTo("POR_APROBAR");
        // Terminado el conteo, el cajero ya ve la comparación
        assertThat(porAprobar.path("conteoACiegas").asBoolean()).isFalse();

        JsonNode dueno = recepcion(id, e.token());
        JsonNode lb = lineaRecepcion(dueno, "Polo blanco varón");
        assertThat(lb.path("comparacion").asText()).isEqualTo("FALTANTE");
        assertThat(d(lb.path("diferencia"))).isEqualByComparingTo("-6");
        assertThat(lineaRecepcion(dueno, "Shorts varón").path("comparacion").asText()).isEqualTo("COMPLETA");
        assertThat(lineaRecepcion(dueno, "Short playero dama").path("comparacion").asText()).isEqualTo("NO_ESPERADA");
        assertThat(dueno.path("comparacion").path("completa").asBoolean()).isFalse();
        assertThat(dueno.path("comparacion").path("faltantes").asInt()).isEqualTo(1);

        JsonNode observada = accion(id, "observacion", Map.of("nota", "Vuelvan a contar los polos blancos, mandé 120"));
        assertThat(observada.path("estado").asText()).isEqualTo("RECIBIDA");
        assertThat(observada.path("historial").findValuesAsText("nota"))
                .contains("Vuelvan a contar los polos blancos, mandé 120");
        assertThat(post_("/api/v1/compras/recepciones/" + id + "/aprobacion", e.token(), null).estado())
                .isEqualTo(422);
        contar(id, List.of(conteo(blanco, "60+54")), null, cajero);
        exigir(post_("/api/v1/compras/recepciones/" + id + "/conteo/fin", cajero, null), 200);

        // El cajero no aprueba
        assertThat(post_("/api/v1/compras/recepciones/" + id + "/aprobacion", cajero, null).estado()).isEqualTo(403);
        JsonNode aprobada = accion(id, "aprobacion", Map.of("faltantesALista", List.of(blanco.path("id").asText())));
        assertThat(aprobada.path("estado").asText()).isEqualTo("APROBADA");
        assertThat(aprobada.path("aprobadoPor").asText()).isNotBlank();
        String movimiento = aprobada.path("movimientoInventarioId").asText();
        assertThat(movimiento).isNotBlank();

        // Stock: 6 + 114 polos a 9.00 y 20 camisas al costo vigente 25.00; lo no vinculado no mueve stock
        assertThat(d(stock(polo).path("total"))).isEqualByComparingTo("120");
        assertThat(d(stock(camisa).path("total"))).isEqualByComparingTo("20");
        JsonNode kardex = get_("/api/v1/inventario/productos/" + polo + "/kardex", e.token()).cuerpo();
        JsonNode ultima = kardex.get(kardex.size() - 1);
        assertThat(ultima.path("motivo").asText()).isEqualTo("COMPRA");
        assertThat(ultima.path("documentoRef").asText()).isEqualTo("R-0001");
        assertThat(d(ultima.path("costoUnitario"))).isEqualByComparingTo("9");
        assertThat(d(ultima.path("costoPromedio"))).isEqualByComparingTo("9.05");
        JsonNode kc = get_("/api/v1/inventario/productos/" + camisa + "/kardex", e.token()).cuerpo();
        assertThat(d(kc.get(kc.size() - 1).path("costoUnitario"))).isEqualByComparingTo("25");
        JsonNode mov = exigir(get_("/api/v1/inventario/movimientos/" + movimiento, e.token()), 200);
        assertThat(mov.path("lineas")).hasSize(2);

        // Aprobar dos veces no vuelve a sumar stock
        accion(id, "aprobacion", null);
        assertThat(d(stock(polo).path("total"))).isEqualByComparingTo("120");

        // El faltante pasa a la lista ligado a la recepción
        JsonNode l = linea(lista(), "Polo blanco varón");
        assertThat(d(l.path("cantidad"))).isEqualByComparingTo("6");
        assertThat(l.path("recepcionId").asText()).isEqualTo(id);
        assertThat(l.path("productoId").asText()).isEqualTo(polo);

        // Aprobada no se anula, ni su compra
        Respuesta anular = post_("/api/v1/compras/recepciones/" + id + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        assertThat(anular.estado()).isEqualTo(422);
        Respuesta anularCompra = post_("/api/v1/compras/" + compra.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        assertThat(anularCompra.estado()).isEqualTo(422);
        assertThat(anularCompra.codigo()).isEqualTo("COMPRA_INGRESADA");
    }

    @Test
    void aprobacionAutomaticaCostoYPorLlegar() {
        assertThat(put_("/api/v1/parametros/APROBACION_RECEPCION", e.token(), Map.of("valor", "false")).estado())
                .isEqualTo(200);
        JsonNode compra = comprarOk(mapa("pagos", List.of(pagoCompra("EXTERNO", 1840, "medio", "Dinero del dueño")),
                "lineas", List.of(lineaCompra("Polo negro varón", 80, 9.50), lineaCompra("Polo blanco varón", 120, 9))));
        JsonNode r = recibir(mapa("origen", "ENTREGA_DIRECTA", "compras", List.of(compra.path("id").asText())));
        String id = r.path("id").asText();
        String caja = caja("CAJA-1");
        abrirOk(e.token(), caja, 100);
        exigir(post_("/api/v1/compras/recepciones/" + id + "/gastos", e.token(), Map.of("categoria", "ENCOMIENDA",
                "monto", 36, "cajaId", caja)), 201);
        contar(id, List.of(conteo(lineaRecepcion(r, "Polo negro varón"), "80"),
                conteo(lineaRecepcion(r, "Polo blanco varón"), "120")), null, e.token());
        JsonNode fin = accion(id, "conteo/fin", null);
        assertThat(fin.path("estado").asText()).isEqualTo("APROBADA");
        assertThat(fin.path("comparacion").path("completa").asBoolean()).isTrue();
        assertThat(d(fin.path("costo").path("mercaderia"))).isEqualByComparingTo("1840");
        assertThat(d(fin.path("costo").path("total"))).isEqualByComparingTo("1876");
        assertThat(d(fin.path("costo").path("gastoPorUnidad"))).isEqualByComparingTo("0.18");
        // Sin productos vinculados no hubo ingreso al stock
        assertThat(fin.path("movimientoInventarioId").isMissingNode()).isTrue();
        assertThat(fin.path("sinProducto")).hasSize(2);

        JsonNode enCamino = recibir(encomienda("guia", "G-1", "lineas", List.of(manual("Blusa", 3))));
        JsonNode terminal = recibir(encomienda("guia", "G-2", "lugarEntrega", "TERMINAL",
                "lineas", List.of(manual("Jean", 3))));
        accion(terminal.path("id").asText(), "llegada-terminal", null);
        JsonNode porLlegar = exigir(get_("/api/v1/compras/recepciones?porLlegar=true", e.token()), 200);
        assertThat(porLlegar.path("contenido")).hasSize(2);
        assertThat(porLlegar.path("contenido").findValuesAsText("estado")).containsExactlyInAnyOrder("EN_CAMINO",
                "EN_TERMINAL");
        assertThat(porLlegar.path("contenido").findValuesAsText("guia")).containsExactlyInAnyOrder("G-1", "G-2");
        assertThat(porLlegar.path("contenido").get(0).path("agenciaNombre").asText()).isEqualTo("Shalom");
        assertThat(enCamino.path("fecha").asText()).isNotBlank();
    }

    @Test
    void fechaEsperadaDeLlegada() {
        java.time.LocalDate hoy = pe.gestion.compartido.tiempo.Fechas.hoy();
        JsonNode r = recibir(encomienda("lugarEntrega", "TERMINAL", "llegadaEsperada", hoy.plusDays(3).toString()));
        String id = r.path("id").asText();
        assertThat(r.path("llegadaEsperada").asText()).isEqualTo(hoy.plusDays(3).toString());
        assertThat(recepcion(id, e.token()).path("llegadaEsperada").asText()).isEqualTo(hoy.plusDays(3).toString());

        String ruta = "/api/v1/compras/recepciones/" + id + "/llegada-esperada";
        assertThat(exigir(put_(ruta, e.token(), mapa("llegadaEsperada", hoy.plusDays(5).toString())), 200)
                .path("llegadaEsperada").asText()).isEqualTo(hoy.plusDays(5).toString());
        assertThat(recepcion(id, e.token()).path("historial").toString()).contains("LLEGADA_ESPERADA");
        assertThat(exigir(put_(ruta, e.token(), mapa("llegadaEsperada", null)), 200).path("llegadaEsperada")
                .asText(null)).isNull();

        // No antes de la fecha de la recepción, ni al registrarla ni al cambiarla.
        Respuesta antes = put_(ruta, e.token(), mapa("llegadaEsperada", hoy.minusDays(1).toString()));
        assertThat(antes.estado()).isEqualTo(400);
        assertThat(antes.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("llegadaEsperada");
        Respuesta alRegistrar = post_("/api/v1/compras/recepciones", e.token(),
                encomienda("llegadaEsperada", hoy.minusDays(1).toString()));
        assertThat(alRegistrar.estado()).isEqualTo(400);
        assertThat(alRegistrar.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("llegadaEsperada");

        // En el terminal todavía se puede cambiar; una vez en la tienda, no.
        accion(id, "llegada-terminal", Map.of());
        exigir(put_(ruta, e.token(), mapa("llegadaEsperada", hoy.toString())), 200);

        // Con permiso de registrar pero sin acceso a la sede, 403.
        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")), 201)
                .path("id").asText();
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Recibe norte",
                "permisos", Set.of("COMPRAS:RECIBIR"))), 201).path("id").asText();
        String correo = "norte" + e.ruc() + "@empresa.test";
        String usuario = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Norte",
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(norte),
                "sedePorDefectoId", norte)), 200);
        Respuesta ajena = put_(ruta, tokenEmpresa(correo, CLAVE, e.id()), mapa("llegadaEsperada", hoy.toString()));
        assertThat(ajena.estado()).isEqualTo(403);

        accion(id, "llegada-tienda", Map.of());
        Respuesta llego = put_(ruta, e.token(), mapa("llegadaEsperada", hoy.plusDays(1).toString()));
        assertThat(llego.estado()).isEqualTo(409);
        assertThat(recepcion(id, e.token()).path("llegadaEsperada").asText()).isEqualTo(hoy.toString());

        // Una entrega directa ya llegó: no lleva fecha esperada.
        Respuesta directa = post_("/api/v1/compras/recepciones", e.token(), mapa("origen", "ENTREGA_DIRECTA",
                "llegadaEsperada", hoy.toString()));
        assertThat(directa.estado()).isEqualTo(400);
    }
}
