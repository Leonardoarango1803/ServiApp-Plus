package pe.gestion.plataforma.modulos;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.plataforma.control.Modulo;
import pe.gestion.plataforma.control.Repositorios.ModuloRepositorio;
import pe.gestion.plataforma.datos.ModuloEmpresa;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ModuloEmpresaRepositorio;

/** Administración de módulos por la propia empresa y menú de módulos disponibles. */
@Service
public class ModulosEmpresa {

    public record EstadoModulo(String codigo, String nombre, String estado, boolean contratado, boolean accesible) {}

    public record ModuloDisponible(String codigo, String nombre) {}

    private final ModuloEmpresaRepositorio modulosEmpresa;
    private final ModuloRepositorio catalogo;
    private final AccesoModulos acceso;
    private final RegistroAuditoria auditoria;

    ModulosEmpresa(ModuloEmpresaRepositorio modulosEmpresa, ModuloRepositorio catalogo, AccesoModulos acceso,
                   RegistroAuditoria auditoria) {
        this.modulosEmpresa = modulosEmpresa;
        this.catalogo = catalogo;
        this.acceso = acceso;
        this.auditoria = auditoria;
    }

    private Map<String, Modulo> catalogo() {
        return catalogo.findAll().stream().collect(Collectors.toMap(Modulo::getCodigo, Function.identity()));
    }

    public List<EstadoModulo> listar() {
        UUID empresa = ContextoEmpresa.requerida();
        Map<String, Modulo> cat = catalogo();
        Set<String> efectivos = acceso.efectivos(empresa);
        return modulosEmpresa.findAll().stream()
                .sorted(Comparator.comparing(ModuloEmpresa::getCodigo))
                .map(m -> new EstadoModulo(m.getCodigo(),
                        cat.containsKey(m.getCodigo()) ? cat.get(m.getCodigo()).getNombre() : m.getCodigo(),
                        m.getEstado(), acceso.contratado(empresa, m.getCodigo()), efectivos.contains(m.getCodigo())))
                .toList();
    }

    @Transactional
    public EstadoModulo cambiarEstado(String codigo, boolean activo) {
        UUID empresa = ContextoEmpresa.requerida();
        Modulo modulo = catalogo.findById(codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Módulo inexistente: " + codigo));
        if (activo && !acceso.contratadosVigentes(empresa).contains(codigo)) {
            throw ErrorNegocio.regla("MODULO_NO_CONTRATADO",
                    "El módulo " + codigo + " no está contratado; no se puede activar").con("modulo", codigo);
        }
        if (!activo && modulo.isBase()) {
            throw ErrorNegocio.conflicto("El módulo base " + codigo + " no se puede desactivar");
        }
        ModuloEmpresa m = modulosEmpresa.findById(codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El módulo no está registrado en la empresa"));
        String antes = m.getEstado();
        m.setEstado(activo ? ModuloEmpresa.ACTIVO : ModuloEmpresa.INACTIVO);
        modulosEmpresa.saveAndFlush(m);
        acceso.invalidar(empresa);
        auditoria.accion(Accion.de(Modulos.CONFIGURACION,
                activo ? "CONFIGURACION.MODULO_ACTIVADO" : "CONFIGURACION.MODULO_DESACTIVADO", "MODULO", codigo)
                .cambios(Cambios.nuevos().de("estado", antes, m.getEstado())));
        return new EstadoModulo(codigo, modulo.getNombre(), m.getEstado(), true, activo);
    }

    /** Módulos con acceso efectivo para los que el usuario tiene al menos un permiso. */
    public List<ModuloDisponible> disponibles(Set<String> permisos) {
        UUID empresa = ContextoEmpresa.requerida();
        Map<String, Modulo> cat = catalogo();
        return acceso.efectivos(empresa).stream()
                .filter(codigo -> permisos.stream().anyMatch(p -> p.startsWith(codigo + ":")))
                .map(codigo -> new ModuloDisponible(codigo, cat.containsKey(codigo) ? cat.get(codigo).getNombre() : codigo))
                .toList();
    }
}
