package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.PruebaCompras;

/** Utilidades de las pruebas de tareas y agenda del inicio: personas con permisos y sedes, y datos por SQL. */
abstract class PruebaInicioTareas extends PruebaCompras {

    protected static final String TAREAS = "/api/v1/inicio/tareas";
    protected static final String AGENDA = "/api/v1/inicio/agenda";

    protected record Persona(String id, String token) {}

    /** Plan PRO: los mismos módulos que la prueba y cupo para varias personas. */
    @Override
    @org.junit.jupiter.api.BeforeEach
    protected void prepararEmpresa() {
        super.prepararEmpresa();
        Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isLessThan(300);
    }

    /** Una persona con un rol propio de esos permisos; con sedes, solo esas. */
    protected Persona persona(String nombre, List<String> sedes, String... permisos) {
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre,
                "permisos", Set.of(permisos))), 201).path("id").asText();
        return personaConRoles(nombre, sedes, rol);
    }

    protected Persona personaConRoles(String nombre, List<String> sedes, String... roles) {
        String correo = nombre.toLowerCase() + UUID.randomUUID().toString().substring(0, 6) + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", List.of(roles))), 201).path("id").asText();
        if (sedes != null) {
            exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", sedes,
                    "sedePorDefectoId", sedes.get(0))), 200);
        }
        return new Persona(id, tokenEmpresa(correo, CLAVE, e.id()));
    }

    protected String rol(String nombre, String... permisos) {
        return exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", Set.of(permisos))), 201)
                .path("id").asText();
    }

    protected String nuevaSede(String codigo) {
        return exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo)), 201)
                .path("id").asText();
    }

    protected String codigoSede(String id) {
        for (JsonNode s : exigir(get_("/api/v1/sedes?todas=true", e.token()), 200)) {
            if (id.equals(s.path("id").asText())) return s.path("codigo").asText();
        }
        throw new IllegalStateException("Sin sede " + id);
    }

    /** SQL en la base de la empresa, sin revisar llaves foráneas: los datos de prueba no necesitan sus dueños. */
    protected void insertar(String sentencias) {
        sql(baseDe(e.id()), "SET session_replication_role = replica; " + sentencias);
    }

    protected static LocalDate hoy() {
        return Fechas.hoy();
    }

    protected static LocalDate domingo() {
        return hoy().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    }

    protected static String q(Object valor) {
        return "'" + valor + "'";
    }

    /** Las tareas por {@code CODIGO} o {@code CODIGO@SEDE}, con su cuerpo. */
    protected JsonNode tareasDe(String token) {
        return exigir(get_(TAREAS, token), 200);
    }

    protected Map<String, JsonNode> porCodigo(JsonNode cuerpo) {
        Map<String, JsonNode> r = new LinkedHashMap<>();
        cuerpo.path("tareas").forEach(t -> r.put(t.path("codigo").asText(), t));
        return r;
    }

    protected Map<String, JsonNode> tareas(String token) {
        return porCodigo(tareasDe(token));
    }

    protected List<String> codigos(String token) {
        List<String> r = new ArrayList<>();
        tareasDe(token).path("tareas").forEach(t -> r.add(t.path("codigo").asText()
                + (t.path("sede").asText("").isEmpty() ? "" : "@" + t.path("sede").asText())));
        return r;
    }

    // ---------- Datos ----------

    protected void traslado(String origen, String destino, String estado) {
        insertar("INSERT INTO traslado (id, numero, sede_origen_id, almacen_origen_id, sede_destino_id, estado, "
                + "movimiento_envio_id, fecha_despacho, recibido_en, fecha_recepcion) VALUES (gen_random_uuid(), "
                + "'T-' || gen_random_uuid(), " + q(origen) + ", gen_random_uuid(), " + q(destino) + ", " + q(estado)
                + ", gen_random_uuid(), current_date, " + (estado.startsWith("RECIBIDO") ? "now(), current_date" : "NULL, NULL")
                + ")");
    }

    protected void cuentaCobrar(String sedeId, LocalDate vencimiento, Object saldo) {
        insertar("INSERT INTO cuenta_cobrar (id, cliente_id, sede_id, emision, vencimiento, monto, saldo, estado) "
                + "VALUES (gen_random_uuid(), gen_random_uuid(), " + q(sedeId) + ", " + q(vencimiento.minusDays(30))
                + ", " + q(vencimiento) + ", " + saldo + ", " + saldo + ", 'PENDIENTE')");
    }

    /** Un empleado activo de la sede, con un turno ese día; devuelve el id del empleado. */
    protected String empleadoConTurno(String sedeId, String usuarioId, LocalDate dia, String horaInicio) {
        String id = UUID.randomUUID().toString();
        insertar("INSERT INTO turno (id, nombre, hora_inicio, hora_fin) VALUES ('00000000-0000-0000-0000-0000000000a1', "
                + "'Mañana', '08:00', '16:00') ON CONFLICT DO NOTHING; "
                + "INSERT INTO empleado (id, tipo_documento, numero_documento, nombres, apellidos, fecha_ingreso, "
                + "puesto_id, sede_id, estado, inicio_pagos, usuario_id) VALUES (" + q(id) + ", 'DNI', " + q(id.substring(0, 8))
                + ", 'Emp', 'Prueba', current_date - 100, gen_random_uuid(), " + q(sedeId) + ", 'ACTIVO', current_date - 100, "
                + (usuarioId == null ? "NULL" : q(usuarioId)) + "); "
                + "INSERT INTO horario (id, empleado_id, turno_id, fecha, inicio, fin) VALUES (gen_random_uuid(), "
                + q(id) + ", '00000000-0000-0000-0000-0000000000a1', " + q(dia) + ", " + horaInicio + ", "
                + horaInicio + " + interval '8 hours')");
        return id;
    }
}
