package pe.gestion.plataforma.respaldos;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.compartido.archivos.AlmacenRespaldos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.respaldo.CifradoFlujo;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RespaldoRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RestauracionRepositorio;
import pe.gestion.plataforma.control.Respaldo;
import pe.gestion.plataforma.control.Restauracion;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.observabilidad.MetricasProcesos;

/**
 * Respaldos de cada empresa: el automático nocturno, el manual de un operador y el previo a una restauración. Cada
 * respaldo se cifra por flujo, se guarda con su huella SHA-256 y se verifica al terminar.
 */
@Service
public class RespaldosServicio {

    private static final Logger log = LoggerFactory.getLogger(RespaldosServicio.class);
    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final String SIN_CLAVE = "Respaldos desactivados: falta RESPALDOS_CLAVE_CIFRADO";
    /** Estados de empresa que se respaldan. */
    static final Set<Empresa.Estado> RESPALDABLES = Set.of(Empresa.Estado.ACTIVA, Empresa.Estado.VENCIDA,
            Empresa.Estado.SUSPENDIDA);
    private static final int MAX_INTENTOS = 3;

    public record RespaldoVista(UUID id, String tipo, String estado, OffsetDateTime creadoEn,
                                OffsetDateTime terminadoEn, String versionEsquema, Long tamano, Map<String, Long> filas,
                                Integer archivos, Long tamanoArchivos, String motivo, UUID operadorId, String error) {
        static RespaldoVista de(Respaldo r) {
            return new RespaldoVista(r.getId(), r.getTipo(), r.getEstado(), r.getCreadoEn(), r.getTerminadoEn(),
                    r.getVersionEsquema(), r.getTamano(), r.getFilas(), r.getArchivos(), r.getTamanoArchivos(),
                    r.getMotivo(), r.getOperadorId(), r.getError());
        }
    }

    public record RespaldoFallido(UUID empresaId, String ruc, String razonSocial, String causa,
                                  OffsetDateTime ultimoCorrecto) {}

    private final RespaldoRepositorio respaldos;
    private final RestauracionRepositorio restauraciones;
    private final EmpresaRepositorio empresas;
    private final AlmacenRespaldos almacen;
    private final PaqueteRespaldo paquete;
    private final ClavesRespaldo claves;
    private final ParametrosRespaldo parametros;
    private final HistorialEmpresas historial;
    private final TransactionTemplate tx;
    private final MetricasProcesos metricas;

    RespaldosServicio(RespaldoRepositorio respaldos, RestauracionRepositorio restauraciones,
                      EmpresaRepositorio empresas, AlmacenRespaldos almacen, PaqueteRespaldo paquete,
                      ClavesRespaldo claves, ParametrosRespaldo parametros, HistorialEmpresas historial,
                      @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl,
                      MetricasProcesos metricas) {
        this.metricas = metricas;
        this.respaldos = respaldos;
        this.restauraciones = restauraciones;
        this.empresas = empresas;
        this.almacen = almacen;
        this.paquete = paquete;
        this.claves = claves;
        this.parametros = parametros;
        this.historial = historial;
        this.tx = new TransactionTemplate(txControl);
    }

    static String hoyTexto() {
        return LocalDate.now(LIMA).toString();
    }

    static String mensaje(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && (t.getMessage() == null || t instanceof java.io.UncheckedIOException)) {
            t = t.getCause();
        }
        String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        return m.length() > 2000 ? m.substring(0, 2000) : m;
    }

    private static UUID operadorActual() {
        return UsuarioActual.rolOperador().isPresent() ? UsuarioActual.id().orElse(null) : null;
    }

    private Empresa empresa(UUID id) {
        return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
    }

    // ---------- Pedidos ----------

    /** Respaldo manual pedido por un operador: queda EN_CURSO y lo toma el ejecutor. */
    public RespaldoVista solicitar(UUID empresaId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        if (motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo admite hasta 300 caracteres");
        }
        UUID operador = operadorActual();
        try {
            return tx.execute(s -> {
                Empresa e = empresa(empresaId);
                if (!RESPALDABLES.contains(e.getEstado())) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_NO_RESPALDABLE",
                            "No se respalda una empresa en estado " + e.getEstado());
                }
                if (e.isEnMantenimiento()) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_EN_MANTENIMIENTO",
                            "La empresa está en mantenimiento (restauración o eliminación en curso)");
                }
                if (respaldos.existsByEmpresaIdAndEstado(empresaId, Respaldo.EN_CURSO)) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_EN_CURSO",
                            "La empresa ya tiene un respaldo en curso");
                }
                Respaldo r = respaldos.saveAndFlush(new Respaldo(empresaId, Respaldo.MANUAL, LocalDate.now(LIMA),
                        motivo.trim(), operador));
                return RespaldoVista.de(r);
            });
        } catch (DataIntegrityViolationException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_EN_CURSO", "La empresa ya tiene un respaldo en curso");
        }
    }

    /**
     * Encola el respaldo automático del día de cada empresa respaldable que aún no lo tiene. Con {@code soloEstas}
     * se limita a esas empresas (pruebas); nulo recorre todas.
     */
    public int encolarNocturno(LocalDate dia, Collection<UUID> soloEstas) {
        List<UUID> ids = tx.execute(s -> empresas.findByEstadoIn(RESPALDABLES).stream()
                .filter(e -> !e.isEnMantenimiento())
                .map(Empresa::getId)
                .filter(id -> soloEstas == null || soloEstas.contains(id))
                .toList());
        int encolados = 0;
        for (UUID id : ids) {
            try {
                Boolean nuevo = tx.execute(s -> {
                    if (respaldos.tieneAutomaticoDelDia(id, dia) || respaldos.existsByEmpresaIdAndEstado(id, Respaldo.EN_CURSO)) {
                        return false;
                    }
                    respaldos.saveAndFlush(new Respaldo(id, Respaldo.AUTOMATICO, dia, null, null));
                    return true;
                });
                if (Boolean.TRUE.equals(nuevo)) encolados++;
            } catch (DataIntegrityViolationException e) {
                log.debug("La empresa {} ya tiene su respaldo del día o uno en curso", id);
            }
        }
        return encolados;
    }

    // ---------- Ejecución ----------

    /** Toma el siguiente respaldo en cola y lo ejecuta; vacío si no hay. */
    public Optional<UUID> ejecutarSiguiente() {
        UUID id = tx.execute(s -> respaldos.siguientePendiente().map(r -> {
            r.iniciar();
            return r.getId();
        }).orElse(null));
        if (id == null) return Optional.empty();
        ejecutar(id);
        return Optional.of(id);
    }

    /** Ejecuta la cola hasta vaciarla; devuelve cuántos respaldos procesó. */
    public int ejecutarPendientes() {
        int n = 0;
        while (ejecutarSiguiente().isPresent()) n++;
        return n;
    }

    /** Respalda ahora, en este hilo (respaldo previo a una restauración). Devuelve el respaldo terminado. */
    Respaldo respaldarAhora(UUID empresaId, String tipo, String motivo, UUID operador) {
        UUID id = tx.execute(s -> {
            Respaldo r = new Respaldo(empresaId, tipo, LocalDate.now(LIMA), motivo, operador);
            r.iniciar();
            return respaldos.saveAndFlush(r).getId();
        });
        ejecutar(id);
        return tx.execute(s -> respaldos.findById(id).orElseThrow());
    }

    static String archivoDe(Respaldo r) {
        return r.getEmpresaId() + "/" + r.getId() + ".resp";
    }

    private void ejecutar(UUID respaldoId) {
        Respaldo r = tx.execute(s -> respaldos.findById(respaldoId).orElseThrow());
        Empresa e = tx.execute(s -> empresas.findById(r.getEmpresaId()).orElseThrow());
        String archivo = archivoDe(r);
        long inicio = System.currentTimeMillis();
        try {
            SecretKey clave = claves.actual().orElseThrow(() -> new IllegalStateException(SIN_CLAVE));
            MessageDigest sha = sha256();
            AlmacenRespaldos.Escritura escritura = almacen.escribir(archivo);
            PaqueteRespaldo.Resultado res;
            try {
                OutputStream cifrado = CifradoFlujo.cifrar(
                        new BufferedOutputStream(new DigestOutputStream(escritura, sha), 64 * 1024), clave);
                res = paquete.escribir(e.getId(), e.getRuc(), e.getNombreBd(), cifrado);
                cifrado.close();
            } catch (Exception | Error ex) {
                escritura.descartar();
                throw ex;
            }
            String huella = HexFormat.of().formatHex(sha.digest());
            Optional<Problema> problema = verificarArchivo(archivo, huella);
            if (problema.isPresent()) {
                throw new IllegalStateException("La verificación del respaldo falló: " + problema.get().mensaje());
            }
            long tamano = almacen.tamano(archivo);
            tx.executeWithoutResult(s -> respaldos.findById(respaldoId).ifPresent(x -> x.completar(archivo,
                    res.version(), tamano, res.filas(), res.archivos(), res.tamanoArchivos(), CifradoFlujo.idDe(clave),
                    huella)));
            long segundos = (System.currentTimeMillis() - inicio) / 1000;
            if (segundos > 1800) {
                log.warn("El respaldo de la empresa {} tardó {} s", e.getId(), segundos);
            }
            log.info("Respaldo {} de la empresa {} completado ({} bytes)", respaldoId, e.getId(), tamano);
        } catch (Exception | Error ex) {
            log.error("Falló el respaldo {} de la empresa {}", respaldoId, e.getId(), ex);
            metricas.respaldoFallido();
            String m = mensaje(ex);
            try {
                almacen.eliminar(archivo);
            } catch (RuntimeException ignorado) {
                log.warn("No se pudo borrar el respaldo fallido {}", archivo);
            }
            try {
                tx.executeWithoutResult(s -> respaldos.findById(respaldoId).ifPresent(x -> x.fallar(m)));
            } catch (RuntimeException ex2) {
                log.error("No se pudo registrar la falla del respaldo {}", respaldoId, ex2);
            }
            if (ex instanceof Error error) throw error;
        }
    }

    /** Problema al releer un respaldo; {@code danado} si el archivo en sí no es íntegro. */
    record Problema(String mensaje, boolean danado) {}

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Relee el archivo: comprueba la huella y que se descifre completo. Devuelve el problema, si lo hay. */
    Optional<Problema> verificarArchivo(String archivo, String huella) {
        if (!almacen.existe(archivo)) return Optional.of(new Problema("El archivo del respaldo no existe", false));
        MessageDigest sha = sha256();
        try (InputStream in = CifradoFlujo.descifrar(new DigestInputStream(almacen.leer(archivo), sha), claves::porId)) {
            byte[] buffer = new byte[64 * 1024];
            while (in.read(buffer) != -1) {
                // solo se recorre: el descifrado valida cada segmento
            }
        } catch (IOException | RuntimeException e) {
            return Optional.of(new Problema(mensaje(e), e instanceof CifradoFlujo.Danado));
        }
        String calculada = HexFormat.of().formatHex(sha.digest());
        return calculada.equals(huella) ? Optional.empty()
                : Optional.of(new Problema("La huella del respaldo no coincide", true));
    }

    /**
     * Verifica un respaldo antes de usarlo y devuelve el problema, si lo hay. Solo un archivo alterado, truncado o con
     * otra huella lo deja INVALIDO; un error de lectura o una clave que falta no, porque puede corregirse.
     */
    Optional<String> verificar(UUID respaldoId) {
        Respaldo r = tx.execute(s -> respaldos.findById(respaldoId).orElseThrow());
        Optional<Problema> problema = verificarArchivo(r.getArchivo(), r.getHuella());
        problema.filter(Problema::danado).ifPresent(p -> tx.executeWithoutResult(s -> respaldos.findById(respaldoId)
                .ifPresent(x -> x.invalidar(p.mensaje()))));
        return problema.map(Problema::mensaje);
    }

    /** Abre el respaldo descifrado para leerlo. */
    InputStream abrir(Respaldo r) throws IOException {
        return CifradoFlujo.descifrar(almacen.leer(r.getArchivo()), claves::porId);
    }

    // ---------- Consulta y eliminación ----------

    public List<RespaldoVista> listar(UUID empresaId) {
        return tx.execute(s -> {
            empresa(empresaId);
            return respaldos.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream().map(RespaldoVista::de).toList();
        });
    }

    public Optional<RespaldoVista> ultimoCompletado(UUID empresaId) {
        return tx.execute(s -> respaldos.completadosDe(empresaId).stream().findFirst().map(RespaldoVista::de));
    }

    private boolean enUso(Respaldo r) {
        if (Respaldo.EN_CURSO.equals(r.getEstado())) return true;
        boolean restaurando = restauraciones.findByEmpresaId(r.getEmpresaId()).stream()
                .anyMatch(x -> Restauracion.EN_CURSO.equals(x.getEstado())
                        && (r.getId().equals(x.getRespaldoId()) || r.getId().equals(x.getRespaldoPrevioId())));
        if (restaurando) return true;
        List<Respaldo> completados = respaldos.completadosDe(r.getEmpresaId());
        return !completados.isEmpty() && completados.get(0).getId().equals(r.getId());
    }

    public void eliminar(UUID empresaId, UUID respaldoId) {
        String archivo = tx.execute(s -> {
            Respaldo r = respaldos.findByIdAndEmpresaId(respaldoId, empresaId)
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("Respaldo no encontrado"));
            if (enUso(r)) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "RESPALDO_EN_USO",
                        "El respaldo está en curso, en uso por una restauración o es el último completado");
            }
            String a = r.getArchivo();
            restauraciones.findByEmpresaId(empresaId).stream()
                    .filter(x -> respaldoId.equals(x.getRespaldoId()) || respaldoId.equals(x.getRespaldoPrevioId()))
                    .findAny()
                    .ifPresentOrElse(x -> r.invalidar("Eliminado por un operador"), () -> respaldos.delete(r));
            historial.registrar(empresaId, HistorialEmpresas.RESPALDO, HistorialEmpresas.detalle(
                    "accion", "ELIMINADO", "respaldo", respaldoId, "tipo", r.getTipo(), "fecha", r.getCreadoEn()));
            return a;
        });
        if (archivo != null) almacen.eliminar(archivo);
    }

    // ---------- Retención ----------

    /**
     * Borra los automáticos COMPLETADOS más viejos que la retención (nunca el último completado de la empresa ni uno en
     * uso) y los FALLIDOS o INVALIDOS de más de 7 días. Los manuales y los previos a una restauración no vencen.
     */
    public int retener(LocalDate hoy) {
        int dias = tx.execute(s -> parametros.retencionRespaldos());
        LocalDate limite = hoy.minusDays(dias);
        OffsetDateTime limiteFallidos = OffsetDateTime.now().minusDays(7);
        List<Respaldo> borrar = tx.execute(s -> {
            List<Respaldo> lista = new ArrayList<>();
            for (Respaldo r : respaldos.findAll()) {
                boolean automaticoViejo = Respaldo.AUTOMATICO.equals(r.getTipo())
                        && Respaldo.COMPLETADO.equals(r.getEstado()) && r.getDia().isBefore(limite);
                boolean fallidoViejo = (Respaldo.FALLIDO.equals(r.getEstado()) || Respaldo.INVALIDO.equals(r.getEstado()))
                        && r.getCreadoEn().isBefore(limiteFallidos);
                if ((automaticoViejo || fallidoViejo) && !enUso(r)) lista.add(r);
            }
            return lista;
        });
        int n = 0;
        for (Respaldo r : borrar) {
            try {
                if (r.getArchivo() != null) almacen.eliminar(r.getArchivo());
                tx.executeWithoutResult(s -> {
                    boolean referido = restauraciones.findByEmpresaId(r.getEmpresaId()).stream().anyMatch(x ->
                            r.getId().equals(x.getRespaldoId()) || r.getId().equals(x.getRespaldoPrevioId()));
                    respaldos.findById(r.getId()).ifPresent(x -> {
                        if (referido) x.invalidar("Eliminado por retención"); else respaldos.delete(x);
                    });
                });
                n++;
            } catch (RuntimeException e) {
                log.warn("No se pudo eliminar el respaldo {} por retención: {}", r.getId(), e.getMessage());
            }
        }
        return n;
    }

    // ---------- Fallos y reanudación ----------

    /**
     * Empresas respaldables cuyo último intento falló o que llevan más de 48 horas sin un respaldo COMPLETADO (contadas
     * desde su activación si nunca tuvieron uno). Sin clave de cifrado, todas aparecen con esa causa.
     */
    public List<RespaldoFallido> fallidos() {
        OffsetDateTime limite = OffsetDateTime.now().minusHours(48);
        return tx.execute(s -> {
            List<RespaldoFallido> lista = new ArrayList<>();
            for (Empresa e : empresas.findByEstadoIn(RESPALDABLES)) {
                Optional<Respaldo> ultimo = respaldos.ultimoDe(e.getId());
                Optional<Respaldo> correcto = respaldos.completadosDe(e.getId()).stream().findFirst();
                OffsetDateTime ultimoCorrecto = correcto.map(Respaldo::getCreadoEn).orElse(null);
                String causa = null;
                if (!claves.configurada()) {
                    causa = SIN_CLAVE;
                } else if (ultimo.isPresent() && (Respaldo.FALLIDO.equals(ultimo.get().getEstado())
                        || Respaldo.INVALIDO.equals(ultimo.get().getEstado()))) {
                    causa = ultimo.get().getError();
                } else {
                    OffsetDateTime referencia = ultimoCorrecto != null ? ultimoCorrecto : e.getActivadaEn();
                    if (referencia != null && referencia.isBefore(limite)) {
                        causa = "Más de 48 horas sin un respaldo completado";
                    }
                }
                if (causa != null) {
                    lista.add(new RespaldoFallido(e.getId(), e.getRuc(), e.getRazonSocial(), causa, ultimoCorrecto));
                }
            }
            lista.sort(Comparator.comparing(RespaldoFallido::ruc));
            return lista;
        });
    }

    /** Al arrancar: los respaldos que quedaron a medias vuelven a la cola, o fallan tras varios intentos. */
    public void reanudar() {
        tx.executeWithoutResult(s -> respaldos.findByEstadoAndIniciadoEnIsNotNull(Respaldo.EN_CURSO).forEach(r -> {
            almacen.eliminar(archivoDe(r));
            if (r.getIntentos() >= MAX_INTENTOS) {
                r.fallar("Interrumpido por reinicio " + r.getIntentos() + " veces");
                metricas.respaldoFallido();
            } else {
                r.reencolar();
            }
        }));
    }

    /** Borra todos los respaldos de la empresa (eliminación definitiva). */
    void eliminarTodos(UUID empresaId) {
        almacen.eliminarCarpeta(empresaId.toString());
        tx.executeWithoutResult(s -> respaldos.findByEmpresaId(empresaId).forEach(r -> {
            boolean referido = restauraciones.findByEmpresaId(empresaId).stream().anyMatch(x ->
                    r.getId().equals(x.getRespaldoId()) || r.getId().equals(x.getRespaldoPrevioId()));
            if (referido) r.invalidar("Eliminado con la empresa"); else respaldos.delete(r);
        }));
    }
}
