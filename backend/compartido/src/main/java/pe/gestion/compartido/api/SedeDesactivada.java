package pe.gestion.compartido.api;

import java.util.UUID;

/**
 * Una sede de la empresa actual quedó inactiva. Se publica dentro de la transacción que la desactiva, para que cada
 * módulo cierre lo suyo (almacenes, recojo y zonas de la tienda web) en la misma operación.
 */
public record SedeDesactivada(UUID sedeId) {}
