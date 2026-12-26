package pe.gestion.compartido.api;

import java.util.UUID;

/**
 * Una sede de la empresa actual está por cerrarse: se publica con la sede ya bloqueada y antes de buscar sus
 * pendientes, para que cada módulo bloquee lo que va a cerrar. Orden de bloqueo: primero la sede, luego sus almacenes
 * (cambio cuadrar-stock-al-revertir-y-mudar, D4).
 */
public record SedePorDesactivarse(UUID sedeId) {}
