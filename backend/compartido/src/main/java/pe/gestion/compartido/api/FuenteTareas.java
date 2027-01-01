package pe.gestion.compartido.api;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Una fuente de tareas del inicio: lo que hay que hacer hoy en un módulo, contado por sede y sin traer filas. La
 * implementa cada módulo que tiene trabajo pendiente; la consume plataforma, que filtra antes por módulo, permiso y
 * sede. Una tarea se da por hecha según lo que el módulo registró hoy: nadie la marca a mano.
 */
public interface FuenteTareas {

    String ABRIR_CAJA = "ABRIR_CAJA";
    String CERRAR_CAJA = "CERRAR_CAJA";
    String REPONER_PRODUCTOS = "REPONER_PRODUCTOS";
    String RECIBIR_TRASLADOS = "RECIBIR_TRASLADOS";
    String ATENDER_SOLICITUDES = "ATENDER_SOLICITUDES";
    String ENVIAR_LISTA_COMPRA = "ENVIAR_LISTA_COMPRA";
    String RECIBIR_COMPRAS = "RECIBIR_COMPRAS";
    String CONTAR_RECIBIDO = "CONTAR_RECIBIDO";
    String APROBAR_RECIBIDO = "APROBAR_RECIBIDO";
    String PAGAR_PROVEEDORES = "PAGAR_PROVEEDORES";
    String COBRAR_CLIENTES = "COBRAR_CLIENTES";
    String PAGAR_OBLIGACIONES = "PAGAR_OBLIGACIONES";
    String MARCAR_ASISTENCIA = "MARCAR_ASISTENCIA";
    String ARMAR_TURNOS = "ARMAR_TURNOS";
    String ATENDER_PEDIDOS_WEB = "ATENDER_PEDIDOS_WEB";
    String RESPONDER_MENSAJES = "RESPONDER_MENSAJES";
    String RESOLVER_COMPROBANTES = "RESOLVER_COMPROBANTES";

    /** Orden fijo de las tareas: abrir la caja primero y cerrarla al final. */
    List<String> ORDEN = List.of(ABRIR_CAJA, REPONER_PRODUCTOS, RECIBIR_TRASLADOS, ATENDER_SOLICITUDES,
            ENVIAR_LISTA_COMPRA, RECIBIR_COMPRAS, CONTAR_RECIBIDO, APROBAR_RECIBIDO, PAGAR_PROVEEDORES,
            COBRAR_CLIENTES, PAGAR_OBLIGACIONES, MARCAR_ASISTENCIA, ARMAR_TURNOS, ATENDER_PEDIDOS_WEB,
            RESPONDER_MENSAJES, RESOLVER_COMPROBANTES, CERRAR_CAJA);

    /**
     * Para quién se calcula: su usuario, sus permisos, sus sedes (vacío = todas) y la fecha y hora de Lima.
     * {@code codigos} son los de esta fuente que la persona puede ver: la fuente calcula solo esos.
     */
    record Consulta(UUID usuarioId, Set<String> permisos, Optional<Set<UUID>> sedes, LocalDate hoy,
                    LocalDateTime ahora, Set<String> codigos) {

        public boolean tiene(String permiso) {
            return permisos.contains(permiso);
        }

        public boolean pide(String codigo) {
            return codigos.contains(codigo);
        }

        /** Si la persona ve todas las sedes: solo entonces ve lo que no tiene sede. */
        public boolean todasLasSedes() {
            return sedes.isEmpty();
        }

        /** La sede entra en la consulta. */
        public boolean incluye(UUID sedeId) {
            return sedeId == null ? todasLasSedes() : sedes.map(s -> s.contains(sedeId)).orElse(true);
        }
    }

    /** Lo pendiente de un tipo en una sede (nula si es de toda la empresa) y lo que se hizo hoy (0 si no se sabe). */
    record Tarea(String codigo, UUID sedeId, long pendientes, long hechas) {}

    /** Junta lo pendiente y lo hecho por sede en tareas de un código. */
    static List<Tarea> juntar(String codigo, Map<UUID, Long> pendientes, Map<UUID, Long> hechas) {
        // Copias que admiten la sede nula (lo de toda la empresa): Map.of no la admite ni al consultar.
        Map<UUID, Long> p = new java.util.HashMap<>(pendientes);
        Map<UUID, Long> h = new java.util.HashMap<>(hechas);
        Set<UUID> sedes = new java.util.HashSet<>(p.keySet());
        sedes.addAll(h.keySet());
        List<Tarea> r = new java.util.ArrayList<>();
        for (UUID sede : sedes) {
            r.add(new Tarea(codigo, sede, p.getOrDefault(sede, 0L), h.getOrDefault(sede, 0L)));
        }
        return r;
    }

    /** Módulo que debe estar activo para consultar la fuente. */
    String modulo();

    /** Códigos de la fuente y, para cada uno, los permisos que dejan hacerla: basta uno. */
    Map<String, Set<String>> codigos();

    List<Tarea> tareas(Consulta consulta);
}
