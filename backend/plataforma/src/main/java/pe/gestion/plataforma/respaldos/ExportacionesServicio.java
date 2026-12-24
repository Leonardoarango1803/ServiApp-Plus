package pe.gestion.plataforma.respaldos;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.AlmacenRespaldos;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.exportacion.Neutralizar;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.respaldo.TablasBase;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.ExportacionDatos;
import pe.gestion.plataforma.control.ExportacionDescarga;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.DescargaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.ExportacionRepositorio;

/**
 * Exportación de los datos de la empresa: un ZIP con un CSV por tabla (UTF-8 con BOM), los usuarios con sus roles,
 * los archivos, un diccionario y un LEEME. Nunca lleva claves, tokens, hashes ni valores cifrados.
 */
@Service
public class ExportacionesServicio {

    private static final Logger log = LoggerFactory.getLogger(ExportacionesServicio.class);
    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    static final int DIAS_DESCARGA = 7;
    private static final int MAX_INTENTOS = 3;

    /** Columnas que guardan secretos por su nombre: claves, tokens, hashes, credenciales y valores cifrados. */
    static final Pattern SECRETA = Pattern.compile(
            "(^|_)(clave|claves|token|tokens|hash|secreto|secret|password|contrasena|iv)(_|$)|credencial|cifrad");
    /** Columnas secretas que el patrón no reconoce por su nombre, por tabla. */
    static final Map<String, Set<String>> SECRETAS_EXPLICITAS = Map.of();
    /**
     * Columnas que el patrón toma por secretas y no lo son, por tabla: el hash SUNAT del comprobante es público (va
     * impreso en el comprobante y en su QR) y el contador lo necesita.
     */
    static final Map<String, Set<String>> PUBLICAS_EXPLICITAS = Map.of("comprobante", Set.of("hash"));

    public record ExportacionVista(UUID id, String estado, OffsetDateTime creadoEn, OffsetDateTime terminadoEn,
                                   UUID usuarioId, Long tamano, OffsetDateTime venceEn, String error) {
        static ExportacionVista de(ExportacionDatos e) {
            return new ExportacionVista(e.getId(), e.getEstado(), e.getCreadoEn(), e.getTerminadoEn(), e.getUsuarioId(),
                    e.getTamano(), e.getVenceEn(), e.getError());
        }
    }

    public record Descarga(String nombre, long tamano, InputStream contenido) {}

    private final ExportacionRepositorio exportaciones;
    private final DescargaRepositorio descargas;
    private final EmpresaRepositorio empresas;
    private final AlmacenRespaldos almacen;
    private final AlmacenArchivos archivos;
    private final AdministradorBasesDatos bd;
    private final CuentasApi cuentas;
    private final RolesApi roles;
    private final TransactionTemplate tx;
    private final RegistroAuditoria auditoria;

    ExportacionesServicio(ExportacionRepositorio exportaciones, DescargaRepositorio descargas,
                          EmpresaRepositorio empresas, AlmacenRespaldos almacen, AlmacenArchivos archivos,
                          AdministradorBasesDatos bd, CuentasApi cuentas, RolesApi roles,
                          @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl,
                          RegistroAuditoria auditoria) {
        this.exportaciones = exportaciones;
        this.descargas = descargas;
        this.empresas = empresas;
        this.almacen = almacen;
        this.archivos = archivos;
        this.bd = bd;
        this.cuentas = cuentas;
        this.roles = roles;
        this.tx = new TransactionTemplate(txControl);
        this.auditoria = auditoria;
    }

    static boolean secreta(String tabla, String columna) {
        if (PUBLICAS_EXPLICITAS.getOrDefault(tabla, Set.of()).contains(columna)) {
            return false;
        }
        return SECRETA.matcher(columna).find() || SECRETAS_EXPLICITAS.getOrDefault(tabla, Set.of()).contains(columna);
    }

    static String archivoDe(ExportacionDatos e) {
        return "exportaciones/" + e.getEmpresaId() + "/" + e.getId() + ".zip";
    }

    // ---------- Pedido y consulta ----------

    public ExportacionVista solicitar() {
        UUID empresaId = ContextoEmpresa.requerida();
        UUID usuario = UsuarioActual.requerido();
        ExportacionVista vista;
        try {
            vista = tx.execute(s -> {
                boolean enCurso = exportaciones.findByEmpresaId(empresaId).stream().anyMatch(e ->
                        ExportacionDatos.PENDIENTE.equals(e.getEstado()) || ExportacionDatos.EN_CURSO.equals(e.getEstado()));
                if (enCurso) {
                    throw new ErrorNegocio(HttpStatus.CONFLICT, "EXPORTACION_EN_CURSO",
                            "Ya hay una exportación de datos en curso");
                }
                return ExportacionVista.de(exportaciones.saveAndFlush(new ExportacionDatos(empresaId, usuario)));
            });
        } catch (DataIntegrityViolationException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "EXPORTACION_EN_CURSO", "Ya hay una exportación de datos en curso");
        }
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "EXPORTACIONES.EXPORTACION_SOLICITADA", "EXPORTACION",
                vista.id()));
        return vista;
    }

    public List<ExportacionVista> listar() {
        UUID empresaId = ContextoEmpresa.requerida();
        return tx.execute(s -> exportaciones.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream()
                .map(ExportacionVista::de).toList());
    }

    /** Abre una exportación LISTA de la empresa actual para descargarla y registra la descarga. */
    public Descarga descargar(UUID exportacionId) {
        UUID empresaId = ContextoEmpresa.requerida();
        UUID usuario = UsuarioActual.requerido();
        ExportacionDatos e = tx.execute(s -> {
            ExportacionDatos x = exportaciones.findByIdAndEmpresaId(exportacionId, empresaId)
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("Exportación no encontrada"));
            if (ExportacionDatos.VENCIDA.equals(x.getEstado())
                    || (x.getVenceEn() != null && x.getVenceEn().isBefore(OffsetDateTime.now()))) {
                throw new ErrorNegocio(HttpStatus.GONE, "EXPORTACION_VENCIDA",
                        "La exportación venció; pida una nueva");
            }
            if (!ExportacionDatos.LISTA.equals(x.getEstado())) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "EXPORTACION_NO_LISTA",
                        "La exportación todavía no está lista (" + x.getEstado() + ")");
            }
            descargas.save(new ExportacionDescarga(x.getId(), usuario));
            return x;
        });
        String ruc = tx.execute(s -> empresas.findById(empresaId).map(Empresa::getRuc).orElse("empresa"));
        String fecha = e.getCreadoEn().atZoneSameInstant(RespaldosServicio.LIMA).toLocalDate().toString();
        String archivo = archivoDe(e);
        Descarga d = new Descarga("exportacion-" + ruc + "-" + fecha + ".zip", almacen.tamano(archivo),
                almacen.leer(archivo));
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "EXPORTACIONES.EXPORTACION_DESCARGADA", "EXPORTACION",
                exportacionId).detalle("tamano", d.tamano()));
        return d;
    }

    // ---------- Generación ----------

    public Optional<UUID> ejecutarSiguiente() {
        UUID id = tx.execute(s -> exportaciones.siguientePendiente().map(e -> {
            e.iniciar();
            return e.getId();
        }).orElse(null));
        if (id == null) return Optional.empty();
        generar(id);
        return Optional.of(id);
    }

    public int ejecutarPendientes() {
        int n = 0;
        while (ejecutarSiguiente().isPresent()) n++;
        return n;
    }

    private void generar(UUID exportacionId) {
        ExportacionDatos exp = tx.execute(s -> exportaciones.findById(exportacionId).orElseThrow());
        Empresa empresa = tx.execute(s -> empresas.findById(exp.getEmpresaId()).orElseThrow());
        String archivo = archivoDe(exp);
        AlmacenRespaldos.Escritura escritura = null;
        try {
            escritura = almacen.escribir(archivo);
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(escritura, 64 * 1024))) {
                escribir(empresa, zip);
            }
            long tamano = almacen.tamano(archivo);
            tx.executeWithoutResult(s -> exportaciones.findById(exportacionId).ifPresent(x ->
                    x.completar(archivo, tamano, OffsetDateTime.now().plusDays(DIAS_DESCARGA))));
        } catch (Exception | Error e) {
            log.error("Falló la exportación {} de la empresa {}", exportacionId, empresa.getId(), e);
            try {
                if (escritura != null) escritura.descartar();
                almacen.eliminar(archivo);
            } catch (RuntimeException ex) {
                log.warn("No se pudo borrar la exportación fallida {}", archivo);
            }
            try {
                tx.executeWithoutResult(s -> exportaciones.findById(exportacionId).ifPresent(x -> x.fallar(
                        "No se pudo generar la exportación; pida una nueva. Si vuelve a fallar, contacte a soporte.")));
            } catch (RuntimeException ex) {
                log.error("No se pudo registrar la falla de la exportación {}", exportacionId, ex);
            }
            if (e instanceof Error error) throw error;
        }
    }

    private void escribir(Empresa empresa, ZipOutputStream zip) throws IOException, SQLException {
        List<String[]> diccionario = new ArrayList<>();
        diccionario.add(new String[] {"archivo", "tabla", "filas", "columnas_omitidas"});
        String version;
        try (Connection c = bd.conectar(empresa.getNombreBd())) {
            TablasBase.abrirFoto(c);
            try (Statement st = c.createStatement()) {
                st.execute("SET LOCAL TimeZone = 'America/Lima'");
            }
            try {
                version = PaqueteRespaldo.versionEsquema(c);
                for (TablasBase.Tabla t : TablasBase.tablas(c)) {
                    List<String> visibles = new ArrayList<>();
                    List<String> omitidas = new ArrayList<>();
                    for (String col : t.columnas()) {
                        if (secreta(t.nombre(), col)) omitidas.add(col); else visibles.add(col);
                    }
                    String nombre = t.nombre() + ".csv";
                    zip.putNextEntry(new ZipEntry(nombre));
                    zip.write(BOM);
                    long filas = visibles.isEmpty() ? 0 : TablasBase.exportarParaHoja(c, t.nombre(), visibles,
                            PaqueteRespaldo.sinCierre(zip));
                    zip.closeEntry();
                    diccionario.add(new String[] {nombre, t.nombre(), String.valueOf(filas), String.join(" ", omitidas)});
                }
            } finally {
                c.rollback();
            }
        }
        // Usuarios: cuenta en la base de control, roles en la base de la empresa; nunca la clave.
        List<CuentasApi.Miembro> miembros = cuentas.miembros(empresa.getId());
        List<String[]> usuarios = new ArrayList<>();
        usuarios.add(new String[] {"id", "nombre", "correo", "activo", "roles"});
        ContextoEmpresa.ejecutarComo(empresa.getId(), () -> {
            for (CuentasApi.Miembro m : miembros) {
                usuarios.add(new String[] {m.id().toString(), m.nombre(), m.correo(), String.valueOf(m.activo()),
                        String.join(" | ", roles.nombresDeRoles(m.id()))});
            }
        });
        escribirCsv(zip, "usuarios.csv", usuarios);
        diccionario.add(new String[] {"usuarios.csv", "", String.valueOf(usuarios.size() - 1), "clave"});

        int cantidadArchivos = 0;
        for (String ruta : archivos.listar(empresa.getId())) {
            Optional<byte[]> contenido = archivos.abrir(ruta);
            if (contenido.isEmpty()) continue;
            zip.putNextEntry(new ZipEntry("archivos/" + ruta.substring(ruta.indexOf('/') + 1)));
            zip.write(contenido.get());
            zip.closeEntry();
            cantidadArchivos++;
        }
        escribirCsv(zip, "diccionario.csv", diccionario);

        String leeme = """
                Exportación de datos
                ====================

                Empresa: %s
                RUC: %s
                Fecha: %s
                Versión de la base: %s

                Contenido:
                - Un archivo CSV por cada tabla de datos de la empresa, con todas sus filas y los nombres de columna de
                  la base. Las fechas van en formato ISO (año-mes-día) con la hora de Lima y los decimales con punto.
                  Los identificadores (id, *_id) relacionan las tablas entre sí.
                - usuarios.csv: los usuarios de la empresa con sus roles.
                - archivos/: fotos, logos, banners y adjuntos (%d archivos).
                - diccionario.csv: cada archivo con su tabla, su cantidad de filas y las columnas que se omitieron.

                Por seguridad no se incluyen claves, tokens, hashes, credenciales de canales, pasarelas de pago o
                proveedores de facturación ni valores cifrados. El hash SUNAT de los comprobantes sí se incluye: es
                público y va impreso en cada comprobante.

                Los CSV están en UTF-8 con BOM: Excel los abre con las tildes correctas con doble clic. Si una columna
                no se separa, use Datos > Desde texto/CSV y elija la coma como separador.

                Un texto que empieza con =, +, -, @, tabulación o retorno de carro lleva un apóstrofo (') delante, para
                que la hoja de cálculo lo muestre como texto y no lo ejecute como fórmula. Los números no cambian.
                """.formatted(empresa.getRazonSocial(), empresa.getRuc(),
                OffsetDateTime.now(RespaldosServicio.LIMA).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                version, cantidadArchivos);
        zip.putNextEntry(new ZipEntry("LEEME.txt"));
        zip.write(leeme.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    static String campo(String valor) {
        if (valor == null) return "";
        valor = Neutralizar.texto(valor);
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }

    private static void escribirCsv(ZipOutputStream zip, String nombre, List<String[]> filas) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(BOM);
        StringBuilder sb = new StringBuilder();
        for (String[] fila : filas) {
            for (int i = 0; i < fila.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(campo(fila[i]));
            }
            sb.append("\r\n");
        }
        zip.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    // ---------- Limpieza y reanudación ----------

    /** Elimina los archivos de las exportaciones que pasaron sus 7 días de descarga. */
    public int limpiar(OffsetDateTime ahora) {
        List<ExportacionDatos> vencidas = tx.execute(s -> exportaciones.vencidas(ahora));
        for (ExportacionDatos e : vencidas) {
            if (e.getArchivo() != null) almacen.eliminar(e.getArchivo());
            tx.executeWithoutResult(s -> exportaciones.findById(e.getId()).ifPresent(ExportacionDatos::vencer));
        }
        return vencidas.size();
    }

    /** Al arrancar: una exportación a medias vuelve a la cola, o falla tras varios intentos. */
    public void reanudar() {
        tx.executeWithoutResult(s -> exportaciones.findByEstado(ExportacionDatos.EN_CURSO).forEach(e -> {
            almacen.eliminar(archivoDe(e));
            if (e.getIntentos() >= MAX_INTENTOS) {
                e.fallar("No se pudo generar la exportación; pida una nueva.");
            } else {
                e.reencolar();
            }
        }));
    }

    /** Borra todas las exportaciones de la empresa (eliminación definitiva). */
    void eliminarTodas(UUID empresaId) {
        almacen.eliminarCarpeta("exportaciones/" + empresaId);
        tx.executeWithoutResult(s -> exportaciones.findByEmpresaId(empresaId).forEach(e -> {
            if (!ExportacionDatos.VENCIDA.equals(e.getEstado()) && !ExportacionDatos.FALLIDA.equals(e.getEstado())) {
                e.vencer();
            }
        }));
    }
}
