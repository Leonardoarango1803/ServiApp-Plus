package pe.gestion.auth;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto que el módulo de autenticación usa para conocer las empresas sin depender del
 * módulo plataforma (que lo implementa). Mantiene a {@code auth} extraíble como servicio.
 */
public interface EmpresaDirectorio {

    /**
     * @param seleccionable si un usuario puede trabajar con la empresa (activa, o vencida/suspendida en solo lectura)
     */
    record EmpresaResumen(UUID id, String razonSocial, String estado, boolean seleccionable) {}

    Optional<EmpresaResumen> buscar(UUID empresaId);
}
