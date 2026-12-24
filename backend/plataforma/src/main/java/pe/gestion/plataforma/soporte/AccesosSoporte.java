package pe.gestion.plataforma.soporte;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.OperadorRevocado;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.AccesoSoporte;
import pe.gestion.plataforma.control.AccesoSoporteRegistro;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Modulo;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.ModuloRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.AccesoRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.RegistroSoporteRepositorio;
import pe.gestion.plataforma.empresas.HistorialEmpresas;

/** Accesos temporales y auditados de los operadores a las empresas. */
@Service
public class AccesosSoporte {

    private static final Logger log = LoggerFactory.getLogger(AccesosSoporte.class);
    public static final String SOPORTE_ESCRITURA = "SOPORTE_ESCRITURA";

    /**
     * Lo que el filtro necesita saber de un acceso. Un token de soporte solo sirve si el acceso sigue abierto y su
     * operador sigue siendo un operador activo con rol ADMIN o SOPORTE.
     */
    public record Estado(UUID empresaId, String modo, OffsetDateTime fin, boolean cerrado, boolean operadorVigente) {
        public boolean abierto() {
            return !cerrado && operadorVigente && OffsetDateTime.now().isBefore(fin);
        }
    }

    public record AccesoVista(UUID id, UUID empresaId, UUID operadorId, String operador, String motivo, String modo,
                              OffsetDateTime inicio, OffsetDateTime fin, String estado, OffsetDateTime cerradoEn,
                              UUID revocadoPor, long solicitudes, String motivoCierre) {}

    public record RegistroVista(String metodo, String ruta, int estadoHttp, OffsetDateTime fecha) {}

    public record Detalle(AccesoVista acceso, List<RegistroVista> registro) {}

    public record Apertura(AccesoVista acceso, String token, OffsetDateTime expiraEn) {}

    private final AccesoRepositorio accesos;
    private final RegistroSoporteRepositorio registros;
    private final EmpresaRepositorio empresas;
    private final EmpresaModuloRepositorio contrataciones;
    private final ModuloRepositorio modulos;
    private final CuentasApi cuentas;
    private final Parametros parametros;
    private final HistorialEmpresas historial;
    private final TransactionTemplate txControl;
    private final Cache<UUID, Optional<Estado>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(10)).maximumSize(10_000).build();

    AccesosSoporte(AccesoRepositorio accesos, RegistroSoporteRepositorio registros, EmpresaRepositorio empresas,
                   EmpresaModuloRepositorio contrataciones, ModuloRepositorio modulos, CuentasApi cuentas,
                   Parametros parametros, HistorialEmpresas historial,
                   @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.accesos = accesos;
        this.registros = registros;
        this.empresas = empresas;
        this.contrataciones = contrataciones;
        this.modulos = modulos;
        this.cuentas = cuentas;
        this.parametros = parametros;
        this.historial = historial;
        this.txControl = new TransactionTemplate(txControl);
    }

    private AccesoVista vista(AccesoSoporte a) {
        String operador = cuentas.cuenta(a.getOperadorId()).map(CuentasApi.Cuenta::nombre).orElse(null);
        return new AccesoVista(a.getId(), a.getEmpresaId(), a.getOperadorId(), operador, a.getMotivo(), a.getModo(),
                a.getInicio(), a.getFin(), a.estado(OffsetDateTime.now()), a.getCerradoEn(),
                a.getRevocadoPorUsuario(), registros.countByAccesoId(a.getId()), a.getMotivoCierre());
    }

    private Detalle detalle(AccesoSoporte a) {
        return new Detalle(vista(a), registros.findByAccesoIdOrderByFecha(a.getId()).stream()
                .map(r -> new RegistroVista(r.getMetodo(), r.getRuta(), r.getEstadoHttp(), r.getFecha())).toList());
    }

    /**
     * Permisos que nunca lleva un token de soporte: con ellos el operador podría crearse una cuenta propia en la
     * empresa (usuarios, invitaciones, roles) o llevarse todos sus datos (exportación), fuera del acceso registrado.
     */
    static final Set<String> EXCLUIDOS_SOPORTE = Set.of("CONFIGURACION:USUARIOS", "CONFIGURACION:ROLES",
            "CONFIGURACION:EXPORTAR_DATOS");

    /** Permisos de los módulos contratados y vigentes de la empresa, sin los excluidos del soporte. */
    private Set<String> permisos(UUID empresaId) {
        LocalDate hoy = Fechas.hoy();
        List<String> vigentes = contrataciones.findByEmpresaId(empresaId).stream()
                .filter(m -> !m.getInicio().isAfter(hoy) && (m.getFin() == null || !m.getFin().isBefore(hoy)))
                .map(EmpresaModulo::getModulo).toList();
        Set<String> r = new TreeSet<>();
        modulos.findAllById(vigentes).forEach(m -> r.addAll(m.getPermisos()));
        r.removeAll(EXCLUIDOS_SOPORTE);
        return r;
    }

    private boolean escrituraPermitida(UUID empresaId) {
        try {
            return ContextoEmpresa.ejecutarComo(empresaId,
                    () -> parametros.valor(SOPORTE_ESCRITURA, null).map(v -> "true".equalsIgnoreCase(v.trim())).orElse(false));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------- Operador ----------

    public Apertura abrir(UUID empresaId, String motivo, Integer minutos, String modo) {
        if (motivo == null || motivo.isBlank() || motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio, de hasta 300 caracteres");
        }
        if (minutos == null || minutos < 15 || minutos > 240) {
            throw ErrorNegocio.validacion("minutos", "La duración va de 15 a 240 minutos");
        }
        String m = modo == null ? AccesoSoporte.LECTURA : modo;
        if (!AccesoSoporte.LECTURA.equals(m) && !AccesoSoporte.COMPLETO.equals(m)) {
            throw ErrorNegocio.validacion("modo", "El modo debe ser LECTURA o COMPLETO");
        }
        UUID operador = UsuarioActual.requerido();
        Empresa e = empresas.findById(empresaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
        if (e.getEstado() != Empresa.Estado.ACTIVA && e.getEstado() != Empresa.Estado.VENCIDA
                && e.getEstado() != Empresa.Estado.SUSPENDIDA) {
            throw ErrorNegocio.conflicto("La empresa no está disponible para soporte (estado " + e.getEstado() + ")");
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        Optional<AccesoSoporte> abierto = accesos.findByEmpresaIdAndOperadorIdAndCerradoEnIsNull(empresaId, operador)
                .stream().filter(a -> a.abierto(ahora)).findFirst();
        if (abierto.isPresent()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ACCESO_ABIERTO", "Ya tiene un acceso abierto a esta empresa")
                    .con("accesoId", abierto.get().getId());
        }
        if (AccesoSoporte.COMPLETO.equals(m) && !escrituraPermitida(empresaId)) {
            throw ErrorNegocio.regla("SOPORTE_ESCRITURA_NO_PERMITIDA",
                    "La empresa no permite soporte con escritura (parámetro SOPORTE_ESCRITURA)");
        }
        Set<String> permisos = permisos(empresaId);
        AccesoSoporte a = txControl.execute(tx -> {
            AccesoSoporte nuevo = accesos.save(new AccesoSoporte(empresaId, operador, motivo.trim(), m, minutos));
            historial.registrar(empresaId, HistorialEmpresas.SOPORTE, HistorialEmpresas.detalle("accion", "APERTURA",
                    "accesoId", nuevo.getId(), "modo", m, "minutos", minutos, "motivo", motivo.trim()));
            return nuevo;
        });
        String token = cuentas.tokenSoporte(operador, empresaId, permisos, a.getId(), m, a.getFin().toInstant());
        return new Apertura(txControl.execute(tx -> vista(a)), token, a.getFin());
    }

    @TransaccionControl
    public AccesoVista cerrar(UUID accesoId) {
        AccesoSoporte a = accesos.findById(accesoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Acceso no encontrado"));
        if (!a.getOperadorId().equals(UsuarioActual.requerido())) {
            throw ErrorNegocio.accesoDenegado("ACCESO_AJENO", "Solo el operador del acceso puede cerrarlo");
        }
        if (a.abierto(OffsetDateTime.now())) {
            a.cerrar();
            historial.registrar(a.getEmpresaId(), HistorialEmpresas.SOPORTE,
                    HistorialEmpresas.detalle("accion", "CIERRE", "accesoId", accesoId));
        }
        invalidarTrasCommit(accesoId);
        return vista(a);
    }

    @TransaccionControl(readOnly = true)
    public List<AccesoVista> deEmpresa(UUID empresaId) {
        return accesos.findByEmpresaIdOrderByInicioDesc(empresaId).stream().map(this::vista).toList();
    }

    @TransaccionControl(readOnly = true)
    public Detalle consultar(UUID accesoId) {
        return detalle(accesos.findById(accesoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Acceso no encontrado")));
    }

    // ---------- Empresa ----------

    private AccesoSoporte deEmpresaActual(UUID accesoId) {
        UUID empresa = ContextoEmpresa.requerida();
        return accesos.findById(accesoId).filter(a -> a.getEmpresaId().equals(empresa))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Acceso no encontrado"));
    }

    @TransaccionControl(readOnly = true)
    public List<AccesoVista> deEmpresaActual() {
        return deEmpresa(ContextoEmpresa.requerida());
    }

    @TransaccionControl(readOnly = true)
    public Detalle consultarDeEmpresa(UUID accesoId) {
        return detalle(deEmpresaActual(accesoId));
    }

    @TransaccionControl
    public AccesoVista revocar(UUID accesoId) {
        AccesoSoporte a = deEmpresaActual(accesoId);
        if (!a.abierto(OffsetDateTime.now())) {
            throw ErrorNegocio.conflicto("El acceso ya no está abierto");
        }
        UUID usuario = UsuarioActual.requerido();
        a.revocar(usuario);
        historial.registrar(a.getEmpresaId(), HistorialEmpresas.SOPORTE,
                HistorialEmpresas.detalle("accion", "REVOCACION", "accesoId", accesoId, "usuario", usuario));
        invalidarTrasCommit(accesoId);
        return vista(a);
    }

    /**
     * Un operador desactivado o con otro rol pierde en el mismo momento todos sus accesos abiertos. Corre dentro de la
     * transacción del cambio de operador: si el cierre falla, el cambio también se revierte.
     */
    @EventListener
    void alRevocarOperador(OperadorRevocado evento) {
        OffsetDateTime ahora = OffsetDateTime.now();
        for (AccesoSoporte a : accesos.findByOperadorIdAndCerradoEnIsNull(evento.operadorId())) {
            if (a.abierto(ahora)) {
                a.cerrarPor(evento.motivo());
                historial.registrar(a.getEmpresaId(), HistorialEmpresas.SOPORTE, HistorialEmpresas.detalle(
                        "accion", "CIERRE", "accesoId", a.getId(), "motivo", evento.motivo()));
            }
            invalidarTrasCommit(a.getId());
        }
    }

    /** Vacía la caché del acceso después del commit, para que una lectura concurrente no guarde el estado anterior. */
    private void invalidarTrasCommit(UUID accesoId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.invalidate(accesoId);
                }
            });
        } else {
            cache.invalidate(accesoId);
        }
    }

    /** Si el operador sigue activo, es operador y tiene un rol que puede usar soporte. */
    private boolean operadorVigente(UUID operadorId) {
        boolean cuentaActiva = cuentas.cuenta(operadorId).map(CuentasApi.Cuenta::activo).orElse(false);
        return cuentaActiva && cuentas.buscarOperador(operadorId)
                .filter(o -> o.activo() && ("ADMIN".equals(o.rol()) || "SOPORTE".equals(o.rol()))).isPresent();
    }

    // ---------- Filtro ----------

    /** Estado del acceso para el filtro de cada solicitud (caché de 10 s, invalidada al cerrar o revocar). */
    public Optional<Estado> estado(UUID accesoId) {
        return cache.get(accesoId, id -> txControl.execute(tx -> accesos.findById(id)
                .map(a -> new Estado(a.getEmpresaId(), a.getModo(), a.getFin(), a.getCerradoEn() != null,
                        operadorVigente(a.getOperadorId())))));
    }

    /** Registra una solicitud hecha con el acceso; un fallo solo queda en el log. */
    public void registrar(UUID accesoId, String metodo, String ruta, int estadoHttp) {
        try {
            txControl.executeWithoutResult(tx -> registros.save(new AccesoSoporteRegistro(accesoId, metodo, ruta, estadoHttp)));
        } catch (RuntimeException e) {
            log.warn("No se pudo registrar la solicitud del acceso de soporte {}: {}", accesoId, e.getMessage());
        }
    }
}
