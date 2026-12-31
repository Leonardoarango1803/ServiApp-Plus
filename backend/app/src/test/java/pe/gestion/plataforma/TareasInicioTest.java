package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.persistence.EntityManagerFactory;

/** Tareas de hoy del inicio (cambio tareas-y-agenda-del-inicio): calculadas de los módulos, por permiso y sede. */
class TareasInicioTest extends PruebaInicioTareas {

    @Autowired
    EntityManagerFactory emf;

    private static void estado(JsonNode t, String estado, long pendientes, long hechas) {
        assertThat(t).as("tarea").isNotNull();
        assertThat(t.path("estado").asText()).isEqualTo(estado);
        assertThat(t.path("pendientes").asLong()).isEqualTo(pendientes);
        assertThat(t.path("hechas").asLong()).isEqualTo(hechas);
    }

    @Test
    void abrirYCerrarLaCajaSinMontos() {
        String caja = caja("C1");
        Persona cajero = persona("Cajero", null, "CAJA:VER", "CAJA:OPERAR");
        Persona miron = persona("Miron", null, "CAJA:VER");

        Map<String, JsonNode> antes = tareas(cajero.token());
        estado(antes.get("ABRIR_CAJA"), "PENDIENTE", 1, 0);
        assertThat(antes).doesNotContainKey("CERRAR_CAJA");
        JsonNode vacio = tareasDe(miron.token());
        assertThat(vacio.path("total").asInt()).isZero();
        assertThat(vacio.path("tareas")).isEmpty();

        abrirOk(cajero.token(), caja, 100);
        JsonNode cuerpo = tareasDe(cajero.token());
        Map<String, JsonNode> despues = porCodigo(cuerpo);
        estado(despues.get("ABRIR_CAJA"), "HECHA", 0, 1);
        estado(despues.get("CERRAR_CAJA"), "PENDIENTE", 1, 0);
        assertThat(cuerpo.path("total").asInt()).isEqualTo(2);
        assertThat(cuerpo.path("hechas").asInt()).isEqualTo(1);
        assertThat(cuerpo.path("siguiente").path("codigo").asText()).isEqualTo("CERRAR_CAJA");
        // Sin montos ni lo que debe haber en el cajón.
        assertThat(cuerpo.toString()).doesNotContain("fondo", "esperado", "monto");

        // La caja de otra persona no es tarea de quien no tiene CAJA:SUPERVISAR.
        Persona cajera = persona("Cajera", null, "CAJA:VER", "CAJA:OPERAR");
        assertThat(tareas(cajera.token())).containsKey("ABRIR_CAJA").doesNotContainKey("CERRAR_CAJA");
        Persona supervisora = persona("Supervisora", null, "CAJA:OPERAR", "CAJA:SUPERVISAR");
        estado(tareas(supervisora.token()).get("CERRAR_CAJA"), "PENDIENTE", 1, 0);

        insertar("UPDATE caja_sesion SET estado = 'CERRADA', cerrada_en = now()");
        estado(tareas(cajero.token()).get("CERRAR_CAJA"), "HECHA", 0, 1);
    }

    @Test
    void trasladosPorSedeYVariosRoles() {
        String norte = nuevaSede("NORTE");
        traslado(sede, norte, "EN_TRANSITO");
        traslado(sede, norte, "EN_TRANSITO");
        Persona almacenero = persona("Almacenero", List.of(norte), "INVENTARIO:VER", "INVENTARIO:RECIBIR");

        JsonNode recibir = tareas(almacenero.token()).get("RECIBIR_TRASLADOS");
        estado(recibir, "PENDIENTE", 2, 0);
        assertThat(recibir.path("sede").asText()).isEqualTo("NORTE");
        assertThat(get_(TAREAS + "?sedeId=" + sede, almacenero.token()).codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        insertar("UPDATE traslado SET estado = 'RECIBIDO', recibido_en = now(), fecha_recepcion = current_date "
                + "WHERE id = (SELECT id FROM traslado LIMIT 1)");
        estado(tareas(almacenero.token()).get("RECIBIR_TRASLADOS"), "PENDIENTE", 1, 1);

        // La solicitud se atiende en la sede de origen.
        insertar("INSERT INTO solicitud_traslado (id, sede_solicitante_id, sede_origen_id, estado, creado_en) "
                + "VALUES (gen_random_uuid(), " + q(norte) + ", " + q(sede) + ", 'PENDIENTE', now())");
        assertThat(tareas(almacenero.token())).doesNotContainKey("ATENDER_SOLICITUDES");
        assertThat(codigos(e.token())).contains("ATENDER_SOLICITUDES@" + codigoSede(sede), "RECIBIR_TRASLADOS@NORTE");

        // Cajero y almacenero a la vez: las tareas de los dos roles, sin repetir.
        caja("C1");
        Persona mixta = personaConRoles("Mixta", List.of(sede, norte), rol("Cajero", "CAJA:OPERAR"),
                rol("Almacenero", "INVENTARIO:RECIBIR"));
        List<String> suyas = codigos(mixta.token());
        assertThat(suyas).contains("ABRIR_CAJA@" + codigoSede(sede), "RECIBIR_TRASLADOS@NORTE").doesNotHaveDuplicates()
                .noneMatch(c -> c.startsWith("ATENDER_SOLICITUDES"));
    }

    @Test
    void comprasConFechaEsperadaYModuloInactivo() {
        recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TIENDA",
                "llegadaEsperada", hoy().toString()));
        recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TIENDA"));
        String porContar = recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TIENDA"))
                .path("id").asText();
        String porAprobar = recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TIENDA"))
                .path("id").asText();
        insertar("UPDATE recepcion SET estado = 'RECIBIDA' WHERE id = " + q(porContar)
                + "; UPDATE recepcion SET estado = 'POR_APROBAR' WHERE id = " + q(porAprobar));
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId",
                proveedor("Textil Andina"), "sedeId", sede, "nota", "Saldo anterior", "monto", 100,
                "emision", hoy().minusDays(20).toString(), "vencimiento", hoy().minusDays(1).toString())), 201);
        anotar(e.token(), "descripcion", "Polo", "cantidad", 3);

        Map<String, JsonNode> admin = tareas(e.token());
        // La recepción sin fecha esperada no es tarea de hoy.
        estado(admin.get("RECIBIR_COMPRAS"), "PENDIENTE", 1, 0);
        estado(admin.get("CONTAR_RECIBIDO"), "PENDIENTE", 1, 0);
        estado(admin.get("APROBAR_RECIBIDO"), "PENDIENTE", 1, 0);
        estado(admin.get("PAGAR_PROVEEDORES"), "PENDIENTE", 1, 0);
        estado(admin.get("ENVIAR_LISTA_COMPRA"), "PENDIENTE", 1, 0);

        Persona recibe = persona("Recibe", null, "COMPRAS:VER", "COMPRAS:RECIBIR");
        assertThat(tareas(recibe.token()).keySet()).containsExactly("RECIBIR_COMPRAS", "CONTAR_RECIBIDO");

        exigir(patch_("/api/v1/modulos/COMPRAS", e.token(), Map.of("activo", false)), 200);
        assertThat(tareas(recibe.token())).isEmpty();
    }

    @Test
    void cobrosAsistenciaTurnosMensajesYComprobantes() {
        cuentaCobrar(sede, hoy().minusDays(2), 50);
        cuentaCobrar(sede, hoy().plusDays(5), 50);
        String empleado = empleadoConTurno(sede, null, hoy(),
                "(now() AT TIME ZONE 'America/Lima') - interval '1 hour'");
        empleadoConTurno(sede, null, hoy(), "(now() AT TIME ZONE 'America/Lima') + interval '1 hour'");
        insertar("INSERT INTO venta_por_emitir (venta_id, sede_id, tipo, motivo, fecha_venta, total, creado_en) "
                + "VALUES (gen_random_uuid(), " + q(sede) + ", 'BOLETA', 'SIN_SERIE', current_date, 20, now())");

        Map<String, JsonNode> admin = tareas(e.token());
        estado(admin.get("COBRAR_CLIENTES"), "PENDIENTE", 1, 0);
        // Solo quien ya empezó su turno.
        estado(admin.get("MARCAR_ASISTENCIA"), "PENDIENTE", 1, 0);
        estado(admin.get("RESOLVER_COMPROBANTES"), "PENDIENTE", 1, 0);
        boolean desdeElJueves = hoy().getDayOfWeek().compareTo(DayOfWeek.THURSDAY) >= 0;
        if (desdeElJueves) {
            estado(admin.get("ARMAR_TURNOS"), "PENDIENTE", 2, 0);
        } else {
            assertThat(admin).doesNotContainKey("ARMAR_TURNOS");
        }

        insertar("INSERT INTO asistencia (id, empleado_id, fecha, marca) VALUES (gen_random_uuid(), " + q(empleado)
                + ", " + q(hoy()) + ", 'COMPLETO')");
        estado(tareas(e.token()).get("MARCAR_ASISTENCIA"), "HECHA", 0, 1);

        // Mensajes: solo las conversaciones suyas o sin asignar cuyo último mensaje es del cliente.
        Persona atiende = persona("Atiende", null, "MESA_AYUDA:ATENDER");
        conversacion("'" + java.util.UUID.randomUUID() + "'", "ENTRANTE");
        conversacion("NULL", "ENTRANTE", "SALIENTE", "NOTA");
        assertThat(tareas(atiende.token())).doesNotContainKey("RESPONDER_MENSAJES");
        conversacion("NULL", "SALIENTE", "ENTRANTE", "NOTA");
        conversacion(q(atiende.id()), "ENTRANTE");
        JsonNode cuerpoMensajes = tareasDe(atiende.token());
        JsonNode mensajes = porCodigo(cuerpoMensajes).get("RESPONDER_MENSAJES");
        assertThat(mensajes).as(cuerpoMensajes.toString()).isNotNull();
        estado(mensajes, "PENDIENTE", 2, 0);
        assertThat(mensajes.path("sedeId").asText(null)).isNull();
    }

    private void conversacion(String asignadoA, String... direcciones) {
        StringBuilder s = new StringBuilder("WITH c AS (INSERT INTO conversacion (id, contacto_id, canal_id, estado, "
                + "asignado_a, primer_mensaje_en) VALUES (gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), "
                + "'ABIERTA', " + asignadoA + ", now()) RETURNING id, canal_id) "
                + "INSERT INTO mensaje_atencion (id, conversacion_id, canal_id, direccion, tipo, texto) ");
        for (int i = 0; i < direcciones.length; i++) {
            s.append(i == 0 ? "" : " UNION ALL ").append("SELECT gen_random_uuid(), c.id, c.canal_id, '").append(direcciones[i])
                    .append("', 'TEXTO', 'Hola' FROM c");
        }
        insertar(s.toString());
    }

    @Test
    void planBasicoSinNotificaciones() {
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = registrarPorPlataforma(tokenOperador(), ruc, "GENERAL", correo, "BASICO", false);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        aprovisionador.procesarPendientes();
        e = new EmpresaPrueba(r.id(), ruc, correo, tokenEmpresa(correo, CLAVE, r.id()));
        assertThat(get_("/api/v1/avisos", e.token()).estado()).isEqualTo(403);
        insertar("INSERT INTO producto (id, codigo, nombre, unidad, stock_minimo, activo) VALUES (gen_random_uuid(), "
                + "'P-001', 'Polo', 'UNIDAD', 5, TRUE)");
        estado(tareas(e.token()).get("REPONER_PRODUCTOS"), "PENDIENTE", 1, 0);
    }

    @Test
    void unaFuenteQueFallaNoTumbaLasDemas() {
        cuentaCobrar(sede, hoy(), 30);
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId",
                proveedor("Textil Andina"), "sedeId", sede, "nota", "Saldo anterior", "monto", 100,
                "emision", hoy().minusDays(20).toString(), "vencimiento", hoy().toString())), 201);
        sql(baseDe(e.id()), "ALTER TABLE documento_pagar RENAME TO documento_pagar_roto");
        try {
            JsonNode cuerpo = tareasDe(e.token());
            assertThat(cuerpo.path("incompletas").toString()).contains("COMPRAS");
            assertThat(porCodigo(cuerpo)).containsKey("COBRAR_CLIENTES").doesNotContainKey("PAGAR_PROVEEDORES");
        } finally {
            sql(baseDe(e.id()), "ALTER TABLE documento_pagar_roto RENAME TO documento_pagar");
        }
    }

    @Test
    void sinEmpresaSeleccionada() {
        String sinEmpresa = login(e.adminCorreo(), CLAVE).texto("tokenAcceso");
        assertThat(get_(TAREAS, sinEmpresa).estado()).isEqualTo(403);
        assertThat(get_(AGENDA, sinEmpresa).estado()).isEqualTo(403);
    }

    @Test
    void lasConsultasNoCrecenConLosDatos() {
        String norte = nuevaSede("NORTE");
        traslado(sede, norte, "EN_TRANSITO");
        cuentaCobrar(sede, hoy(), 10);
        Statistics estadisticas = emf.unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        try {
            tareasDe(e.token());
            estadisticas.clear();
            tareasDe(e.token());
            long pocas = estadisticas.getPrepareStatementCount();
            for (int i = 0; i < 25; i++) {
                traslado(sede, norte, "EN_TRANSITO");
                cuentaCobrar(sede, hoy().minusDays(i), 10);
            }
            estadisticas.clear();
            JsonNode cuerpo = tareasDe(e.token());
            assertThat(porCodigo(cuerpo).get("COBRAR_CLIENTES").path("pendientes").asLong()).isEqualTo(26);
            assertThat(estadisticas.getPrepareStatementCount()).isEqualTo(pocas);
        } finally {
            estadisticas.setStatisticsEnabled(false);
        }
    }
}
