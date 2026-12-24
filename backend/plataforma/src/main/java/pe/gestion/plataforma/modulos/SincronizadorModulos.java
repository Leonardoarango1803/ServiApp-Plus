package pe.gestion.plataforma.modulos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Modulo;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.ModuloRepositorio;
import pe.gestion.plataforma.datos.ModuloEmpresa;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ModuloEmpresaRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;

/**
 * Proyecta las contrataciones de la base de control sobre la tabla de módulos de la base de
 * la empresa y actualiza los permisos del rol Administrador.
 */
@Component
public class SincronizadorModulos {

    private static final Logger log = LoggerFactory.getLogger(SincronizadorModulos.class);

    private final EmpresaModuloRepositorio contrataciones;
    private final ModuloRepositorio modulos;
    private final ModuloEmpresaRepositorio modulosEmpresa;
    private final RolesApi roles;
    private final AccesoModulos acceso;
    private final EstadoEmpresas estados;
    private final TransactionTemplate txEmpresa;

    SincronizadorModulos(EmpresaModuloRepositorio contrataciones, ModuloRepositorio modulos,
                         ModuloEmpresaRepositorio modulosEmpresa, RolesApi roles, AccesoModulos acceso,
                         EstadoEmpresas estados, PlatformTransactionManager transactionManager) {
        this.contrataciones = contrataciones;
        this.modulos = modulos;
        this.modulosEmpresa = modulosEmpresa;
        this.roles = roles;
        this.acceso = acceso;
        this.estados = estados;
        this.txEmpresa = new TransactionTemplate(transactionManager);
        this.txEmpresa.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(fallbackExecution = true)
    void alCambiarContratacion(ContratacionCambiada evento) {
        boolean disponible = estados.de(evento.empresaId())
                .map(v -> v.operable() && !v.noDisponible()).orElse(false);
        if (disponible) {
            sincronizar(evento.empresaId());
        } else {
            log.debug("Empresa {} sin base disponible; se sincronizará al aprovisionarla", evento.empresaId());
            acceso.invalidar(evento.empresaId());
        }
    }

    /** Sincroniza y devuelve los permisos de todos los módulos contratados. */
    public Set<String> sincronizar(UUID empresaId) {
        Set<String> codigos = contrataciones.findByEmpresaId(empresaId).stream()
                .map(EmpresaModulo::getModulo).collect(Collectors.toSet());
        Set<String> permisos = new HashSet<>();
        for (Modulo m : modulos.findAllById(codigos)) {
            permisos.addAll(m.getPermisos());
        }
        ContextoEmpresa.ejecutarComo(empresaId, () -> txEmpresa.executeWithoutResult(s -> {
            Map<String, ModuloEmpresa> actuales = new HashMap<>();
            modulosEmpresa.findAll().forEach(m -> actuales.put(m.getCodigo(), m));
            for (String codigo : codigos) {
                ModuloEmpresa m = actuales.get(codigo);
                if (m == null) {
                    modulosEmpresa.save(new ModuloEmpresa(codigo, ModuloEmpresa.ACTIVO, true));
                } else if (!m.isContratado()) {
                    m.setContratado(true);
                    m.setEstado(ModuloEmpresa.ACTIVO);
                }
            }
            for (ModuloEmpresa m : actuales.values()) {
                if (!codigos.contains(m.getCodigo())) {
                    m.setContratado(false);
                    m.setEstado(ModuloEmpresa.INACTIVO);
                }
            }
            roles.sincronizarPermisosAdministrador(permisos);
        }));
        acceso.invalidar(empresaId);
        return permisos;
    }
}
