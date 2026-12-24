package pe.gestion.plataforma.respaldos;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.compartido.respaldo.TablasBase;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.BajaEmpresa;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.BajaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RespaldoRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RestauracionRepositorio;
import pe.gestion.plataforma.control.Respaldo;
import pe.gestion.plataforma.control.Restauracion;
import pe.gestion.plataforma.empresas.EstadoEmpresas;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.empresas.MigradorEmpresas;

/**
 * Restauración de un respaldo en una base nueva: la base vigente no se toca hasta el cambio final, y ante cualquier
 * fallo la empresa sigue en su base y sus archivos de siempre.
 */
@Service
public class RestauracionesServicio {

    private static final Logger log = LoggerFactory.getLogger(RestauracionesServicio.class);
    private static final DateTimeFormatter SELLO = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public record RestauracionVista(UUID id, UUID respaldoId, UUID respaldoPrevioId, String estado,
                                    OffsetDateTime creadoEn, OffsetDateTime terminadoEn, String motivo,
                                    UUID operadorId, String error, String baseAnterior,
                                    OffsetDateTime anteriorEliminadaEn) {
        static RestauracionVista de(Restauracion r) {
            return new RestauracionVista(r.getId(), r.getRespaldoId(), r.getRespaldoPrevioId(), r.getEstado(),
                    r.getCreadoEn(), r.getTerminadoEn(), r.getMotivo(), r.getOperadorId(), r.getError(),
                    r.getBaseAnterior(), r.getAnteriorEliminadaEn());
        }
    }

    private final RestauracionRepositorio restauraciones;
    private final BajaRepositorio bajas;
    private final RespaldoRepositorio respaldos;
    private final EmpresaRepositorio empresas;
    private final RespaldosServicio servicioRespaldos;
    private final PaqueteRespaldo paquete;
    private final AdministradorBasesDatos bd;
    private final FuentesDatosEmpresa fuentes;
    private final AlmacenArchivos archivos;
    private final EstadoEmpresas estados;
    private final MigradorEmpresas migrador;
    private final HistorialEmpresas historial;
    private final ParametrosRespaldo parametros;
    private final TransactionTemplate tx;

    RestauracionesServicio(RestauracionRepositorio restauraciones, BajaRepositorio bajas, RespaldoRepositorio respaldos,
                           EmpresaRepositorio empresas, RespaldosServicio servicioRespaldos, PaqueteRespaldo paquete,
                           AdministradorBasesDatos bd, FuentesDatosEmpresa fuentes, AlmacenArchivos archivos,
                           EstadoEmpresas estados, MigradorEmpresas migrador, HistorialEmpresas historial,
                           ParametrosRespaldo parametros,
                           @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.restauraciones = restauraciones;
        this.bajas = bajas;
        this.respaldos = respaldos;
        this.empresas = empresas;
        this.servicioRespaldos = servicioRespaldos;
        this.paquete = paquete;
        this.bd = bd;
        this.fuentes = fuentes;
        this.archivos = archivos;
        this.estados = estados;
        this.migrador = migrador;
        this.historial = historial;
        this.parametros = parametros;
        this.tx = new TransactionTemplate(txControl);
    }

    static String preparacion(UUID restauracionId) {
        return "restaurando-" + restauracionId;
    }

    static String anterior(UUID restauracionId) {
        return "anterior-" + restauracionId;
    }

    /** Nombre de la base nueva: el de la empresa con un sello de fecha. */
    static String baseNueva(UUID empresaId, OffsetDateTime ahora) {
        return "emp_" + empresaId.toString().replace("-", "") + "_r" + ahora.format(SELLO);
    }

    // ---------- Pedido ----------

    public RestauracionVista solicitar(UUID empresaId, UUID respaldoId, String motivo, String ruc) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        if (motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo admite hasta 300 caracteres");
        }
        UUID operador = UsuarioActual.id().orElse(null);
        try {
            return tx.execute(s -> {
                Empresa e = empresas.findById(empresaId)
                        .orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
                if (ruc == null || !e.getRuc().equals(ruc.trim())) {
                    throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "CONFIRMACION_INVALIDA",
                            "El RUC confirmado no es el de la empresa");
                }
                Respaldo r = respaldos.findByIdAndEmpresaId(respaldoId, empresaId)
                        .orElseThrow(() -> ErrorNegocio.noEncontrado("Respaldo no encontrado"));
                if (!r.restaurable()) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_NO_RESTAURABLE",
                            "Solo se restaura un respaldo COMPLETADO; este está " + r.getEstado());
                }
                if (!RespaldosServicio.RESPALDABLES.contains(e.getEstado())) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_NO_RESTAURABLE",
                            "No se restaura una empresa en estado " + e.getEstado());
                }
                if (restauraciones.existsByEmpresaIdAndEstado(empresaId, Restauracion.EN_CURSO)) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "RESTAURACION_EN_CURSO",
                            "La empresa ya tiene una restauración en curso");
                }
                if (respaldos.existsByEmpresaIdAndEstado(empresaId, Respaldo.EN_CURSO)) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_EN_CURSO",
                            "Espere a que termine el respaldo en curso de la empresa");
                }
                Restauracion nueva = restauraciones.saveAndFlush(
                        new Restauracion(empresaId, respaldoId, motivo.trim(), operador));
                e.setEnMantenimiento(true);
                estados.invalidar(empresaId);
                return RestauracionVista.de(nueva);
            });
        } catch (DataIntegrityViolationException ex) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESTAURACION_EN_CURSO",
                    "La empresa ya tiene una restauración en curso");
        }
    }

    // ---------- Ejecución ----------

    public Optional<UUID> ejecutarSiguiente() {
        UUID id = tx.execute(s -> restauraciones.siguientePendiente().map(r -> {
            r.iniciar();
            return r.getId();
        }).orElse(null));
        if (id == null) return Optional.empty();
        ejecutar(id);
        return Optional.of(id);
    }

    public int ejecutarPendientes() {
        int n = 0;
        while (ejecutarSiguiente().isPresent()) n++;
        return n;
    }

    private void ejecutar(UUID restauracionId) {
        Restauracion rest = tx.execute(s -> restauraciones.findById(restauracionId).orElseThrow());
        UUID empresaId = rest.getEmpresaId();
        String prep = preparacion(restauracionId);
        String ant = anterior(restauracionId);
        String nueva = baseNueva(empresaId, OffsetDateTime.now(RespaldosServicio.LIMA));
        boolean baseCreada = false;
        try {
            Respaldo respaldo = tx.execute(s -> respaldos.findById(rest.getRespaldoId()).orElseThrow());
            Optional<String> problema = servicioRespaldos.verificar(respaldo.getId());
            if (problema.isPresent()) {
                throw new IllegalStateException("El respaldo no pasó la verificación: " + problema.get());
            }
            Respaldo previo = servicioRespaldos.respaldarAhora(empresaId, Respaldo.PREVIO_RESTAURACION,
                    "Antes de restaurar el respaldo del " + respaldo.getCreadoEn().toLocalDate(), rest.getOperadorId());
            tx.executeWithoutResult(s -> restauraciones.findById(restauracionId).ifPresent(x -> {
                x.setRespaldoPrevioId(previo.getId());
                x.setBaseNueva(nueva);
            }));
            if (!Respaldo.COMPLETADO.equals(previo.getEstado())) {
                throw new IllegalStateException("No se pudo tomar el respaldo previo: " + previo.getError());
            }
            bd.eliminar(nueva);
            bd.crearSiNoExiste(nueva);
            baseCreada = true;
            cargar(respaldo, empresaId, nueva, prep);
            migrarHastaActual(nueva);

            String baseAnterior = tx.execute(s -> empresas.findById(empresaId).orElseThrow().getNombreBd());
            archivos.activarPreparacion(empresaId, prep, ant);
            // Se cambia la base con la empresa aún en mantenimiento; se cierra el pool de la base anterior y recién
            // entonces vuelve a operar, para que ninguna petición escriba en la base que se deja.
            tx.executeWithoutResult(s -> {
                Empresa e = empresas.findById(empresaId).orElseThrow();
                e.setNombreBd(nueva);
                restauraciones.findById(restauracionId).ifPresent(x -> x.completar(baseAnterior));
                historial.registrar(empresaId, HistorialEmpresas.RESTAURACION, HistorialEmpresas.detalle(
                        "respaldo", respaldo.getId(), "fechaRespaldo", respaldo.getCreadoEn(), "previo", previo.getId(),
                        "motivo", rest.getMotivo(), "baseAnterior", baseAnterior));
            });
            estados.invalidar(empresaId);
            fuentes.cerrar(empresaId);
            salirDeMantenimiento(empresaId);
            try {
                migrador.migrar(empresaId, nueva); // registra la versión y vuelve a proyectar los módulos
            } catch (RuntimeException e) {
                log.warn("La empresa {} quedó restaurada pero no se pudo registrar su esquema: {}", empresaId,
                        e.getMessage());
            }
            log.info("Empresa {} restaurada desde el respaldo {}", empresaId, respaldo.getId());
        } catch (Exception | Error e) {
            log.error("Falló la restauración {} de la empresa {}", restauracionId, empresaId, e);
            fallar(restauracionId, RespaldosServicio.mensaje(e), baseCreada ? nueva : null);
            if (e instanceof Error error) throw error;
        }
    }

    private void salirDeMantenimiento(UUID empresaId) {
        tx.executeWithoutResult(s -> empresas.findById(empresaId).ifPresent(e -> e.setEnMantenimiento(false)));
        estados.invalidar(empresaId);
    }

    /**
     * Deja la restauración FALLIDA y a la empresa en su base y sus archivos originales: devuelve los archivos si el
     * cambio empezó (aunque haya quedado a medias), borra la base nueva y la preparación y la saca de mantenimiento. Si
     * el cambio de base llegó a confirmarse (la restauración figura COMPLETADA), no deshace nada: solo la saca de
     * mantenimiento. Nunca borra la base que la empresa usa.
     */
    private void fallar(UUID restauracionId, String mensaje, String baseNueva) {
        try {
            Restauracion r = tx.execute(s -> restauraciones.findById(restauracionId).orElseThrow());
            UUID empresaId = r.getEmpresaId();
            if (Restauracion.COMPLETADA.equals(r.getEstado())) {
                log.warn("La restauración {} quedó completada pese al error: {}", restauracionId, mensaje);
                fuentes.cerrar(empresaId);
                salirDeMantenimiento(empresaId);
                return;
            }
            try {
                if (archivos.revertirActivacion(empresaId, preparacion(restauracionId), anterior(restauracionId))) {
                    log.info("Se devolvieron los archivos originales de la empresa {}", empresaId);
                }
            } catch (RuntimeException e) {
                log.error("No se pudieron devolver los archivos de la empresa {}", empresaId, e);
            }
            String enUso = tx.execute(s -> empresas.findById(empresaId).map(Empresa::getNombreBd).orElse(null));
            if (baseNueva != null && !baseNueva.equals(enUso)) {
                try {
                    bd.eliminar(baseNueva);
                } catch (RuntimeException e) {
                    log.error("No se pudo eliminar la base a medio restaurar {}", baseNueva, e);
                }
            }
            try {
                archivos.descartar(empresaId, preparacion(restauracionId));
            } catch (RuntimeException e) {
                log.warn("No se pudo borrar la preparación de archivos de {}", restauracionId);
            }
            tx.executeWithoutResult(s -> {
                restauraciones.findById(restauracionId).ifPresent(x -> x.fallar(mensaje));
                empresas.findById(empresaId).ifPresent(e -> e.setEnMantenimiento(false));
            });
            estados.invalidar(empresaId);
        } catch (RuntimeException e) {
            log.error("No se pudo registrar la falla de la restauración {}; se resolverá al reiniciar", restauracionId, e);
        }
    }

    private Flyway flyway(HikariDataSource ds, String version) {
        var cfg = Flyway.configure().dataSource(ds).locations(MigradorEmpresas.UBICACION);
        if (version != null) cfg.target(version);
        return cfg.load();
    }

    private void migrarHastaActual(String nueva) {
        try (HikariDataSource ds = fuentes.crearPool(nueva, 2, "restauracion-" + nueva)) {
            flyway(ds, null).migrate();
        }
    }

    /**
     * Crea la estructura en la versión del respaldo, vacía las semillas, carga las tablas en el orden del respaldo, los
     * archivos en la preparación y las secuencias, y comprueba los conteos. Todo en una transacción de la base nueva.
     */
    private void cargar(Respaldo respaldo, UUID empresaId, String nueva, String prep)
            throws IOException, SQLException {
        String version;
        try (InputStream in = servicioRespaldos.abrir(respaldo)) {
            version = paquete.manifiesto(in).version();
        }
        try (HikariDataSource ds = fuentes.crearPool(nueva, 2, "restauracion-" + nueva)) {
            flyway(ds, version).migrate();
        }
        try (Connection c = bd.conectar(nueva); InputStream in = servicioRespaldos.abrir(respaldo)) {
            c.setAutoCommit(false);
            List<TablasBase.Secuencia> secuencias = new ArrayList<>();
            paquete.leer(in, new PaqueteRespaldo.Lector() {
                @Override
                public void manifiesto(PaqueteRespaldo.Manifiesto m) throws SQLException {
                    secuencias.addAll(m.secuencias());
                    List<String> existentes = TablasBase.tablas(c).stream().map(TablasBase.Tabla::nombre).toList();
                    for (String t : PaqueteRespaldo.nombres(m.tablas())) {
                        if (!existentes.contains(t)) {
                            throw new IllegalStateException("La tabla " + t + " del respaldo no existe en la versión "
                                    + m.version());
                        }
                    }
                    TablasBase.vaciar(c, existentes);
                }

                @Override
                public void tabla(PaqueteRespaldo.TablaInfo tabla, InputStream csv) throws SQLException {
                    TablasBase.importar(c, tabla.nombre(), tabla.columnas(), csv);
                }

                @Override
                public void archivo(String ruta, InputStream contenido) {
                    archivos.prepararArchivo(empresaId, prep, ruta, contenido);
                }

                @Override
                public void conteos(PaqueteRespaldo.Conteos conteos) throws SQLException {
                    for (TablasBase.Secuencia s : secuencias) TablasBase.fijarSecuencia(c, s);
                    for (Map.Entry<String, Long> e : conteos.filas().entrySet()) {
                        long cargadas = TablasBase.contar(c, e.getKey());
                        if (cargadas != e.getValue()) {
                            throw new IllegalStateException("La tabla " + e.getKey() + " tiene " + cargadas
                                    + " filas y el respaldo indica " + e.getValue());
                        }
                    }
                }
            });
            c.commit();
        }
    }

    // ---------- Consulta, limpieza y reanudación ----------

    public List<RestauracionVista> listar(UUID empresaId) {
        return tx.execute(s -> {
            empresas.findById(empresaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
            return restauraciones.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream()
                    .map(RestauracionVista::de).toList();
        });
    }

    /** Elimina las bases y los archivos anteriores de las restauraciones que pasaron su retención. */
    public int limpiarAnteriores(OffsetDateTime ahora) {
        int dias = tx.execute(s -> parametros.retencionRestauracion());
        List<Restauracion> vencidas = tx.execute(s -> restauraciones.anterioresVencidas(ahora.minusDays(dias)));
        int n = 0;
        for (Restauracion r : vencidas) {
            try {
                String vigente = tx.execute(s -> empresas.findById(r.getEmpresaId()).map(Empresa::getNombreBd).orElse(null));
                if (!r.getBaseAnterior().equals(vigente)) bd.eliminar(r.getBaseAnterior());
                archivos.descartar(r.getEmpresaId(), anterior(r.getId()));
                tx.executeWithoutResult(s -> restauraciones.findById(r.getId()).ifPresent(Restauracion::anteriorEliminada));
                n++;
            } catch (RuntimeException e) {
                log.warn("No se pudo eliminar la base anterior {}: {}", r.getBaseAnterior(), e.getMessage());
            }
        }
        return n;
    }

    /** Al arrancar: una restauración EN_CURSO quedó interrumpida; falla y la empresa sale de mantenimiento. */
    public void reanudar() {
        List<Restauracion> enCurso = tx.execute(s -> restauraciones.findByEstado(Restauracion.EN_CURSO));
        for (Restauracion r : enCurso) {
            fallar(r.getId(), "Interrumpida por reinicio", r.getBaseNueva());
        }
        // Una empresa en mantenimiento sin restauración en curso (caída a mitad del cambio) vuelve a operar, salvo
        // que su eliminación definitiva ya haya empezado: esa sigue fuera de servicio hasta terminar.
        tx.executeWithoutResult(s -> empresas.findByEnMantenimientoTrue().forEach(e -> {
            boolean eliminando = bajas.findByEmpresaIdAndEstado(e.getId(), BajaEmpresa.VIGENTE)
                    .map(b -> !b.getPasos().isEmpty()).orElse(false);
            if (!eliminando && !restauraciones.existsByEmpresaIdAndEstado(e.getId(), Restauracion.EN_CURSO)) {
                e.setEnMantenimiento(false);
                estados.invalidar(e.getId());
            }
        }));
    }

    /** Bases anteriores que siguen existiendo (para la eliminación definitiva de la empresa). */
    List<String> basesAnteriores(UUID empresaId) {
        return tx.execute(s -> restauraciones.findByEmpresaId(empresaId).stream()
                .filter(r -> r.getBaseAnterior() != null && r.getAnteriorEliminadaEn() == null)
                .map(Restauracion::getBaseAnterior).toList());
    }
}
