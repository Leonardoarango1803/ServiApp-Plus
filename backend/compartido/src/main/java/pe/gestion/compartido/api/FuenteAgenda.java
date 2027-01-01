package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Una fuente de la agenda del inicio: lo que pasa en una semana y conviene planear, como las compras por llegar, los
 * turnos o los comprobantes por enviar. Los vencimientos salen de {@link FuenteVencimientos}.
 */
public interface FuenteAgenda {

    String RECEPCION = "RECEPCION";
    String TURNO = "TURNO";
    String COMPROBANTE = "COMPROBANTE";

    /** Un evento de un día, con su sede (nula si es de toda la empresa). */
    record Evento(String tipo, LocalDate fecha, UUID sedeId, UUID referenciaId, String titulo, String detalle,
                  BigDecimal monto) {}

    String fuente();

    /** Módulo que debe estar activo para consultar la fuente. */
    String modulo();

    /** Basta uno de estos permisos; vacío si la fuente decide según la consulta. */
    Set<String> permisos();

    /** Lo de los días indicados, ambos incluidos, en las sedes de la consulta. */
    List<Evento> eventos(FuenteTareas.Consulta consulta, LocalDate desde, LocalDate hasta);
}
