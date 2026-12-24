package pe.gestion.plataforma.empresas;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;

/** RUC y razón social de la empresa del contexto, leídos de la base de control. */
@Service
class EmpresaActualServicio implements EmpresaActual {

    private final EmpresaRepositorio empresas;

    EmpresaActualServicio(EmpresaRepositorio empresas) {
        this.empresas = empresas;
    }

    @Override
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, readOnly = true)
    public Datos datos() {
        var id = ContextoEmpresa.requerida();
        return empresas.findById(id).map(e -> new Datos(id, e.getRuc(), e.getRazonSocial(), e.isRucVerificado()))
                .orElse(new Datos(id, null, null));
    }
}
