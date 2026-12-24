package pe.gestion.compartido.api;

import java.util.UUID;

/**
 * Punto de extensión: cada módulo carga sus datos iniciales en la base de una empresa recién
 * aprovisionada. Se ejecuta con la empresa ya seleccionada en el contexto y debe ser idempotente.
 */
public interface InicializadorEmpresa {

    void inicializar(UUID sedePrincipal, String rubro);
}
