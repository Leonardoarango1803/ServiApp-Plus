package pe.gestion.plataforma.modulos;

import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.InconsistenciaModulo;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.InconsistenciaRepositorio;
import pe.gestion.plataforma.datos.ModuloEmpresa;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ModuloEmpresaRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;

/**
 * Regla de acceso efectivo: la empresa es operable, el módulo está contratado y vigente en
 * la base de control, y está ACTIVO en la base de la empresa. La base de control siempre manda.
 */
@Component
public class AccesoModulos implements pe.gestion.compartido.api.AccesoModulo {

    private static final Logger log = LoggerFactory.getLogger(AccesoModulos.class);

    private final EstadoEmpresas estados;
    private final EmpresaModuloRepositorio contrataciones;
    private final ModuloEmpresaRepositorio modulosEmpresa;
    private final InconsistenciaRepositorio inconsistencias;

    private final Cache<UUID, List<EmpresaModulo>> contratos = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(60)).maximumSize(50_000).build();
    private final Cache<UUID, Map<String, Boolean>> activos = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(60)).maximumSize(50_000).build();
    private final Cache<String, Boolean> inconsistenciasRegistradas = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(1)).maximumSize(100_000).build();

    AccesoModulos(EstadoEmpresas estados, EmpresaModuloRepositorio contrataciones,
                  ModuloEmpresaRepositorio modulosEmpresa, InconsistenciaRepositorio inconsistencias) {
        this.estados = estados;
        this.contrataciones = contrataciones;
        this.modulosEmpresa = modulosEmpresa;
        this.inconsistencias = inconsistencias;
    }

    /** Contrataciones vigentes hoy (base de control). */
    public Set<String> contratadosVigentes(UUID empresaId) {
        LocalDate hoy = Fechas.hoy();
        return contratos.get(empresaId, contrataciones::findByEmpresaId).stream()
                .filter(c -> c.vigente(hoy)).map(EmpresaModulo::getModulo).collect(Collectors.toSet());
    }

    public boolean contratado(UUID empresaId, String modulo) {
        return contratos.get(empresaId, contrataciones::findByEmpresaId).stream()
                .anyMatch(c -> c.getModulo().equals(modulo));
    }

    private Map<String, Boolean> activosEnEmpresa(UUID empresaId) {
        return activos.get(empresaId, id -> ContextoEmpresa.ejecutarComo(id, () -> {
            Map<String, Boolean> m = new HashMap<>();
            for (ModuloEmpresa me : modulosEmpresa.findAll()) {
                m.put(me.getCodigo(), me.activo());
            }
            return m;
        }));
    }

    public boolean tieneAcceso(UUID empresaId, String modulo) {
        if (estados.de(empresaId).map(v -> !v.operable()).orElse(true)) {
            return false;
        }
        boolean activo = activosEnEmpresa(empresaId).getOrDefault(modulo, false);
        if (activo && !contratado(empresaId, modulo)) {
            registrarInconsistencia(empresaId, modulo);
            return false;
        }
        return activo && contratadosVigentes(empresaId).contains(modulo);
    }

    @Override
    public boolean activo(String modulo) {
        return ContextoEmpresa.actual().map(id -> tieneAcceso(id, modulo)).orElse(false);
    }

    public Set<String> efectivos(UUID empresaId) {
        Set<String> r = new TreeSet<>();
        for (String m : contratadosVigentes(empresaId)) {
            if (tieneAcceso(empresaId, m)) r.add(m);
        }
        return r;
    }

    private void registrarInconsistencia(UUID empresaId, String modulo) {
        String clave = empresaId + ":" + modulo;
        if (inconsistenciasRegistradas.getIfPresent(clave) == null) {
            inconsistenciasRegistradas.put(clave, true);
            log.warn("Inconsistencia: el módulo {} figura ACTIVO en la empresa {} sin estar contratado", modulo, empresaId);
            inconsistencias.save(new InconsistenciaModulo(empresaId, modulo,
                    "Módulo ACTIVO en la base de la empresa sin contratación en la base de control"));
        }
    }

    public void invalidar(UUID empresaId) {
        contratos.invalidate(empresaId);
        activos.invalidate(empresaId);
    }
}
