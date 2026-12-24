package pe.gestion.plataforma.modulos;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.api.CatalogoPermisos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.plataforma.control.Modulo;
import pe.gestion.plataforma.control.Plan;
import pe.gestion.plataforma.control.Repositorios.ModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;

/** Catálogo de módulos y planes de la plataforma (operado por el equipo de la plataforma). */
@Service
public class CatalogoPlataforma implements CatalogoPermisos {

    public record ModuloVista(String codigo, String nombre, String descripcion, boolean base, Set<String> dependencias,
                              Set<String> permisos) {
        static ModuloVista de(Modulo m) {
            return new ModuloVista(m.getCodigo(), m.getNombre(), m.getDescripcion(), m.isBase(),
                    Set.copyOf(m.getDependencias()), Set.copyOf(m.getPermisos()));
        }
    }

    public record PlanVista(String codigo, String nombre, BigDecimal precio, BigDecimal precioAnual,
                            Integer duracionDias, boolean esPrueba, boolean activo, Set<String> modulos,
                            Map<String, Integer> limites) {
        static PlanVista de(Plan p) {
            return new PlanVista(p.getCodigo(), p.getNombre(), p.getPrecio(), p.getPrecioAnual(), p.getDuracionDias(),
                    p.isEsPrueba(), p.isActivo(), Set.copyOf(p.getModulos()), Map.copyOf(p.getLimites()));
        }
    }

    /** Recursos que admiten un límite en el plan. */
    public static final Set<String> RECURSOS = Set.of("USUARIOS", "ALMACENES", "PRODUCTOS", "SEDES");

    private final ModuloRepositorio modulos;
    private final PlanRepositorio planes;

    CatalogoPlataforma(ModuloRepositorio modulos, PlanRepositorio planes) {
        this.modulos = modulos;
        this.planes = planes;
    }

    @Override
    @TransaccionControl(readOnly = true)
    public Set<String> todos() {
        Set<String> permisos = new HashSet<>();
        modulos.findAll().forEach(m -> permisos.addAll(m.getPermisos()));
        return permisos;
    }

    @TransaccionControl(readOnly = true)
    public List<ModuloVista> modulos() {
        return modulos.findAll().stream().map(ModuloVista::de).toList();
    }

    @TransaccionControl(readOnly = true)
    public ModuloVista modulo(String codigo) {
        return modulos.findById(codigo).map(ModuloVista::de)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Módulo no encontrado: " + codigo));
    }

    @TransaccionControl
    public ModuloVista crearModulo(String codigo, String nombre, String descripcion, Set<String> dependencias,
                                   Set<String> permisos) {
        if (codigo == null || !codigo.matches("^[A-Z][A-Z_]{1,39}$")) {
            throw ErrorNegocio.validacion("codigo", "El código debe estar en mayúsculas (A-Z y _)");
        }
        if (RolesApi.reservado(codigo)) {
            throw ErrorNegocio.validacion("codigo", "El código " + codigo + " está reservado para la plataforma");
        }
        if (modulos.existsById(codigo)) {
            throw ErrorNegocio.conflicto("Ya existe el módulo " + codigo);
        }
        for (String d : dependencias) {
            if (!modulos.existsById(d)) {
                throw ErrorNegocio.validacion("dependencias", "Módulo de dependencia inexistente: " + d);
            }
        }
        RolesApi.validarPermisos(permisos);
        for (String p : permisos) {
            if (!p.startsWith(codigo + ":")) {
                throw ErrorNegocio.validacion("permisos", "Los permisos deben empezar con " + codigo + ":");
            }
        }
        Modulo m = new Modulo(codigo, nombre, descripcion, false);
        m.getDependencias().addAll(dependencias);
        m.getPermisos().addAll(permisos);
        return ModuloVista.de(modulos.save(m));
    }

    @TransaccionControl(readOnly = true)
    public List<PlanVista> planes() {
        return planes.findAll().stream().map(PlanVista::de).toList();
    }

    @TransaccionControl
    public PlanVista crearPlan(String codigo, String nombre, BigDecimal precio, BigDecimal precioAnual,
                               Integer duracionDias, boolean esPrueba, Set<String> modulosPlan,
                               Map<String, Integer> limites) {
        if (planes.findByCodigo(codigo).isPresent()) {
            throw ErrorNegocio.conflicto("Ya existe el plan " + codigo);
        }
        validarPlan(precio, precioAnual, modulosPlan, limites);
        Plan plan = new Plan(codigo, nombre, precio, duracionDias, esPrueba);
        plan.setPrecioAnual(precioAnual);
        plan.getModulos().addAll(modulosPlan);
        modulos.findAll().stream().filter(Modulo::isBase).forEach(b -> plan.getModulos().add(b.getCodigo()));
        plan.getLimites().putAll(limites == null ? Map.of() : limites);
        return PlanVista.de(planes.save(plan));
    }

    /** Cambia el plan; las empresas que lo tienen conservan las condiciones de su período vigente. */
    @TransaccionControl
    public PlanVista actualizarPlan(String codigo, String nombre, BigDecimal precio, BigDecimal precioAnual,
                                    Set<String> modulosPlan, Map<String, Integer> limites) {
        Plan plan = planes.findByCodigo(codigo).orElseThrow(() -> ErrorNegocio.noEncontrado("Plan no encontrado"));
        if (nombre == null || nombre.isBlank()) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio");
        }
        validarPlan(precio, precioAnual, modulosPlan, limites);
        plan.setNombre(nombre.trim());
        plan.setPrecio(precio);
        plan.setPrecioAnual(precioAnual);
        plan.getModulos().clear();
        plan.getModulos().addAll(modulosPlan);
        modulos.findAll().stream().filter(Modulo::isBase).forEach(b -> plan.getModulos().add(b.getCodigo()));
        plan.getLimites().clear();
        plan.getLimites().putAll(limites == null ? Map.of() : limites);
        return PlanVista.de(plan);
    }

    /** Activa o desactiva un plan; siempre debe quedar un plan de prueba activo para el registro. */
    @TransaccionControl
    public PlanVista cambiarActivo(String codigo, boolean activo) {
        Plan plan = planes.findByCodigo(codigo).orElseThrow(() -> ErrorNegocio.noEncontrado("Plan no encontrado"));
        if (!activo && plan.isEsPrueba() && plan.isActivo() && planes.findAll().stream()
                .noneMatch(p -> p.isEsPrueba() && p.isActivo() && !p.getId().equals(plan.getId()))) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "PLAN_PRUEBA_REQUERIDO",
                    "El registro necesita un plan de prueba activo");
        }
        plan.setActivo(activo);
        return PlanVista.de(plan);
    }

    private void validarPlan(BigDecimal precio, BigDecimal precioAnual, Set<String> modulosPlan,
                             Map<String, Integer> limites) {
        if (precio == null || precio.signum() < 0) {
            throw ErrorNegocio.validacion("precio", "El precio es obligatorio y no puede ser negativo");
        }
        if (precioAnual != null && precioAnual.signum() < 0) {
            throw ErrorNegocio.validacion("precioAnual", "El precio anual no puede ser negativo");
        }
        if (limites != null) {
            limites.forEach((r, max) -> {
                if (!RECURSOS.contains(r)) {
                    throw ErrorNegocio.validacion("limites", "Recurso no válido: " + r);
                }
                if (max == null || max < 0) {
                    throw ErrorNegocio.validacion("limites", "El límite de " + r + " debe ser un número no negativo");
                }
            });
        }
        if (modulosPlan == null) {
            throw ErrorNegocio.validacion("modulos", "Indique los módulos del plan");
        }
        for (String m : modulosPlan) {
            Modulo modulo = modulos.findById(m)
                    .orElseThrow(() -> ErrorNegocio.validacion("modulos", "Módulo inexistente: " + m));
            for (String dep : modulo.getDependencias()) {
                if (!modulosPlan.contains(dep)) {
                    throw ErrorNegocio.regla("DEPENDENCIA_FALTANTE",
                            "El módulo " + m + " requiere " + dep + " en el mismo plan").con("faltantes", List.of(dep));
                }
            }
        }
    }
}
