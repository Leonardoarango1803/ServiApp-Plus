package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.CanalesDePrueba;

/** Tareas 3.1 a 3.9: contactos, conversaciones, bandeja, envíos, adjuntos, notas, ficha, horario y anonimización. */
class ConversacionesTest extends PruebaMesaAyuda {

    private String cliente(String prefijo, String nombre, String telefono) {
        return exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", prefijo + e.ruc().substring(4), "nombre", nombre, "telefono", telefono)), 201)
                .path("id").asText();
    }

    private static List<String> textosDeEventos(JsonNode detalle) {
        List<String> r = new ArrayList<>();
        detalle.path("historial").forEach(h -> r.add(h.path("tipo").asText() + ":" + h.path("detalle").asText()));
        return r;
    }

    @Test
    void contactoSeVinculaSoloConUnClienteUnicoYAMano() {
        whatsappActivo();
        String ana = cliente("4", "Ana Torres", "987 111 222");
        cliente("5", "Luis Pérez", "+51 987 333 444");
        cliente("6", "Luisa Pérez", "987333444");

        String c1 = escribe("51987111222", "Anita", "Hola");
        JsonNode contacto = conversacion(c1).path("conversacion").path("contacto");
        assertThat(contacto.path("clienteId").asText()).isEqualTo(ana);
        assertThat(contacto.path("nombre").asText()).isEqualTo("Anita");

        String c2 = escribe("51987333444", "Luis", "Hola");
        JsonNode contacto2 = conversacion(c2).path("conversacion").path("contacto");
        assertThat(contacto2.path("clienteId").isValueNode()).isFalse();
        String contactoId = contacto2.path("id").asText();
        JsonNode ficha = exigir(get_(MA + "/contactos/" + contactoId, e.token()), 200);
        assertThat(ficha.path("clientesSugeridos")).hasSize(2);

        // Vínculo manual, desvínculo y cliente creado desde el contacto.
        String luis = ficha.path("clientesSugeridos").get(0).path("id").asText();
        JsonNode vinculado = exigir(put_(MA + "/contactos/" + contactoId + "/cliente", e.token(),
                Map.of("clienteId", luis)), 200);
        assertThat(vinculado.path("cliente").path("cliente").path("id").asText()).isEqualTo(luis);
        exigir(put_(MA + "/contactos/" + contactoId + "/cliente", e.token(), Map.of()), 200);
        JsonNode creado = exigir(put_(MA + "/contactos/" + contactoId + "/cliente", e.token(),
                Map.of("tipoDocumento", "DNI", "numeroDocumento", "7" + e.ruc().substring(4))), 200);
        assertThat(creado.path("cliente").path("cliente").path("nombre").asText()).isEqualTo("Luis");
        assertThat(creado.path("cliente").path("cliente").path("telefono").asText()).isEqualTo("+51987333444");
        assertThat(textosDeEventos(conversacion(c2))).anyMatch(t -> t.startsWith("CLIENTE:Cliente creado"));
    }

    @Test
    void cicloDeLaConversacionYClienteQueVuelve() {
        whatsappActivo();
        Usuario luis = agente("Luis");
        String conv = escribe("51987111222", "Ana", "¿Tienen arroz?");
        assertThat(conversacion(conv).path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");

        responder(conv, luis.token(), "texto", "Sí, a S/ 5");
        JsonNode d = conversacion(conv);
        assertThat(d.path("conversacion").path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d.path("conversacion").path("asignadoA").asText()).isEqualTo(luis.id());
        assertThat(d.path("primeraRespuestaEn").isValueNode()).isTrue();
        assertThat(salientes(conv).get(0).path("usuario").asText()).isEqualTo("Luis");

        assertThat(escribe("51987111222", "Ana", "Mándame 2")).isEqualTo(conv);
        assertThat(conversacion(conv).path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");

        exigir(patch_(CONV + "/" + conv + "/estado", luis.token(), Map.of("estado", "RESUELTA")), 200);
        Respuesta resuelta = patch_(CONV + "/" + conv + "/estado", luis.token(), Map.of("estado", "ABIERTA"));
        assertThat(resuelta.estado()).isEqualTo(409);
        assertThat(resuelta.codigo()).isEqualTo("CONVERSACION_RESUELTA");

        String nueva = escribe("51987111222", "Ana", "Hola de nuevo");
        assertThat(nueva).isNotEqualTo(conv);
        JsonNode n = conversacion(nueva);
        assertThat(n.path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");
        assertThat(n.path("conversacion").path("asignadoA").isValueNode()).isFalse();
        String contacto = n.path("conversacion").path("contacto").path("id").asText();
        JsonNode ficha = exigir(get_(MA + "/contactos/" + contacto, e.token()), 200);
        assertThat(ficha.path("conversaciones")).hasSize(2);
        assertThat(textosDeEventos(conversacion(conv))).contains("CREADA:Conversación nueva por WHATSAPP")
                .anyMatch(t -> t.startsWith("ASIGNACION:Tomada por Luis"))
                .anyMatch(t -> t.equals("ESTADO:ABIERTA → RESUELTA"));
    }

    @Test
    void bandejaPorRolTomaSimultaneaYReasignacion() throws Exception {
        whatsappActivo();
        Usuario luis = agente("Luis");
        Usuario carmen = agente("Carmen");
        Usuario sofia = supervisor("Sofia");
        String c1 = escribe("51987111222", "Ana", "Hola");
        String c2 = escribe("51987333444", "Pedro", "Buenas");

        exigir(post_(CONV + "/" + c1 + "/asignacion", luis.token(), null), 200);
        JsonNode deCarmen = exigir(get_(CONV, carmen.token()), 200).path("conversaciones");
        assertThat(deCarmen).hasSize(1);
        assertThat(deCarmen.get(0).path("id").asText()).isEqualTo(c2);
        assertThat(get_(CONV + "/" + c1, carmen.token()).estado()).isEqualTo(403);
        Respuesta tomada = post_(CONV + "/" + c1 + "/asignacion", carmen.token(), null);
        assertThat(tomada.estado()).isEqualTo(409);
        assertThat(tomada.codigo()).isEqualTo("CONVERSACION_ASIGNADA");
        assertThat(exigir(get_(CONV, sofia.token()), 200).path("conversaciones")).hasSize(2);
        // Asignar a otro exige supervisar.
        assertThat(post_(CONV + "/" + c2 + "/asignacion", luis.token(), Map.of("usuarioId", carmen.id())).estado())
                .isEqualTo(403);

        // Dos usuarios toman a la vez la misma conversación: uno la toma, el otro recibe 409.
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> deLuis = () -> post_(CONV + "/" + c2 + "/asignacion", luis.token(), null).estado();
            Callable<Integer> deCarmenT = () -> post_(CONV + "/" + c2 + "/asignacion", carmen.token(), null).estado();
            Future<Integer> a = hilos.submit(deLuis);
            Future<Integer> b = hilos.submit(deCarmenT);
            assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(200, 409);
        } finally {
            hilos.shutdown();
        }

        // El supervisor reasigna y queda en el historial con su nombre.
        exigir(post_(CONV + "/" + c1 + "/asignacion", sofia.token(), Map.of("usuarioId", carmen.id())), 200);
        JsonNode d = conversacion(c1, carmen.token());
        assertThat(d.path("conversacion").path("asignado").asText()).isEqualTo("Carmen");
        JsonNode ultimo = d.path("historial").get(d.path("historial").size() - 1);
        assertThat(ultimo.path("detalle").asText()).isEqualTo("Reasignada de Luis a Carmen");
        assertThat(ultimo.path("usuario").asText()).isEqualTo("Sofia");

        // Filtros: texto y cambios desde un instante.
        assertThat(exigir(get_(CONV + "?texto=pedro", sofia.token()), 200).path("conversaciones")).hasSize(1);
        Thread.sleep(1100);
        String hasta = exigir(get_(CONV, sofia.token()), 200).path("hasta").asText();
        Thread.sleep(1100);
        escribe("51987333444", "Pedro", "¿Siguen ahí?");
        JsonNode cambios = exigir(ejecutar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(CONV)
                .param("cambiosDesde", hasta), sofia.token(), null), 200);
        assertThat(cambios.path("conversaciones")).hasSize(1);
        assertThat(cambios.path("conversaciones").get(0).path("ultimoMensaje").path("texto").asText())
                .isEqualTo("¿Siguen ahí?");
    }

    @Test
    void envioFallidoSeReintentaEnOrden() throws Exception {
        whatsappActivo();
        String conv = escribe("51987111222", "Ana", "Hola");
        meta.rechazosPendientes.set(1);
        responder(conv, e.token(), "texto", "uno");
        responder(conv, e.token(), "texto", "dos");
        responder(conv, e.token(), "texto", "tres");
        List<JsonNode> s = salientes(conv);
        assertThat(s.get(0).path("estado").asText()).isEqualTo("FALLIDO");
        assertThat(s.get(1).path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(s.get(2).path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(post_(CONV + "/" + conv + "/mensajes/" + s.get(1).path("id").asText() + "/reintento", e.token(),
                null).codigo()).isEqualTo("MENSAJE_NO_FALLIDO");

        exigir(post_(CONV + "/" + conv + "/mensajes/" + s.get(0).path("id").asText() + "/reintento", e.token(), null),
                200);
        assertThat(salientes(conv).get(0).path("estado").asText()).isEqualTo("ENVIADO");
        List<String> orden = new ArrayList<>();
        for (CanalesDePrueba.MetaDePrueba.Peticion p : meta.mensajes()) {
            orden.add(mapper.readTree(p.cuerpo()).path("text").path("body").asText());
        }
        assertThat(orden).containsExactly("uno", "dos", "tres", "uno");
    }

    @Test
    void adjuntosEntrantesYSalientes() throws Exception {
        whatsappActivo();
        byte[] foto = new byte[2 * 1024 * 1024];
        foto[0] = (byte) 0xFF;
        foto[1] = (byte) 0xD8;
        foto[2] = (byte) 0xFF;
        meta.medios.put("media-foto-1", new CanalesDePrueba.MetaDePrueba.Medio("image/jpeg", foto));
        assertThat(notificar(imagen("51987111222", "Ana", "media-foto-1", nuevoWamid(), OffsetDateTime.now())))
                .isEqualTo(200);
        String conv = conversacionDe("+51987111222");
        JsonNode m = conversacion(conv).path("mensajes").get(0);
        assertThat(m.path("tipo").asText()).isEqualTo("IMAGEN");
        assertThat(m.path("texto").asText()).isEqualTo("Así llegó");
        JsonNode adj = m.path("adjuntos").get(0);
        assertThat(adj.path("estado").asText()).isEqualTo("DESCARGADO");
        assertThat(adj.path("tipo").asText()).isEqualTo("image/jpeg");
        assertThat(adj.path("tamano").asLong()).isEqualTo(foto.length);

        Usuario luis = agente("Luis");
        var descarga = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get(MA + "/adjuntos/" + adj.path("id").asText()).header("Authorization", "Bearer " + luis.token()))
                .andReturn().getResponse();
        assertThat(descarga.getStatus()).isEqualTo(200);
        assertThat(descarga.getContentAsByteArray()).isEqualTo(foto);
        assertThat(descarga.getHeader("Content-Disposition")).startsWith("attachment");
        Usuario cajero = usuarioCon("Cajero", "VENTAS:VER");
        assertThat(get_(MA + "/adjuntos/" + adj.path("id").asText(), cajero.token()).estado()).isEqualTo(403);

        // Un adjunto que no se pudo descargar se reintenta en el proceso periódico.
        assertThat(notificar(imagen("51987111222", "Ana", "media-tarde", nuevoWamid(), OffsetDateTime.now())))
                .isEqualTo(200);
        JsonNode pendiente = conversacion(conv).path("mensajes").get(1).path("adjuntos").get(0);
        assertThat(pendiente.path("estado").asText()).isEqualTo("FALLIDO");
        meta.medios.put("media-tarde", new CanalesDePrueba.MetaDePrueba.Medio("image/jpeg", foto));
        assertThat(procesar(OffsetDateTime.now()).adjuntosReintentados()).isEqualTo(1);
        assertThat(conversacion(conv).path("mensajes").get(1).path("adjuntos").get(0).path("estado").asText())
                .isEqualTo("DESCARGADO");

        // Envío de un PNG y rechazo de un tipo no permitido o de un PDF muy grande.
        Respuesta png = adjuntar(conv, luis.token(), "catalogo.png", "image/png", png(40, 40));
        assertThat(png.estado()).as(png.cuerpo().toString()).isEqualTo(201);
        assertThat(meta.peticiones).anyMatch(p -> p.metodo().equals("SUBIR") && p.cuerpo().startsWith("image/png"));
        JsonNode envio = ultimoEnvio();
        assertThat(envio.path("type").asText()).isEqualTo("image");
        assertThat(envio.path("image").path("id").asText()).startsWith("media-subido-");
        assertThat(adjuntar(conv, luis.token(), "nota.txt", "text/plain", "hola".getBytes()).estado()).isEqualTo(400);
        byte[] pdf = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-1.7".getBytes(), 0, pdf, 0, 8);
        assertThat(adjuntar(conv, luis.token(), "grande.pdf", "application/pdf", pdf).estado()).isEqualTo(400);
        byte[] pdfOk = "%PDF-1.7\n%%EOF".getBytes();
        assertThat(adjuntar(conv, luis.token(), "boleta.pdf", "application/pdf", pdfOk).estado()).isEqualTo(201);
        JsonNode doc = ultimoEnvio();
        assertThat(doc.path("type").asText()).isEqualTo("document");
        assertThat(doc.path("document").path("filename").asText()).isEqualTo("boleta.pdf");
    }

    @Test
    void fichaConPedidoYDeudaNotasEtiquetasYRespuestasRapidas() throws Exception {
        whatsappActivo();
        // Cliente con saldo de 120.00 y un pedido web PENDIENTE con su teléfono.
        exigir(put_("/api/v1/parametros/PLAZO_CREDITO_DIAS", e.token(), Map.of("valor", "1")), 200);
        String arroz = producto("ARROZ", 3, 5, null, 500);
        String ana = cliente("4", "Ana Torres", "987111222");
        exigir(post_("/api/v1/ventas", e.token(), Map.of("clienteId", ana, "lineas",
                List.of(Map.of("productoId", arroz, "cantidad", 24)), "pagos", List.of(Map.of("medioPago",
                        "A_CUENTA", "monto", 120)))), 201);
        tiendaLista(arroz);
        String numero = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 10,
                "telefono", "+51987111222", "nombre", "Ana")).path("numero").asText();

        String conv = escribe("51987111222", "Ana", "Hola, quiero consultar por WEB-999999");
        assertThat(conversacion(conv).path("conversacion").path("pedidoRef").isValueNode()).isFalse();
        escribe("51987111222", "Ana", "Perdón, es el pedido " + numero);
        JsonNode d = conversacion(conv);
        assertThat(d.path("conversacion").path("pedidoRef").asText()).isEqualTo(numero);
        assertThat(textosDeEventos(d)).contains("PEDIDO_VINCULADO:" + numero);

        String contacto = d.path("conversacion").path("contacto").path("id").asText();
        JsonNode ficha = exigir(get_(MA + "/contactos/" + contacto, e.token()), 200);
        assertThat(ficha.path("cliente").path("saldo").decimalValue()).isEqualByComparingTo("120.00");
        assertThat(ficha.path("cliente").path("ultimasVentas")).hasSize(1);
        assertThat(ficha.path("pedidos").get(0).path("numero").asText()).isEqualTo(numero);
        assertThat(ficha.path("pedidos").get(0).path("estado").asText()).isEqualTo("PENDIENTE");

        // Nota interna: queda en la conversación y no se envía.
        int enviados = meta.mensajes().size();
        JsonNode nota = exigir(post_(CONV + "/" + conv + "/notas", e.token(),
                Map.of("texto", "Cliente frecuente, ofrecer descuento")), 201);
        assertThat(nota.path("direccion").asText()).isEqualTo("NOTA");
        assertThat(meta.mensajes()).hasSize(enviados);
        assertThat(conversacion(conv).path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");

        // Etiquetas.
        String vip = exigir(post_(MA + "/etiquetas", e.token(), Map.of("nombre", "VIP", "color", "#AA8800")), 201)
                .path("id").asText();
        assertThat(post_(MA + "/etiquetas", e.token(), Map.of("nombre", "vip")).codigo()).isEqualTo("ETIQUETA_EXISTENTE");
        exigir(put_(CONV + "/" + conv + "/etiquetas/" + vip, e.token(), null), 200);
        JsonNode filtrada = exigir(get_(CONV + "?etiquetaId=" + vip, e.token()), 200).path("conversaciones");
        assertThat(filtrada).hasSize(1);
        assertThat(textos(filtrada.get(0).path("etiquetas"))).containsExactly("VIP");
        exigir(delete_(CONV + "/" + conv + "/etiquetas/" + vip, e.token()), 200);
        assertThat(exigir(get_(CONV + "?etiquetaId=" + vip, e.token()), 200).path("conversaciones")).isEmpty();

        // Respuesta rápida con variables; sin pedido falta {pedido}.
        exigir(post_(MA + "/respuestas-rapidas", e.token(), Map.of("atajo", "gracias",
                "texto", "Gracias {nombre}, tu pedido {pedido} va en camino")), 201);
        assertThat(post_(MA + "/respuestas-rapidas", e.token(), Map.of("atajo", "/x", "texto", "Hola {apellido}"))
                .estado()).isEqualTo(400);
        responder(conv, e.token(), "respuestaRapida", "/gracias");
        assertThat(ultimoEnvio().path("text").path("body").asText())
                .isEqualTo("Gracias Ana, tu pedido " + numero + " va en camino");
        String otra = escribe("51987555666", "Rosa", "Hola");
        Respuesta sinPedido = post_(CONV + "/" + otra + "/mensajes", e.token(), Map.of("respuestaRapida", "/gracias"));
        assertThat(sinPedido.estado()).isEqualTo(422);
        assertThat(sinPedido.codigo()).isEqualTo("VARIABLE_SIN_VALOR");
        assertThat(sinPedido.texto("variable")).isEqualTo("pedido");
    }

    @Test
    void horarioMensajesAutomaticosYCierreAutomatico() {
        whatsappActivo();
        horarioDeTienda();
        exigir(patch_(MA + "/configuracion", e.token(), Map.of("mensajeBienvenida", "¡Bienvenido a la tienda!",
                "mensajeFuera", "Atendemos de 8:00 a 19:00; te respondemos mañana", "diasCierre", 3)), 200);

        OffsetDateTime noche = ultimaHora(20, 30);
        String conv = escribe("51987111222", "Ana", "¿Siguen abiertos?", noche);
        List<JsonNode> autos = salientes(conv);
        assertThat(autos).hasSize(2);
        assertThat(autos).allMatch(m -> m.path("automatico").asBoolean());
        assertThat(autos.get(0).path("texto").asText()).isEqualTo("¡Bienvenido a la tienda!");
        assertThat(autos.get(1).path("texto").asText()).startsWith("Atendemos de 8:00");
        JsonNode d = conversacion(conv);
        assertThat(d.path("conversacion").path("fueraDeHorario").asBoolean()).isTrue();
        assertThat(d.path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");
        assertThat(d.path("conversacion").path("asignadoA").isValueNode()).isFalse();
        assertThat(d.path("primeraRespuestaEn").isValueNode()).isFalse();
        assertThat(textosDeEventos(d)).contains("AUTOMATICO:Mensaje de bienvenida", "AUTOMATICO:Mensaje fuera de horario");

        // Otro mensaje fuera de horario en menos de 12 horas no repite el aviso.
        escribe("51987111222", "Ana", "¿Hola?", noche.plusMinutes(10));
        assertThat(salientes(conv)).hasSize(2);

        // En horario solo llega la bienvenida a un contacto nuevo.
        String otra = escribe("51987333444", "Luis", "Hola", ultimaHora(12, 0));
        assertThat(salientes(otra)).hasSize(1);
        assertThat(conversacion(otra).path("conversacion").path("fueraDeHorario").asBoolean()).isFalse();

        // Cierre automático de la PENDIENTE después de los días configurados.
        responder(conv, e.token(), "texto", "Hola Ana, sí abrimos");
        responder(otra, e.token(), "texto", "Hola Luis");
        sqlEmpresa("UPDATE conversacion SET pendiente_desde = now() - interval '4 days' WHERE id = '" + conv + "'");
        assertThat(procesar(OffsetDateTime.now()).conversacionesResueltas()).isEqualTo(1);
        JsonNode cerrada = conversacion(conv);
        assertThat(cerrada.path("conversacion").path("estado").asText()).isEqualTo("RESUELTA");
        assertThat(cerrada.path("cierreAutomatico").asBoolean()).isTrue();
        assertThat(conversacion(otra).path("conversacion").path("estado").asText()).isEqualTo("PENDIENTE");
    }

    @Test
    void anonimizacionBorraLosDatosYConservaLasMetricas() throws Exception {
        whatsappActivo();
        byte[] foto = new byte[1024];
        foto[0] = (byte) 0xFF;
        foto[1] = (byte) 0xD8;
        foto[2] = (byte) 0xFF;
        meta.medios.put("media-dni", new CanalesDePrueba.MetaDePrueba.Medio("image/jpeg", foto));
        String conv = escribe("51987111222", "Ana Torres", "Mi DNI es 44556677");
        assertThat(notificar(imagen("51987111222", "Ana Torres", "media-dni", nuevoWamid(), OffsetDateTime.now())))
                .isEqualTo(200);
        responder(conv, e.token(), "texto", "Gracias Ana");
        String contacto = conversacion(conv).path("conversacion").path("contacto").path("id").asText();
        String adjunto = conversacion(conv).path("mensajes").get(1).path("adjuntos").get(0).path("id").asText();
        String ruta = filas(baseDe(e.id()), "SELECT ruta FROM adjunto_atencion WHERE id = '" + adjunto + "'").get(0)
                .get("ruta").toString();
        JsonNode antes = exigir(get_(MA + "/metricas", e.token()), 200);

        Usuario luis = agente("Luis");
        assertThat(post_(MA + "/contactos/" + contacto + "/anonimizacion", luis.token(), null).estado())
                .isEqualTo(403);
        JsonNode ficha = exigir(post_(MA + "/contactos/" + contacto + "/anonimizacion", e.token(), null), 200);
        assertThat(ficha.path("nombre").asText()).isEqualTo("Contacto anonimizado");
        assertThat(ficha.path("telefono").isValueNode()).isFalse();
        assertThat(ficha.path("anonimizado").asBoolean()).isTrue();
        JsonNode d = conversacion(conv);
        d.path("mensajes").forEach(m -> assertThat(m.path("texto").isValueNode()).isFalse());
        assertThat(d.path("mensajes").get(1).path("adjuntos").get(0).path("estado").asText()).isEqualTo("BORRADO");
        assertThat(d.toString()).doesNotContain("44556677").doesNotContain("Ana Torres");
        assertThat(get_(MA + "/adjuntos/" + adjunto, e.token()).estado()).isEqualTo(404);
        assertThat(filas(baseDe(e.id()), "SELECT count(*) AS n FROM adjunto_atencion WHERE ruta = '" + ruta + "'")
                .get(0).get("n").toString()).isEqualTo("0");

        JsonNode despues = exigir(get_(MA + "/metricas", e.token()), 200);
        assertThat(despues.path("conversaciones")).isEqualTo(antes.path("conversaciones"));
        assertThat(despues.path("mensajes")).isEqualTo(antes.path("mensajes"));

        // El mismo teléfono vuelve a escribir: es un contacto nuevo.
        String nueva = escribe("51987111222", "Ana", "Hola otra vez");
        assertThat(conversacion(nueva).path("conversacion").path("contacto").path("id").asText())
                .isNotEqualTo(contacto);
    }

    /** Cambio limitar-ventas-por-sede: la ficha muestra las ventas y la deuda de las sedes del usuario. */
    @Test
    void laFichaSoloTraeVentasDeMisSedes() {
        String centro = sedeCentral();
        String norte = sedeNorte();
        String delNorte = usuarioDeSedes("nora", norte);
        String polo = producto("POLO-F", 10, 1, null, 1000);
        surtir(polo, norte, 1000, 10);
        String ana = cliente("4", "Ana Torres", "987 111 222");
        String deNorte = aCuenta(ana, polo, norte, 100);
        // Seis ventas más nuevas en CENTRO: las de NORTE se filtran antes de tomar las últimas cinco.
        for (int i = 0; i < 6; i++) aCuenta(ana, polo, centro, 50);
        whatsappActivo();
        String contacto = conversacion(escribe("51987111222", "Ana", "Hola")).path("conversacion").path("contacto")
                .path("id").asText();

        JsonNode mia = exigir(get_(MA + "/contactos/" + contacto, delNorte), 200).path("cliente");
        assertThat(mia.path("saldo").decimalValue()).isEqualByComparingTo("100");
        assertThat(mia.path("ultimasVentas")).hasSize(1);
        assertThat(mia.path("ultimasVentas").get(0).path("id").asText()).isEqualTo(deNorte);
        JsonNode toda = exigir(get_(MA + "/contactos/" + contacto, e.token()), 200).path("cliente");
        assertThat(toda.path("saldo").decimalValue()).isEqualByComparingTo("400");
        assertThat(toda.path("ultimasVentas")).hasSize(5);
    }

    private String aCuenta(String cliente, String producto, String sede, int monto) {
        return exigir(post_("/api/v1/ventas", e.token(), Map.of("sedeId", sede, "clienteId", cliente, "lineas",
                List.of(Map.of("productoId", producto, "cantidad", monto)), "pagos",
                List.of(Map.of("medioPago", "A_CUENTA", "monto", monto)))), 201).path("id").asText();
    }
}
