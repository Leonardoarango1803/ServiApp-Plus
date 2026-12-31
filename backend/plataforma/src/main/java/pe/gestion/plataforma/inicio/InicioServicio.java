package pe.gestion.plataforma.inicio;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.auth.RolesApi;
import pe.gestion.auth.RolesApi.RolResumen;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.datos.ContenidoInicio;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.InicioRolRepositorio;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.InicioUsuarioRepositorio;
import pe.gestion.plataforma.inicio.CatalogoInicio.Acceso;
import pe.gestion.plataforma.inicio.CatalogoInicio.Tarjeta;

/**
 * Inicio en tres capas: el que guardó la persona, el de su rol principal y el original. De cualquiera se quita lo que
 * pide un módulo inactivo o un permiso que no se tiene, sin borrarlo: si vuelve, reaparece.
 */
@Service
public class InicioServicio {

    public static final String PERSONA = "PERSONA";
    public static final String ROL = "ROL";
    public static final String ORIGINAL = "ORIGINAL";
    private static final int MAX_CODIGO_EN_MENSAJE = 40;

    public record TarjetaVista(String codigo, int ancho) {}

    /** Lo que se guarda: accesos y tarjetas en orden. */
    public record Datos(List<String> accesos, List<TarjetaVista> tarjetas) {}

    public record InicioVista(String origen, UUID rolId, List<String> accesos, List<TarjetaVista> tarjetas) {}

    public record TarjetaCatalogo(String codigo, int anchoInicial, int anchoMinimo) {}

    public record CatalogoVista(List<TarjetaCatalogo> tarjetas, List<String> accesos) {}

    public record InicioRolVista(UUID rolId, String origen, List<String> accesos, List<TarjetaVista> tarjetas,
                                 CatalogoVista catalogo) {}

    /** Permisos con que se decide qué se puede usar. */
    private record Disponible(Set<String> permisos) {}

    private final RolesApi roles;
    private final AccesoModulo modulos;
    private final InicioRolRepositorio iniciosRol;
    private final InicioUsuarioRepositorio iniciosUsuario;
    private final RegistroAuditoria auditoria;
    private final ObjectMapper mapper;

    InicioServicio(RolesApi roles, AccesoModulo modulos, InicioRolRepositorio iniciosRol,
                   InicioUsuarioRepositorio iniciosUsuario, RegistroAuditoria auditoria, ObjectMapper mapper) {
        this.roles = roles;
        this.modulos = modulos;
        this.iniciosRol = iniciosRol;
        this.iniciosUsuario = iniciosUsuario;
        this.auditoria = auditoria;
        this.mapper = mapper;
    }

    // ---- Inicio propio ----

    @Transactional(readOnly = true)
    public InicioVista propio() {
        if (soporte()) {
            // Un acceso de soporte no tiene inicio propio: ve el original según sus permisos.
            return vista(ORIGINAL, null, original(false), disponible(UsuarioActual.permisos()));
        }
        UUID yo = UsuarioActual.requerido();
        Disponible d = disponible(roles.permisosDe(yo));
        Optional<ContenidoInicio> suyo = iniciosUsuario.findById(yo).map(i -> i.getContenido());
        List<RolResumen> suyos = roles.rolesOrdenados(yo);
        RolResumen principal = suyos.isEmpty() ? null : suyos.get(0);
        UUID rolId = principal == null ? null : principal.id();
        if (suyo.isPresent()) {
            return vista(PERSONA, rolId, suyo.get(), d);
        }
        Optional<ContenidoInicio> delRol = principal == null ? Optional.empty()
                : iniciosRol.findById(principal.id()).map(i -> i.getContenido());
        if (delRol.isPresent()) {
            return vista(ROL, rolId, delRol.get(), d);
        }
        return vista(ORIGINAL, rolId, original(principal != null && principal.sistema()), d);
    }

    @Transactional(readOnly = true)
    public CatalogoVista catalogo() {
        return catalogo(soporte() ? disponible(UsuarioActual.permisos())
                : disponible(roles.permisosDe(UsuarioActual.requerido())));
    }

    @Transactional
    public InicioVista guardarPropio(Datos datos) {
        exigirNoSoporte();
        UUID yo = UsuarioActual.requerido();
        ContenidoInicio c = validar(datos, disponible(roles.permisosDe(yo)));
        iniciosUsuario.guardar(yo, json(c));
        return propio();
    }

    /** Vuelve al inicio del rol principal. */
    @Transactional
    public InicioVista borrarPropio() {
        exigirNoSoporte();
        iniciosUsuario.borrar(UsuarioActual.requerido());
        return propio();
    }

    // ---- Inicio de un rol ----

    @Transactional(readOnly = true)
    public InicioRolVista deRol(UUID rolId) {
        RolResumen rol = rol(rolId);
        Disponible d = disponible(rol.permisos());
        Optional<ContenidoInicio> guardado = iniciosRol.findById(rolId).map(i -> i.getContenido());
        InicioVista v = vista(guardado.isPresent() ? ROL : ORIGINAL, rolId,
                guardado.orElseGet(() -> original(rol.sistema())), d);
        return new InicioRolVista(rolId, v.origen(), v.accesos(), v.tarjetas(), catalogo(d));
    }

    /** Se valida con los permisos del rol, no con los de quien lo edita. Gana el último que guarda. */
    @Transactional
    public InicioRolVista guardarDeRol(UUID rolId, Datos datos) {
        exigirNoSoporte();
        RolResumen rol = rol(rolId);
        ContenidoInicio c = validar(datos, disponible(rol.permisos()));
        Object antes = iniciosRol.findById(rolId).map(i -> (Object) mapa(i.getContenido())).orElse(null);
        iniciosRol.guardar(rolId, json(c), UsuarioActual.id().orElse(null));
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "ROLES.INICIO_CAMBIADO", "ROL", rolId)
                .cambios(Cambios.nuevos().de("inicio", antes, mapa(c))).detalle("rol", rol.nombre()));
        return deRol(rolId);
    }

    /** Vuelve al original. Quien ya personalizó el suyo lo conserva. */
    @Transactional
    public InicioRolVista borrarDeRol(UUID rolId) {
        exigirNoSoporte();
        RolResumen rol = rol(rolId);
        Object antes = iniciosRol.findById(rolId).map(i -> (Object) mapa(i.getContenido())).orElse(null);
        if (iniciosRol.borrar(rolId) > 0) {
            auditoria.accion(Accion.de(Modulos.CONFIGURACION, "ROLES.INICIO_ORIGINAL", "ROL", rolId)
                    .cambios(Cambios.nuevos().de("inicio", antes, null)).detalle("rol", rol.nombre()));
        }
        return deRol(rolId);
    }

    // ---- Apoyo ----

    private static boolean soporte() {
        return UsuarioActual.accesoSoporte().isPresent();
    }

    private static void exigirNoSoporte() {
        if (soporte()) {
            throw ErrorNegocio.accesoDenegado("SOPORTE_SIN_INICIO",
                    "Un acceso de soporte no cambia el inicio de una persona ni de un rol");
        }
    }

    private RolResumen rol(UUID rolId) {
        return roles.rol(rolId).orElseThrow(() -> ErrorNegocio.noEncontrado("Rol no encontrado"));
    }

    private static Disponible disponible(Set<String> permisos) {
        return new Disponible(Set.copyOf(permisos));
    }

    /** Si el módulo, de indicarse, está activo, y si se tiene uno de los permisos, cada uno con su módulo activo. */
    private boolean permite(Disponible d, String modulo, Set<String> permisos) {
        if (modulo != null && !modulos.activo(modulo)) {
            return false;
        }
        return permisos.isEmpty() || permisos.stream()
                .anyMatch(p -> d.permisos().contains(p) && modulos.activo(p.substring(0, p.indexOf(':'))));
    }

    private boolean permite(Disponible d, Tarjeta t) {
        return permite(d, t.modulo(), t.permisos());
    }

    private boolean permite(Disponible d, Acceso a) {
        return permite(d, a.modulo(), a.permisos());
    }

    /** El original sin filtrar: lo de cada persona se decide al mostrarlo. */
    private static ContenidoInicio original(boolean administrador) {
        List<Tarjeta> tarjetas = administrador ? CatalogoInicio.TARJETAS_ADMINISTRADOR : CatalogoInicio.TARJETAS_OTROS;
        List<String> accesos = administrador
                ? CatalogoInicio.ACCESOS_ADMINISTRADOR.stream().map(Enum::name).toList()
                : null;
        return new ContenidoInicio(accesos,
                tarjetas.stream().map(t -> new ContenidoInicio.Tarjeta(t.name(), t.inicial())).toList());
    }

    private InicioVista vista(String origen, UUID rolId, ContenidoInicio c, Disponible d) {
        List<String> accesos;
        if (c.accesos().isEmpty() && ORIGINAL.equals(origen)) {
            // Original de un rol que no es de sistema: los tres primeros accesos del catálogo que permita.
            accesos = Arrays.stream(Acceso.values()).filter(a -> permite(d, a)).limit(CatalogoInicio.ACCESOS_OTROS)
                    .map(Enum::name).toList();
        } else {
            accesos = c.accesos().stream()
                    .filter(x -> CatalogoInicio.acceso(x).map(a -> permite(d, a)).orElse(false)).toList();
        }
        List<TarjetaVista> tarjetas = new ArrayList<>();
        for (ContenidoInicio.Tarjeta x : c.tarjetas()) {
            CatalogoInicio.tarjeta(x.codigo()).filter(t -> permite(d, t))
                    .ifPresent(t -> tarjetas.add(new TarjetaVista(t.name(),
                            Math.max(t.minimo(), Math.min(CatalogoInicio.ANCHO_MAXIMO, x.ancho())))));
        }
        return new InicioVista(origen, rolId, accesos, List.copyOf(tarjetas));
    }

    private CatalogoVista catalogo(Disponible d) {
        return new CatalogoVista(
                Arrays.stream(Tarjeta.values()).filter(t -> permite(d, t))
                        .map(t -> new TarjetaCatalogo(t.name(), t.inicial(), t.minimo())).toList(),
                Arrays.stream(Acceso.values()).filter(a -> permite(d, a)).map(Enum::name).toList());
    }

    private ContenidoInicio validar(Datos datos, Disponible d) {
        if (datos == null || datos.accesos() == null) {
            throw ErrorNegocio.validacion("accesos", "Indique los accesos rápidos, aunque sea una lista vacía");
        }
        if (datos.accesos().size() > CatalogoInicio.MAX_ACCESOS) {
            throw ErrorNegocio.validacion("accesos", "El inicio admite hasta " + CatalogoInicio.MAX_ACCESOS
                    + " accesos rápidos");
        }
        Set<String> vistos = new HashSet<>();
        for (String codigo : datos.accesos()) {
            Acceso a = CatalogoInicio.acceso(codigo).orElseThrow(() -> ErrorNegocio.validacion("accesos",
                    "Acceso inexistente: " + recorte(codigo)));
            if (!vistos.add(codigo)) {
                throw ErrorNegocio.validacion("accesos", "Acceso repetido: " + codigo);
            }
            if (!permite(d, a)) {
                throw ErrorNegocio.validacion("accesos", "Acceso no disponible: " + codigo);
            }
        }
        if (datos.tarjetas() == null || datos.tarjetas().isEmpty()) {
            throw ErrorNegocio.validacion("tarjetas", "El inicio necesita al menos una tarjeta");
        }
        vistos.clear();
        List<ContenidoInicio.Tarjeta> tarjetas = new ArrayList<>();
        for (TarjetaVista x : datos.tarjetas()) {
            String codigo = x == null ? null : x.codigo();
            Tarjeta t = CatalogoInicio.tarjeta(codigo).orElseThrow(() -> ErrorNegocio.validacion("tarjetas",
                    "Tarjeta inexistente: " + recorte(codigo)));
            if (!vistos.add(codigo)) {
                throw ErrorNegocio.validacion("tarjetas", "Tarjeta repetida: " + codigo);
            }
            if (!permite(d, t)) {
                throw ErrorNegocio.validacion("tarjetas", "Tarjeta no disponible: " + codigo);
            }
            if (x.ancho() < t.minimo() || x.ancho() > CatalogoInicio.ANCHO_MAXIMO) {
                throw ErrorNegocio.validacion("tarjetas", "El ancho de " + codigo + " va de " + t.minimo() + " a "
                        + CatalogoInicio.ANCHO_MAXIMO);
            }
            tarjetas.add(new ContenidoInicio.Tarjeta(codigo, x.ancho()));
        }
        return new ContenidoInicio(List.copyOf(datos.accesos()), tarjetas);
    }

    private static String recorte(String codigo) {
        if (codigo == null) return "(vacío)";
        return codigo.length() <= MAX_CODIGO_EN_MENSAJE ? codigo : codigo.substring(0, MAX_CODIGO_EN_MENSAJE) + "…";
    }

    private String json(ContenidoInicio c) {
        try {
            return mapper.writeValueAsString(c);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Map<String, Object> mapa(ContenidoInicio c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("accesos", c.accesos());
        m.put("tarjetas", c.tarjetas().stream().map(t -> t.codigo() + ":" + t.ancho()).toList());
        return m;
    }
}
