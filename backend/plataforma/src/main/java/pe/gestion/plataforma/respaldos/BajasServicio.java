package pe.gestion.plataforma.respaldos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.BajaEmpresa;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.NotaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.BajaRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/**
 * Baja de empresas: la pide la empresa, la registra un operador o llega sola tras un vencimiento prolongado. Durante el
 * plazo de retiro la empresa consulta y exporta; al terminar se elimina todo menos un registro mínimo.
 */
@Service
public class BajasServicio {

    private static final Logger log = LoggerFactory.getLogger(BajasServicio.class);
    static final Set<Empresa.Estado> DE_BAJA_POSIBLE = Set.of(Empresa.Estado.ACTIVA, Empresa.Estado.VENCIDA,
            Empresa.Estado.SUSPENDIDA);

    /** Pasos de la eliminación definitiva, en orden; cada uno es idempotente. */
    static final List<String> PASOS = List.of("RESPALDOS", "EXPORTACIONES", "BASES_ANTERIORES", "ARCHIVOS", "BASE",
            "ACCESOS", "DIRECTORIOS", "CONTACTO");

    public record BajaVista(UUID id, String origen, String motivo, UUID autorId, String estadoAnterior,
                            OffsetDateTime fecha, LocalDate eliminarDesde, String estado, String error,
                            OffsetDateTime revertidaEn, OffsetDateTime eliminadaEn) {
        static BajaVista de(BajaEmpresa b) {
            return new BajaVista(b.getId(), b.getOrigen(), b.getMotivo(), b.getAutorId(), b.getEstadoAnterior(),
                    b.getFecha(), b.getEliminarDesde(), b.getEstado(), b.getError(), b.getRevertidaEn(),
                    b.getEliminadaEn());
        }
    }

    private final BajaRepositorio bajas;
    private final EmpresaRepositorio empresas;
    private final NotaRepositorio notas;
    private final Suscripciones suscripciones;
    private final ParametrosRespaldo parametros;
    private final HistorialEmpresas historial;
    private final EstadoEmpresas estados;
    private final RespaldosServicio respaldos;
    private final RestauracionesServicio restauraciones;
    private final ExportacionesServicio exportaciones;
    private final AlmacenArchivos archivos;
    private final AdministradorBasesDatos bd;
    private final FuentesDatosEmpresa fuentes;
    private final CuentasApi cuentas;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;

    BajasServicio(BajaRepositorio bajas, EmpresaRepositorio empresas, NotaRepositorio notas, Suscripciones suscripciones,
                  ParametrosRespaldo parametros, HistorialEmpresas historial, EstadoEmpresas estados,
                  RespaldosServicio respaldos, RestauracionesServicio restauraciones,
                  ExportacionesServicio exportaciones, AlmacenArchivos archivos, AdministradorBasesDatos bd,
                  FuentesDatosEmpresa fuentes, CuentasApi cuentas, NamedParameterJdbcTemplate jdbc,
                  @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.bajas = bajas;
        this.empresas = empresas;
        this.notas = notas;
        this.suscripciones = suscripciones;
        this.parametros = parametros;
        this.historial = historial;
        this.estados = estados;
        this.respaldos = respaldos;
        this.restauraciones = restauraciones;
        this.exportaciones = exportaciones;
        this.archivos = archivos;
        this.bd = bd;
        this.fuentes = fuentes;
        this.cuentas = cuentas;
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(txControl);
    }

    private static String motivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        if (motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo admite hasta 300 caracteres");
        }
        return motivo.trim();
    }

    private Empresa empresa(UUID id) {
        return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
    }

    // ---------- Dar de baja ----------

    /** Baja pedida por la empresa actual, con la sesión de uno de sus usuarios (nunca con un acceso de soporte). */
    public BajaVista pedirPorEmpresa(String motivo, String ruc) {
        if (UsuarioActual.accesoSoporte().isPresent()) {
            throw ErrorNegocio.accesoDenegado("BAJA_SOLO_EMPRESA",
                    "Solo un usuario de la empresa puede darla de baja, no un acceso de soporte");
        }
        String m = motivo(motivo);
        UUID empresaId = ContextoEmpresa.requerida();
        UUID usuario = UsuarioActual.requerido();
        return tx.execute(s -> {
            Empresa e = empresa(empresaId);
            if (ruc == null || !e.getRuc().equals(ruc.trim())) {
                throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "CONFIRMACION_INVALIDA",
                        "El RUC confirmado no es el de la empresa");
            }
            return darDeBaja(e, BajaEmpresa.EMPRESA, m, usuario);
        });
    }

    /** Baja registrada por un operador ADMIN. */
    public BajaVista registrarPorOperador(UUID empresaId, String motivo) {
        String m = motivo(motivo);
        UUID operador = UsuarioActual.id().orElse(null);
        return tx.execute(s -> darDeBaja(empresa(empresaId), BajaEmpresa.OPERADOR, m, operador));
    }

    private BajaVista darDeBaja(Empresa e, String origen, String motivo, UUID autor) {
        if (!DE_BAJA_POSIBLE.contains(e.getEstado())) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BAJA_NO_PERMITIDA",
                    "No se da de baja una empresa en estado " + e.getEstado());
        }
        if (e.isEnMantenimiento()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_EN_MANTENIMIENTO",
                    "La empresa tiene una restauración en curso");
        }
        LocalDate hoy = Fechas.hoy();
        int dias = parametros.diasRetiro();
        Empresa.Estado antes = e.getEstado();
        BajaEmpresa b = bajas.saveAndFlush(new BajaEmpresa(e.getId(), origen, motivo, autor, antes.name(),
                hoy.plusDays(dias)));
        e.setEstado(Empresa.Estado.DADA_DE_BAJA);
        historial.registrar(e.getId(), HistorialEmpresas.BAJA, HistorialEmpresas.detalle(
                "accion", "DADA_DE_BAJA", "origen", origen, "motivo", motivo, "autor", autor, "de", antes,
                "eliminarDesde", b.getEliminarDesde()));
        historial.registrar(e.getId(), HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                "de", antes, "a", Empresa.Estado.DADA_DE_BAJA, "motivo", motivo));
        estados.invalidar(e.getId());
        return BajaVista.de(b);
    }

    /** Fecha de la baja automática de una empresa VENCIDA; vacía si no aplica o está desactivada. */
    public Optional<LocalDate> fechaBajaAutomatica(UUID empresaId) {
        return tx.execute(s -> {
            int dias = parametros.diasVencidaParaBaja();
            Empresa e = empresas.findById(empresaId).orElse(null);
            if (dias == 0 || e == null || e.getEstado() != Empresa.Estado.VENCIDA) return Optional.empty();
            // Vencida desde el día siguiente a su límite; la baja llega al cumplir más de N días vencida.
            return suscripciones.limiteOperacion(empresaId).map(l -> l.plusDays(dias + 1L));
        });
    }

    /** Proceso nocturno: da de baja a las empresas vencidas por más de DIAS_VENCIDA_PARA_BAJA días. */
    public int bajasAutomaticas(LocalDate hoy) {
        int dias = tx.execute(s -> parametros.diasVencidaParaBaja());
        if (dias == 0) return 0;
        List<UUID> vencidas = tx.execute(s -> empresas.findByEstadoIn(Set.of(Empresa.Estado.VENCIDA)).stream()
                .map(Empresa::getId).toList());
        int n = 0;
        for (UUID id : vencidas) {
            try {
                Optional<LocalDate> limite = tx.execute(s -> suscripciones.limiteOperacion(id));
                if (limite.isEmpty() || ChronoUnit.DAYS.between(limite.get(), hoy) <= dias) continue;
                tx.executeWithoutResult(s -> darDeBaja(empresa(id), BajaEmpresa.AUTOMATICA,
                        "Vencida por más de " + dias + " días", null));
                n++;
            } catch (RuntimeException e) {
                log.warn("No se pudo dar de baja automáticamente a la empresa {}: {}", id, e.getMessage());
            }
        }
        return n;
    }

    // ---------- Reversión ----------

    /** Revierte la baja dentro del plazo: la empresa vuelve a ACTIVA o VENCIDA según su suscripción. */
    public BajaVista revertir(UUID empresaId, String motivo) {
        String m = motivo(motivo);
        UUID operador = UsuarioActual.id().orElse(null);
        BajaVista vista = tx.execute(s -> {
            Empresa e = empresa(empresaId);
            BajaEmpresa b = bajas.findByEmpresaIdAndEstado(empresaId, BajaEmpresa.VIGENTE).orElse(null);
            if (e.getEstado() != Empresa.Estado.DADA_DE_BAJA || b == null) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "BAJA_NO_REVERSIBLE", "La empresa no está dada de baja");
            }
            if (!Fechas.hoy().isBefore(b.getEliminarDesde()) || !b.getPasos().isEmpty()) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "BAJA_NO_REVERSIBLE",
                        "El plazo de retiro terminó: la baja ya no se puede revertir");
            }
            b.revertir();
            e.setEstado(Empresa.Estado.ACTIVA);
            historial.registrar(empresaId, HistorialEmpresas.BAJA, HistorialEmpresas.detalle(
                    "accion", "REVERTIDA", "motivo", m, "autor", operador));
            empresas.flush();
            suscripciones.aplicar(empresaId);
            Empresa despues = empresa(empresaId);
            historial.registrar(empresaId, HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                    "de", Empresa.Estado.DADA_DE_BAJA, "a", despues.getEstado(), "motivo", m));
            return BajaVista.de(b);
        });
        estados.invalidar(empresaId);
        return vista;
    }

    public Optional<BajaVista> ultima(UUID empresaId) {
        return tx.execute(s -> bajas.ultimaDe(empresaId).map(BajaVista::de));
    }

    // ---------- Eliminación definitiva ----------

    /** Proceso nocturno: elimina las empresas cuyo plazo de retiro terminó (y reintenta las que fallaron). */
    public int eliminarVencidas(LocalDate hoy) {
        List<UUID> ids = tx.execute(s -> bajas.porEliminar(hoy).stream().map(BajaEmpresa::getId).toList());
        int n = 0;
        for (UUID id : ids) {
            if (eliminar(id)) n++;
        }
        return n;
    }

    private boolean eliminar(UUID bajaId) {
        BajaEmpresa b = tx.execute(s -> bajas.findById(bajaId).orElseThrow());
        UUID empresaId = b.getEmpresaId();
        // Mientras se elimina, la empresa no atiende: su base puede no existir ya.
        String nombreBd = tx.execute(s -> {
            Empresa e = empresa(empresaId);
            e.setEnMantenimiento(true);
            return e.getNombreBd();
        });
        estados.invalidar(empresaId);
        for (String paso : PASOS) {
            if (b.pasoHecho(paso)) continue;
            try {
                ejecutarPaso(paso, empresaId, nombreBd);
                tx.executeWithoutResult(s -> bajas.findById(bajaId).ifPresent(x -> x.marcarPaso(paso)));
                b.marcarPaso(paso);
            } catch (RuntimeException e) {
                log.error("Falló el paso {} de la eliminación de la empresa {}", paso, empresaId, e);
                String m = "Paso " + paso + ": " + RespaldosServicio.mensaje(e);
                tx.executeWithoutResult(s -> bajas.findById(bajaId).ifPresent(x -> x.registrarError(m)));
                return false;
            }
        }
        tx.executeWithoutResult(s -> {
            Empresa e = empresa(empresaId);
            e.setEstado(Empresa.Estado.ELIMINADA);
            e.setEnMantenimiento(false);
            bajas.findById(bajaId).ifPresent(BajaEmpresa::eliminada);
            historial.registrar(empresaId, HistorialEmpresas.BAJA, HistorialEmpresas.detalle(
                    "accion", "ELIMINADA", "baja", bajaId));
            historial.registrar(empresaId, HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                    "de", Empresa.Estado.DADA_DE_BAJA, "a", Empresa.Estado.ELIMINADA, "motivo", "Fin del plazo de retiro"));
        });
        estados.invalidar(empresaId);
        log.info("Empresa {} eliminada definitivamente", empresaId);
        return true;
    }

    private void ejecutarPaso(String paso, UUID empresaId, String nombreBd) {
        switch (paso) {
            case "RESPALDOS" -> respaldos.eliminarTodos(empresaId);
            case "EXPORTACIONES" -> exportaciones.eliminarTodas(empresaId);
            case "BASES_ANTERIORES" -> {
                for (String base : restauraciones.basesAnteriores(empresaId)) {
                    if (!base.equals(nombreBd)) bd.eliminar(base);
                }
            }
            case "ARCHIVOS" -> archivos.eliminarTodo(empresaId);
            case "BASE" -> {
                fuentes.cerrar(empresaId);
                bd.eliminar(nombreBd);
            }
            case "ACCESOS" -> cuentas.quitarEmpresa(empresaId);
            case "DIRECTORIOS" -> tx.executeWithoutResult(s -> {
                Map<String, Object> p = Map.of("e", empresaId);
                jdbc.update("DELETE FROM plataforma.tienda_direccion WHERE empresa_id = :e", p);
                jdbc.update("DELETE FROM plataforma.cuenta_pasarela_directorio WHERE empresa_id = :e", p);
                jdbc.update("DELETE FROM plataforma.canal_atencion_directorio WHERE empresa_id = :e", p);
                jdbc.update("UPDATE plataforma.acceso_soporte SET cerrado_en = now() "
                        + "WHERE empresa_id = :e AND cerrado_en IS NULL", p);
            });
            case "CONTACTO" -> tx.executeWithoutResult(s -> {
                empresa(empresaId).borrarContacto();
                notas.deleteAll(notas.findByEmpresaIdOrderByCreadoEnDesc(empresaId));
            });
            default -> throw new IllegalStateException("Paso desconocido: " + paso);
        }
    }

    /** Empresas con una eliminación ya empezada: siguen fuera de servicio aunque la aplicación se reinicie. */
    boolean eliminacionEmpezada(UUID empresaId) {
        return bajas.findByEmpresaIdAndEstado(empresaId, BajaEmpresa.VIGENTE)
                .map(b -> !b.getPasos().isEmpty() || !Fechas.hoy().isBefore(b.getEliminarDesde()))
                .orElse(false);
    }
}
