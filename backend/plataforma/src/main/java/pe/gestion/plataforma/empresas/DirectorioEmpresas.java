package pe.gestion.plataforma.empresas;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.auth.EmpresaDirectorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;

/** Implementa el puerto que el módulo de autenticación usa para conocer las empresas. */
@Component
class DirectorioEmpresas implements EmpresaDirectorio {

    private final EmpresaRepositorio empresas;
    private final EstadoEmpresas estados;

    DirectorioEmpresas(EmpresaRepositorio empresas, EstadoEmpresas estados) {
        this.empresas = empresas;
        this.estados = estados;
    }

    @Override
    public Optional<EmpresaResumen> buscar(UUID empresaId) {
        return empresas.findById(empresaId).map(e -> {
            boolean seleccionable = estados.de(empresaId).map(EstadoEmpresas.Vista::operable).orElse(false);
            return new EmpresaResumen(e.getId(), e.getRazonSocial(), e.getEstado().name(), seleccionable);
        });
    }
}
