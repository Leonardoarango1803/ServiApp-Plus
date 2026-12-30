package pe.gestion.plataforma.empresas;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import pe.gestion.auth.AccesosApi;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.RepositoriosRespaldos.BajaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RespaldoRepositorio;
import pe.gestion.plataforma.control.EmpresaNota;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.Repositorios.TrabajoRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.NotaRepositorio;
import pe.gestion.plataforma.implementacion.ImplementacionEmpresas;
import pe.gestion.plataforma.modulos.Contrataciones;
import pe.gestion.plataforma.modulos.ModulosEmpresa;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/** Listado, ficha y notas de las empresas para los operadores. */
@Service
public class AdministracionEmpresas {

    private static final Set<String> ESTADOS = Set.of("PENDIENTE", "ACTIVA", "SUSPENDIDA", "VENCIDA",
            "ERROR_APROVISIONAMIENTO", "DADA_DE_BAJA", "ELIMINADA");

    public record Filtro(String texto, String estado, String plan, LocalDate venceHasta, Boolean enGracia,
                         String implementacion, Integer pagina, Integer tamano) {}

    public record EmpresaFila(UUID id, String ruc, String razonSocial, String correoContacto, String estado,
                              String plan, String ciclo, LocalDate fin, boolean enGracia, String implementacion,
                              int avance, UUID responsableId, OffsetDateTime registradaEn) {}

    public record Uso(boolean disponible, Map<String, Recurso> recursos) {}

    public record Recurso(Long usados, Integer maximo, Boolean alLimite) {}

    public record NotaVista(UUID id, String texto, UUID autorId, OffsetDateTime creadoEn) {
        static NotaVista de(EmpresaNota n) {
            return new NotaVista(n.getId(), n.getTexto(), n.getAutorId(), n.getCreadoEn());
        }
    }

    public record Ficha(UUID id, String ruc, String razonSocial, String tipoContribuyente, String rubro,
                        String correoContacto, String telefono, boolean prioritaria, String estado, String plan,
                        LocalDate venceEn, String error, OffsetDateTime registradaEn, OffsetDateTime activadaEn,
                        Suscripciones.SuscripcionVista suscripcion, List<?> modulos, Uso uso,
                        List<Suscripciones.PagoVista> pagos, ImplementacionEmpresas.Checklist implementacion,
                        NotaVista ultimaNota, UltimoRespaldo ultimoRespaldo, BajaResumen baja,
                        AccesosApi.Estado accesoAdministrador) {}

    /** El último respaldo COMPLETADO de la empresa. */
    public record UltimoRespaldo(UUID id, String tipo, OffsetDateTime fecha, Long tamano, String versionEsquema) {}

    /** La última baja de la empresa: vigente (en plazo de retiro), revertida o ya eliminada. */
    public record BajaResumen(String estado, String origen, String motivo, OffsetDateTime fecha,
                              LocalDate eliminarDesde, OffsetDateTime eliminadaEn, String error) {}

    private static final List<String> RECURSOS = List.of("USUARIOS", "ALMACENES", "PRODUCTOS", "SEDES");

    private final NamedParameterJdbcTemplate jdbc;
    private final EmpresaRepositorio empresas;
    private final PlanRepositorio planes;
    private final NotaRepositorio notas;
    private final Suscripciones suscripciones;
    private final Contrataciones contrataciones;
    private final ModulosEmpresa modulosEmpresa;
    private final RecursosEmpresa recursos;
    private final ImplementacionEmpresas implementacion;
    private final HistorialEmpresas historial;
    private final RespaldoRepositorio respaldos;
    private final BajaRepositorio bajas;
    private final TrabajoRepositorio trabajos;
    private final AccesosApi accesos;

    AdministracionEmpresas(NamedParameterJdbcTemplate jdbc, EmpresaRepositorio empresas, PlanRepositorio planes,
                           NotaRepositorio notas, Suscripciones suscripciones, Contrataciones contrataciones,
                           ModulosEmpresa modulosEmpresa, RecursosEmpresa recursos,
                           ImplementacionEmpresas implementacion, HistorialEmpresas historial,
                           RespaldoRepositorio respaldos, BajaRepositorio bajas, TrabajoRepositorio trabajos,
                           AccesosApi accesos) {
        this.trabajos = trabajos;
        this.accesos = accesos;
        this.respaldos = respaldos;
        this.bajas = bajas;
        this.jdbc = jdbc;
        this.empresas = empresas;
        this.planes = planes;
        this.notas = notas;
        this.suscripciones = suscripciones;
        this.contrataciones = contrataciones;
        this.modulosEmpresa = modulosEmpresa;
        this.recursos = recursos;
        this.implementacion = implementacion;
        this.historial = historial;
    }

    private static String normalizar(String texto) {
        String t = texto.toLowerCase();
        String de = "áéíóúüñàèìòù";
        String a = "aeiouunaeiou";
        StringBuilder sb = new StringBuilder(t.length());
        for (char c : t.toCharArray()) {
            int i = de.indexOf(c);
            sb.append(i >= 0 ? a.charAt(i) : c);
        }
        return sb.toString();
    }

    // ---------- Listado ----------

    public Pagina<EmpresaFila> listar(Filtro f) {
        int pagina = f.pagina() == null ? 0 : Math.max(0, f.pagina());
        int tamano = f.tamano() == null ? 20 : f.tamano();
        if (tamano < 1 || tamano > 100) {
            throw ErrorNegocio.validacion("tamano", "El tamaño de página va de 1 a 100");
        }
        LocalDate hoy = Fechas.hoy();
        int gracia = suscripciones.diasGracia();
        MapSqlParameterSource p = new MapSqlParameterSource().addValue("hoy", Date.valueOf(hoy))
                .addValue("gracia", gracia);
        String enGracia = "(NOT pl.es_prueba AND e.estado = 'ACTIVA' AND s.fin < :hoy AND s.fin + :gracia >= :hoy)";
        StringBuilder donde = new StringBuilder(" WHERE 1 = 1");
        if (f.texto() != null && !f.texto().isBlank()) {
            donde.append(" AND translate(lower(e.ruc || ' ' || e.razon_social || ' ' || coalesce(e.correo_contacto, '')),"
                    + " 'áéíóúüñàèìòù', 'aeiouunaeiou') LIKE :patron");
            p.addValue("patron", "%" + normalizar(f.texto().trim()).replace("%", "\\%").replace("_", "\\_") + "%");
        }
        if (f.estado() != null && !f.estado().isBlank()) {
            if (!ESTADOS.contains(f.estado())) {
                throw ErrorNegocio.validacion("estado", "Estado no válido: " + f.estado());
            }
            donde.append(" AND e.estado = :estado");
            p.addValue("estado", f.estado());
        }
        if (f.plan() != null && !f.plan().isBlank()) {
            donde.append(" AND pl.codigo = :plan");
            p.addValue("plan", f.plan());
        }
        if (f.venceHasta() != null) {
            donde.append(" AND s.fin <= :venceHasta");
            p.addValue("venceHasta", Date.valueOf(f.venceHasta()));
        }
        if (f.enGracia() != null) {
            donde.append(f.enGracia() ? " AND " + enGracia : " AND NOT coalesce(" + enGracia + ", false)");
        }
        if (f.implementacion() != null && !f.implementacion().isBlank()) {
            if (!"EN_CURSO".equals(f.implementacion()) && !"COMPLETA".equals(f.implementacion())) {
                throw ErrorNegocio.validacion("implementacion", "La implementación debe ser EN_CURSO o COMPLETA");
            }
            donde.append(" AND i.estado = :impl");
            p.addValue("impl", f.implementacion());
        }
        String desde = " FROM plataforma.empresa e JOIN plataforma.plan pl ON pl.id = e.plan_id"
                + " LEFT JOIN plataforma.suscripcion s ON s.empresa_id = e.id"
                + " LEFT JOIN plataforma.implementacion i ON i.empresa_id = e.id";
        Long total = jdbc.queryForObject("SELECT count(*)" + desde + donde, p, Long.class);
        p.addValue("limite", tamano).addValue("desplazamiento", (long) pagina * tamano);
        List<EmpresaFila> filas = jdbc.query("SELECT e.id, e.ruc, e.razon_social, e.correo_contacto, e.estado,"
                + " pl.codigo AS plan, s.ciclo, s.fin, coalesce(" + enGracia + ", false) AS en_gracia,"
                + " i.estado AS impl, i.resueltos, i.aplicables, i.responsable_id, e.creado_en" + desde + donde
                + " ORDER BY e.creado_en DESC, e.id LIMIT :limite OFFSET :desplazamiento", p, this::fila);
        return new Pagina<>(filas, total == null ? 0 : total, pagina, tamano);
    }

    private EmpresaFila fila(ResultSet rs, int n) throws SQLException {
        Date fin = rs.getDate("fin");
        int aplicables = rs.getInt("aplicables");
        int avance = aplicables == 0 ? 0 : rs.getInt("resueltos") * 100 / aplicables;
        return new EmpresaFila(rs.getObject("id", UUID.class), rs.getString("ruc"), rs.getString("razon_social"),
                rs.getString("correo_contacto"), rs.getString("estado"), rs.getString("plan"), rs.getString("ciclo"),
                fin == null ? null : fin.toLocalDate(), rs.getBoolean("en_gracia"), rs.getString("impl"), avance,
                rs.getObject("responsable_id", UUID.class), rs.getObject("creado_en", OffsetDateTime.class));
    }

    // ---------- Ficha ----------

    public Ficha ficha(UUID id) {
        Empresa e = empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
        String plan = planes.findById(e.getPlanId()).map(pl -> pl.getCodigo()).orElse(null);
        Optional<Suscripciones.SuscripcionVista> suscripcion = suscripciones.vista(id);
        Optional<Map<String, Long>> conteo = recursos.contar(id);

        Map<String, Recurso> uso = new TreeMap<>();
        Map<String, Integer> limites = suscripcion.map(s -> s.condiciones().limites()).orElse(Map.of());
        for (String r : RECURSOS) {
            Long usados = conteo.map(c -> c.getOrDefault(r, 0L)).orElse(null);
            Integer maximo = limites.get(r);
            uso.put(r, new Recurso(usados, maximo, usados == null || maximo == null ? null : usados >= maximo));
        }

        List<?> modulos;
        if (conteo.isPresent()) {
            List<?> enEmpresa;
            try {
                enEmpresa = ContextoEmpresa.ejecutarComo(id, () -> modulosEmpresa.listar());
            } catch (RuntimeException ex) {
                enEmpresa = contrataciones.listar(id);
            }
            modulos = enEmpresa;
        } else {
            modulos = contrataciones.listar(id);
        }

        List<Suscripciones.PagoVista> pagos = suscripciones.pagos(id).stream().limit(5).toList();
        ImplementacionEmpresas.Checklist checklist = e.getEstado() == Empresa.Estado.PENDIENTE
                || e.getEstado() == Empresa.Estado.ERROR_APROVISIONAMIENTO ? null : implementacion.consultar(id, conteo);
        NotaVista ultima = notas.findByEmpresaIdOrderByCreadoEnDesc(id).stream().findFirst().map(NotaVista::de)
                .orElse(null);
        UltimoRespaldo respaldo = respaldos.completadosDe(id).stream().findFirst()
                .map(r -> new UltimoRespaldo(r.getId(), r.getTipo(), r.getCreadoEn(), r.getTamano(),
                        r.getVersionEsquema()))
                .orElse(null);
        BajaResumen baja = bajas.ultimaDe(id)
                .map(b -> new BajaResumen(b.getEstado(), b.getOrigen(), b.getMotivo(), b.getFecha(),
                        b.getEliminarDesde(), b.getEliminadaEn(), b.getError()))
                .orElse(null);
        AccesosApi.Estado acceso = trabajos.findFirstByEmpresaIdOrderByCreadoEnDesc(id)
                .flatMap(t -> accesos.estado(t.getAdministrador())).orElse(null);
        return new Ficha(e.getId(), e.getRuc(), e.getRazonSocial(), e.getTipoContribuyente(), e.getRubro(),
                e.getCorreoContacto(), e.getTelefono(), e.isPrioritaria(), e.getEstado().name(), plan, e.getVenceEn(),
                e.getError(), e.getCreadoEn(), e.getActivadaEn(), suscripcion.orElse(null), modulos,
                new Uso(conteo.isPresent(), uso), pagos, checklist, ultima, respaldo, baja, acceso);
    }

    // ---------- Notas ----------

    @TransaccionControl
    public NotaVista crearNota(UUID empresaId, String texto) {
        if (!empresas.existsById(empresaId)) {
            throw ErrorNegocio.noEncontrado("Empresa no encontrada");
        }
        if (texto == null || texto.isBlank() || texto.length() > 2000) {
            throw ErrorNegocio.validacion("texto", "La nota es obligatoria, de hasta 2000 caracteres");
        }
        EmpresaNota n = notas.save(new EmpresaNota(empresaId, texto.trim(), UsuarioActual.requerido()));
        historial.registrar(empresaId, HistorialEmpresas.NOTA, HistorialEmpresas.detalle("notaId", n.getId()));
        return NotaVista.de(n);
    }

    @TransaccionControl(readOnly = true)
    public List<NotaVista> notas(UUID empresaId) {
        if (!empresas.existsById(empresaId)) {
            throw ErrorNegocio.noEncontrado("Empresa no encontrada");
        }
        return notas.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream().map(NotaVista::de).toList();
    }

    @TransaccionControl
    public void eliminarNota(UUID empresaId, UUID notaId) {
        EmpresaNota n = notas.findById(notaId).filter(x -> x.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Nota no encontrada"));
        boolean admin = UsuarioActual.rolOperador().map(UsuarioActual.ROL_ADMIN::equals).orElse(false);
        if (!admin && !n.getAutorId().equals(UsuarioActual.requerido())) {
            throw ErrorNegocio.accesoDenegado("NOTA_AJENA", "Solo el autor o un administrador elimina la nota");
        }
        notas.delete(n);
    }
}
