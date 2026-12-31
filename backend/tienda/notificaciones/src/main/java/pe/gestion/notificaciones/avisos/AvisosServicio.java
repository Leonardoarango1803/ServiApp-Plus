package pe.gestion.notificaciones.avisos;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.api.FuenteVencimientos.Vencimiento;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.datos.Aviso;
import pe.gestion.notificaciones.datos.AvisoUsuario;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.AvisoRepositorio;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.AvisoUsuarioRepositorio;

/**
 * Bandeja de avisos: sincroniza lo pendiente de las fuentes con los avisos de la empresa y arma la vista de cada
 * usuario según sus permisos, la anticipación por fuente y su estado de leído y descartado.
 */
@Service
public class AvisosServicio {

    private static final Logger LOG = LoggerFactory.getLogger(AvisosServicio.class);
    private static final long CLAVE_BLOQUEO = 7_310_001L;
    private static final String ACTIVO = "ACTIVO";

    public record AvisoVista(UUID id, String fuente, String titulo, String contraparte, BigDecimal monto,
                             LocalDate vencimiento, boolean vencido, long dias, boolean leido) {}

    public record TotalFuente(String fuente, int cantidad, int vencidos, BigDecimal monto) {}

    public record Bandeja(LocalDate hoy, int noLeidos, List<TotalFuente> totales, List<AvisoVista> avisos) {}

    public record Lectura(List<UUID> ids, Boolean todos) {}

    private final ObjectProvider<FuenteVencimientos> fuentes;
    private final AccesoModulo modulos;
    private final AvisoRepositorio avisos;
    private final AvisoUsuarioRepositorio estados;
    private final ConfiguracionAvisos configuracion;
    private final TransactionTemplate tx;
    /** Empresas cuyos avisos está actualizando una consulta en esta instancia. */
    private final Set<UUID> actualizando = ConcurrentHashMap.newKeySet();
    private ObjectProvider<pe.gestion.compartido.api.SedeConsulta> sedes;

    @org.springframework.beans.factory.annotation.Autowired
    void setSedes(ObjectProvider<pe.gestion.compartido.api.SedeConsulta> sedes) {
        this.sedes = sedes;
    }

    @PersistenceContext
    private EntityManager em;

    AvisosServicio(ObjectProvider<FuenteVencimientos> fuentes, AccesoModulo modulos, AvisoRepositorio avisos,
                   AvisoUsuarioRepositorio estados, ConfiguracionAvisos configuracion,
                   PlatformTransactionManager transacciones) {
        this.fuentes = fuentes;
        this.modulos = modulos;
        this.avisos = avisos;
        this.estados = estados;
        this.configuracion = configuracion;
        this.tx = new TransactionTemplate(transacciones);
    }

    // ---------- Sincronización ----------

    /**
     * Consulta las fuentes hasta hoy + 30 días y actualiza los avisos: inserta las huellas nuevas y resuelve las
     * activas que ya no aparecen. Una fuente que falla conserva sus avisos. Las de módulos inactivos se resuelven.
     * Si una fuente se corta por esperar a otra operación, no se consultan las siguientes: también conservan los suyos.
     * Devuelve si pudo consultar todas; quien no debe trabajar con avisos incompletos lo intenta más tarde.
     */
    public boolean sincronizar() {
        LocalDate hoy = Fechas.hoy();
        LocalDate hasta = hoy.plusDays(ConfiguracionAvisos.MAXIMO);
        Map<String, List<Vencimiento>> porFuente = new LinkedHashMap<>();
        boolean ocupada = false;
        for (FuenteVencimientos f : fuentes.orderedStream().toList()) {
            if (!modulos.activo(f.modulo())) {
                porFuente.put(f.fuente(), List.of());
                continue;
            }
            if (ocupada) {
                continue;
            }
            try {
                porFuente.put(f.fuente(), f.pendientes(hasta));
            } catch (RuntimeException e) {
                LOG.warn("No se pudo consultar la fuente de avisos {}: {}", f.fuente(), e.getMessage());
                ocupada = EsperaBloqueos.reintentable(e);
            }
        }
        tx.executeWithoutResult(s -> aplicar(porFuente));
        return !ocupada;
    }

    /**
     * Actualiza los avisos para una consulta. Si otra consulta de la empresa ya lo hace en esta instancia, o los avisos
     * están ocupados, se muestran los guardados: el contador no debe ocupar las conexiones de la empresa.
     */
    private void sincronizarSiSePuede() {
        UUID empresa = ContextoEmpresa.requerida();
        if (!actualizando.add(empresa)) {
            return;
        }
        try {
            sincronizar();
        } catch (RuntimeException e) {
            if (!EsperaBloqueos.reintentable(e)) {
                throw e;
            }
            LOG.warn("Avisos ocupados: se muestran los guardados");
        } finally {
            actualizando.remove(empresa);
        }
    }

    private void aplicar(Map<String, List<Vencimiento>> porFuente) {
        em.createNativeQuery("SELECT pg_advisory_xact_lock(" + CLAVE_BLOQUEO + ")").getSingleResult();
        Map<String, Aviso> activos = avisos.findByEstado(ACTIVO).stream()
                .collect(Collectors.toMap(Aviso::getHuella, a -> a, (a, b) -> a));
        Set<String> vistas = new HashSet<>();
        for (Map.Entry<String, List<Vencimiento>> e : porFuente.entrySet()) {
            for (Vencimiento v : e.getValue()) {
                String huella = huella(e.getKey(), v);
                if (!vistas.add(huella)) continue;
                Aviso a = activos.get(huella);
                if (a == null) {
                    a = new Aviso();
                    a.setFuente(e.getKey());
                    a.setReferenciaId(v.referenciaId());
                    a.setHuella(huella);
                    a.setMonto(v.monto());
                    a.setVencimiento(v.vencimiento());
                }
                String titulo = recortar(v.titulo(), 300);
                a.setTitulo(titulo == null ? "Vencimiento" : titulo);
                a.setSedeId(v.sedeId());
                a.setResponsableId(v.responsableId());
                a.setContraparte(recortar(v.contraparte(), 200));
                avisos.save(a);
            }
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        for (Aviso a : activos.values()) {
            if (porFuente.containsKey(a.getFuente()) && !vistas.contains(a.getHuella())) {
                a.setEstado("RESUELTO");
                a.setResueltoEn(ahora);
            }
        }
        avisos.flush();
    }

    static String huella(String fuente, Vencimiento v) {
        String monto = v.monto() == null ? "" : v.monto().stripTrailingZeros().toPlainString();
        String texto = fuente + "|" + v.referenciaId() + "|" + v.vencimiento() + "|" + monto;
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String recortar(String s, int max) {
        if (s == null || s.isBlank()) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ---------- Visibilidad ----------

    /** Fuentes con módulo activo que alguno de los permisos deja ver. */
    public Set<String> fuentesVisibles(Collection<String> permisos) {
        Set<String> r = new HashSet<>();
        fuentes.orderedStream().forEach(f -> {
            if (modulos.activo(f.modulo()) && f.permisos().stream().anyMatch(permisos::contains)) {
                r.add(f.fuente());
            }
        });
        return r;
    }

    /**
     * Fuentes cuyos avisos con responsable el usuario ve aunque sean de otra persona. Un aviso con responsable lo ven
     * solo esa persona y quien tiene el permiso de supervisar su fuente (cambio limitar-casos-por-responsable).
     */
    private Set<String> fuentesConTodos(Collection<String> permisos) {
        Set<String> r = new HashSet<>();
        fuentes.orderedStream().forEach(f -> {
            if (f.permisoTodos() != null && permisos.contains(f.permisoTodos())) r.add(f.fuente());
        });
        return r;
    }

    private static boolean delResponsable(Aviso a, UUID usuario, Set<String> conTodos) {
        return a.getResponsableId() == null || a.getResponsableId().equals(usuario)
                || conTodos.contains(a.getFuente());
    }

    /** Avisos activos visibles para un usuario, dentro de la anticipación de su fuente y no descartados. */
    public List<AvisoVista> visibles(UUID usuario, Collection<String> permisos, LocalDate hoy) {
        Set<String> visibles = fuentesVisibles(permisos);
        if (visibles.isEmpty()) return List.of();
        Set<String> conTodos = fuentesConTodos(permisos);
        Map<String, Integer> anticipacion = configuracion.anticipacion();
        // Sedes del usuario: ve los avisos de sus sedes y, solo con acceso a todas, los de toda la empresa. Los tickets
        // de la mesa de ayuda, que es de toda la empresa, siguen solo sus permisos.
        pe.gestion.compartido.api.SedeConsulta consulta = sedes == null ? null : sedes.getIfAvailable();
        java.util.Optional<Set<UUID>> alcance = consulta == null ? java.util.Optional.empty()
                : consulta.accesiblesDe(usuario, permisos);
        List<Aviso> lista = avisos.activosDe(visibles, hoy.plusDays(ConfiguracionAvisos.MAXIMO)).stream()
                .filter(a -> !a.getVencimiento().isAfter(hoy.plusDays(anticipacion.getOrDefault(a.getFuente(),
                        ConfiguracionAvisos.defecto(a.getFuente())))))
                .filter(a -> FuenteVencimientos.TICKET_ATENCION.equals(a.getFuente()) || alcance.isEmpty()
                        || (a.getSedeId() != null && alcance.get().contains(a.getSedeId())))
                .filter(a -> delResponsable(a, usuario, conTodos))
                .toList();
        Map<UUID, AvisoUsuario> propios = lista.isEmpty() ? Map.of()
                : estados.findByUsuarioIdAndAvisoIdIn(usuario, lista.stream().map(Aviso::getId).toList()).stream()
                        .collect(Collectors.toMap(AvisoUsuario::getAvisoId, x -> x));
        List<AvisoVista> r = new ArrayList<>();
        for (Aviso a : lista) {
            AvisoUsuario s = propios.get(a.getId());
            if (s != null && s.getDescartadoEn() != null) continue;
            r.add(new AvisoVista(a.getId(), a.getFuente(), a.getTitulo(), a.getContraparte(), a.getMonto(),
                    a.getVencimiento(), a.getVencimiento().isBefore(hoy),
                    ChronoUnit.DAYS.between(hoy, a.getVencimiento()), s != null && s.getLeidoEn() != null));
        }
        r.sort(Comparator.comparing(AvisoVista::vencimiento).thenComparing(AvisoVista::fuente)
                .thenComparing(AvisoVista::titulo));
        return r;
    }

    // ---------- Bandeja ----------

    public Bandeja bandeja(UUID usuario, Collection<String> permisos, String fuente) {
        sincronizarSiSePuede();
        LocalDate hoy = Fechas.hoy();
        List<AvisoVista> todos = tx.execute(s -> visibles(usuario, permisos, hoy));
        Map<String, TotalFuente> totales = new LinkedHashMap<>();
        for (AvisoVista a : todos) {
            TotalFuente t = totales.getOrDefault(a.fuente(), new TotalFuente(a.fuente(), 0, 0, BigDecimal.ZERO));
            totales.put(a.fuente(), new TotalFuente(a.fuente(), t.cantidad() + 1, t.vencidos() + (a.vencido() ? 1 : 0),
                    t.monto().add(a.monto() == null ? BigDecimal.ZERO : a.monto())));
        }
        int noLeidos = (int) todos.stream().filter(a -> !a.leido()).count();
        String f = fuente == null || fuente.isBlank() ? null : fuente.trim().toUpperCase();
        List<AvisoVista> filtrados = f == null ? todos : todos.stream().filter(a -> a.fuente().equals(f)).toList();
        return new Bandeja(hoy, noLeidos, List.copyOf(totales.values()), filtrados);
    }

    public int noLeidos(UUID usuario, Collection<String> permisos) {
        return bandeja(usuario, permisos, null).noLeidos();
    }

    public int marcarLeidos(UUID usuario, Collection<String> permisos, Lectura l) {
        boolean todos = l != null && Boolean.TRUE.equals(l.todos());
        List<UUID> ids = l == null || l.ids() == null ? List.of() : l.ids();
        if (!todos && ids.isEmpty()) {
            throw ErrorNegocio.validacion("ids", "Indique los avisos o todos = true");
        }
        LocalDate hoy = Fechas.hoy();
        Integer n = tx.execute(s -> {
            Set<UUID> pedidos = new HashSet<>(ids);
            int c = 0;
            for (AvisoVista a : visibles(usuario, permisos, hoy)) {
                if (a.leido() || (!todos && !pedidos.contains(a.id()))) continue;
                AvisoUsuario e = estado(a.id(), usuario);
                e.setLeidoEn(OffsetDateTime.now());
                estados.save(e);
                c++;
            }
            return c;
        });
        return n == null ? 0 : n;
    }

    public void descartar(UUID usuario, Collection<String> permisos, UUID avisoId) {
        tx.executeWithoutResult(s -> {
            Aviso a = avisos.findById(avisoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Aviso no encontrado"));
            if (!fuentesVisibles(permisos).contains(a.getFuente())
                    || !delResponsable(a, usuario, fuentesConTodos(permisos))) {
                throw ErrorNegocio.noEncontrado("Aviso no encontrado");
            }
            AvisoUsuario e = estado(a.getId(), usuario);
            OffsetDateTime ahora = OffsetDateTime.now();
            e.setDescartadoEn(ahora);
            if (e.getLeidoEn() == null) e.setLeidoEn(ahora);
            estados.save(e);
        });
    }

    private AvisoUsuario estado(UUID aviso, UUID usuario) {
        return estados.findByAvisoIdAndUsuarioId(aviso, usuario).orElseGet(() -> {
            AvisoUsuario e = new AvisoUsuario();
            e.setAvisoId(aviso);
            e.setUsuarioId(usuario);
            return e;
        });
    }
}
