package pe.gestion.plataforma.empresas;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.EmpresasActivas;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;

/** Empresas en estado ACTIVA y fuera de mantenimiento, para las tareas programadas que recorren las empresas. */
@Service
class EmpresasActivasServicio implements EmpresasActivas {

    private final EmpresaRepositorio empresas;

    EmpresasActivasServicio(EmpresaRepositorio empresas) {
        this.empresas = empresas;
    }

    @Override
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, readOnly = true)
    public List<UUID> activas() {
        // Una empresa en mantenimiento (restauración en curso) no corre procesos programados.
        return empresas.findByEstadoIn(Set.of(Empresa.Estado.ACTIVA)).stream()
                .filter(e -> !e.isEnMantenimiento()).map(Empresa::getId).toList();
    }
}
