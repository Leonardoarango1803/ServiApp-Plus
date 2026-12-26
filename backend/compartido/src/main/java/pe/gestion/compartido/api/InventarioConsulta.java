package pe.gestion.compartido.api;

import java.util.UUID;

/** Consultas de inventario que necesitan otros módulos. */
public interface InventarioConsulta {

    /** Algún almacén de la sede, activo o no, tiene stock distinto de cero. */
    boolean stockEnSede(UUID sedeId);

    /** El almacén tiene stock distinto de cero. */
    boolean stockEnAlmacen(UUID almacenId);

    /** Traslados despachados y sin recibir que salen de la sede o llegan a ella. */
    long trasladosPendientes(UUID sedeId);

    /** Traslados despachados desde el almacén que siguen en camino: al anularlos, la mercadería vuelve a él. */
    long trasladosEnCaminoDesde(UUID almacenId);
}
