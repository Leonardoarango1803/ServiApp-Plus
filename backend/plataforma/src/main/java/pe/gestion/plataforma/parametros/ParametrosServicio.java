package pe.gestion.plataforma.parametros;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.ParametroGlobal;
import pe.gestion.plataforma.control.ParametroGlobalHistorial;
import pe.gestion.plataforma.control.Repositorios.ParametroGlobalHistorialRepositorio;
import pe.gestion.plataforma.control.Repositorios.ParametroGlobalRepositorio;
import pe.gestion.plataforma.datos.Parametro;
import pe.gestion.plataforma.datos.ParametroHistorial;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ParametroHistorialRepositorio;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ParametroRepositorio;

/**
 * Parámetros con herencia: SEDE → EMPRESA → GLOBAL. Los globales viven en la base de control
 * y los de empresa/sede en la base de cada empresa.
 */
@Service
public class ParametrosServicio implements Parametros {

    public record Valor(String codigo, String valor, String tipoDato, String nivel, UUID sedeId, boolean protegido) {}

    public record Cambio(String codigo, UUID sedeId, String valorAnterior, String valorNuevo, UUID usuarioId,
                         OffsetDateTime fecha) {}

    private final ParametroGlobalRepositorio globales;
    private final ParametroGlobalHistorialRepositorio historialGlobal;
    private final ParametroRepositorio parametros;
    private final ParametroHistorialRepositorio historial;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;
    private final Cache<String, Optional<Valor>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30)).maximumSize(100_000).build();

    ParametrosServicio(ParametroGlobalRepositorio globales, ParametroGlobalHistorialRepositorio historialGlobal,
                       ParametroRepositorio parametros, ParametroHistorialRepositorio historial, SedeConsulta sedes,
                       RegistroAuditoria auditoria) {
        this.globales = globales;
        this.historialGlobal = historialGlobal;
        this.parametros = parametros;
        this.historial = historial;
        this.sedes = sedes;
        this.auditoria = auditoria;
    }

    /** Parámetros cuyo valor no va a la auditoría por su nombre: solo se registra que cambiaron. */
    private static final java.util.regex.Pattern SECRETO =
            java.util.regex.Pattern.compile("CLAVE|TOKEN|SECRET|PASSWORD|CONTRASENA|CREDENCIAL");

    /** Cambio del valor de un parámetro para la auditoría; sin valores si el código parece de un secreto. */
    static Cambios cambioValor(String codigo, String anterior, String valor) {
        return SECRETO.matcher(codigo).find()
                ? Cambios.nuevos().secreto("valor", !java.util.Objects.equals(anterior, valor))
                : Cambios.nuevos().de("valor", anterior, valor);
    }

    /** Parámetros que, a nivel de empresa, solo cambia quien tiene acceso a todas las sedes. */
    private static final Set<String> DE_EMPRESA = Set.of(MODO_CAJA, CAJA_OBLIGATORIA, TOLERANCIA_CAJA, MODO_VENTAS);

    private static String clave(String codigo, UUID sedeId) {
        return ContextoEmpresa.actual().map(UUID::toString).orElse("-") + "|" + codigo + "|" + sedeId;
    }

    public Optional<Valor> resolver(String codigo, UUID sedeId) {
        return cache.get(clave(codigo, sedeId), k -> cargar(codigo, sedeId));
    }

    private Optional<Valor> cargar(String codigo, UUID sedeId) {
        Optional<ParametroGlobal> global = globales.findById(codigo);
        boolean protegido = global.map(ParametroGlobal::isProtegido).orElse(false);
        if (!protegido && ContextoEmpresa.actual().isPresent()) {
            if (sedeId != null) {
                Optional<Parametro> deSede = parametros.deSede(codigo, sedeId);
                if (deSede.isPresent()) {
                    return Optional.of(new Valor(codigo, deSede.get().getValor(), deSede.get().getTipoDato(), "SEDE",
                            sedeId, false));
                }
            }
            Optional<Parametro> deEmpresa = parametros.deEmpresa(codigo);
            if (deEmpresa.isPresent()) {
                return Optional.of(new Valor(codigo, deEmpresa.get().getValor(), deEmpresa.get().getTipoDato(),
                        "EMPRESA", null, false));
            }
        }
        return global.map(g -> new Valor(codigo, g.getValor(), g.getTipoDato(), "GLOBAL", null, g.isProtegido()));
    }

    /**
     * Valor de un parámetro para el usuario actual. Con {@code sedeId}, exige acceso a esa sede (403
     * {@code SEDE_NO_PERMITIDA}); {@link #resolver} y {@link #valor} no lo exigen porque también los usan procesos sin
     * usuario.
     */
    public Valor consultar(String codigo, UUID sedeId) {
        if (sedeId != null) {
            sedes.resolver(sedeId);
        }
        return resolver(codigo, sedeId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Parámetro no definido: " + codigo));
    }

    @Override
    public Optional<String> valor(String codigo, UUID sedeId) {
        return resolver(codigo, sedeId).map(Valor::valor);
    }

    @Override
    @Transactional
    public void establecer(String codigo, String valor, UUID sedeId) {
        if (sedeId == null && DE_EMPRESA.contains(codigo) && !sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Solo quien tiene acceso a todas las sedes cambia "
                            + (MODO_VENTAS.equals(codigo) ? "el modo de ventas" : "la configuración de caja")
                            + " de toda la empresa; indique la sede");
        }
        Optional<ParametroGlobal> global = globales.findById(codigo);
        if (global.map(ParametroGlobal::isProtegido).orElse(false)) {
            throw ErrorNegocio.regla("PARAMETRO_PROTEGIDO",
                    "El parámetro " + codigo + " es protegido por la plataforma y no se puede personalizar");
        }
        Optional<Parametro> deEmpresa = parametros.deEmpresa(codigo);
        String tipo = global.map(ParametroGlobal::getTipoDato)
                .or(() -> deEmpresa.map(Parametro::getTipoDato))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Parámetro no definido: " + codigo + "; créelo primero"));
        TiposDato.validar(codigo, tipo, valor);
        if (sedeId != null) {
            sedes.resolverParaEscribir(sedeId);
        }
        String anterior = resolver(codigo, sedeId).map(Valor::valor).orElse(null);
        Optional<Parametro> existente = sedeId == null ? deEmpresa : parametros.deSede(codigo, sedeId);
        if (existente.isPresent()) {
            existente.get().setValor(valor);
        } else {
            parametros.save(new Parametro(codigo, sedeId, tipo, valor, global.map(ParametroGlobal::getDescripcion).orElse(null)));
        }
        historial.save(new ParametroHistorial(codigo, sedeId, anterior, valor, UsuarioActual.id().orElse(null)));
        cache.invalidateAll();
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "CONFIGURACION.PARAMETRO_CAMBIADO", "PARAMETRO", codigo)
                .sede(sedeId).cambios(cambioValor(codigo, anterior, valor))
                .detalle("nivel", sedeId == null ? "EMPRESA" : "SEDE"));
    }

    @Transactional
    public Valor crear(String codigo, String tipoDato, String valor, String descripcion) {
        if (codigo == null || !codigo.matches("^[A-Z][A-Z0-9_]{1,79}$")) {
            throw ErrorNegocio.validacion("codigo", "El código debe estar en mayúsculas (A-Z, 0-9 y _)");
        }
        TiposDato.validarTipo(tipoDato);
        if (globales.existsById(codigo) || parametros.deEmpresa(codigo).isPresent()) {
            throw ErrorNegocio.conflicto("El parámetro " + codigo + " ya existe");
        }
        TiposDato.validar(codigo, tipoDato, valor);
        parametros.save(new Parametro(codigo, null, tipoDato, valor, descripcion));
        historial.save(new ParametroHistorial(codigo, null, null, valor, UsuarioActual.id().orElse(null)));
        cache.invalidateAll();
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "CONFIGURACION.PARAMETRO_CREADO", "PARAMETRO", codigo)
                .cambios(cambioValor(codigo, null, valor)).detalle("tipoDato", tipoDato));
        return consultar(codigo, null);
    }

    /**
     * Cambios de un parámetro en la empresa. Un usuario sin acceso a todas las sedes ve los cambios de empresa
     * ({@code sedeId} nulo) y solo los de sus sedes.
     */
    @Transactional(readOnly = true)
    public List<Cambio> historial(String codigo) {
        Optional<Set<UUID>> propias = sedes.accesibles();
        return historial.findByCodigoOrderByFechaAsc(codigo).stream()
                .filter(h -> h.getSedeId() == null || propias.map(s -> s.contains(h.getSedeId())).orElse(true))
                .map(h -> new Cambio(h.getCodigo(), h.getSedeId(), h.getValorAnterior(), h.getValorNuevo(),
                        h.getUsuarioId(), h.getFecha()))
                .toList();
    }

    // ---- Globales (operador de plataforma) ----

    @TransaccionControl(readOnly = true)
    public List<Valor> globales() {
        return globales.findAll().stream()
                .map(g -> new Valor(g.getCodigo(), g.getValor(), g.getTipoDato(), "GLOBAL", null, g.isProtegido()))
                .toList();
    }

    @TransaccionControl
    public Valor establecerGlobal(String codigo, String valor) {
        ParametroGlobal g = globales.findById(codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Parámetro global no definido: " + codigo));
        TiposDato.validar(codigo, g.getTipoDato(), valor, g.getMinimo(), g.getMaximo());
        historialGlobal.save(new ParametroGlobalHistorial(codigo, g.getValor(), valor, UsuarioActual.id().orElse(null)));
        g.setValor(valor);
        cache.invalidateAll();
        return new Valor(codigo, valor, g.getTipoDato(), "GLOBAL", null, g.isProtegido());
    }
}
