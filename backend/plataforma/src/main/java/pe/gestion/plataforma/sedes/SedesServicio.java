package pe.gestion.plataforma.sedes;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.MiembroIncorporado;
import pe.gestion.compartido.api.CajaConsulta;
import pe.gestion.compartido.api.InventarioConsulta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.SedeDesactivada;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.TrasCommit;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.SedeRepositorio;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.UsuarioSedeRepositorio;
import pe.gestion.plataforma.datos.Sede;
import pe.gestion.plataforma.datos.UsuarioSede;

/**
 * Sedes (locales) de la empresa actual y acceso de cada usuario a ellas. Un usuario sin sedes asignadas queda en la
 * sede principal, que es también su sede por defecto.
 */
@Service
public class SedesServicio implements SedeConsulta {

    public record SedeVista(UUID id, String codigo, String nombre, String direccion, String telefono,
                            boolean principal, boolean activo, boolean porDefecto) {
        static SedeVista de(Sede s, UUID porDefecto) {
            return new SedeVista(s.getId(), s.getCodigo(), s.getNombre(), s.getDireccion(), s.getTelefono(),
                    s.isPrincipal(), s.isActivo(), s.getId().equals(porDefecto));
        }
    }

    public record SedesUsuario(UUID usuarioId, List<SedeVista> sedes, UUID sedePorDefectoId) {}

    /** Sedes activas de un usuario y su sede por defecto. */
    record Asignacion(Set<UUID> sedes, UUID porDefecto) {}

    private final SedeRepositorio sedes;
    private final UsuarioSedeRepositorio asignaciones;
    private final ObjectProvider<VerificadorLimites> limites;
    private final CuentasApi cuentas;
    // 10 s: es el retraso máximo de un cambio de sedes en las otras instancias del servidor.
    private final Cache<String, Asignacion> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(10)).maximumSize(20_000).build();

    private final TransactionTemplate tx;
    private final ObjectProvider<CajaConsulta> cajas;
    private final ObjectProvider<InventarioConsulta> inventario;
    private final ApplicationEventPublisher eventos;
    private final RegistroAuditoria auditoria;

    SedesServicio(SedeRepositorio sedes, UsuarioSedeRepositorio asignaciones,
                  ObjectProvider<VerificadorLimites> limites, CuentasApi cuentas,
                  PlatformTransactionManager transactionManager, ObjectProvider<CajaConsulta> cajas,
                  ObjectProvider<InventarioConsulta> inventario, ApplicationEventPublisher eventos,
                  RegistroAuditoria auditoria) {
        this.sedes = sedes;
        this.asignaciones = asignaciones;
        this.limites = limites;
        this.cuentas = cuentas;
        this.cajas = cajas;
        this.inventario = inventario;
        this.eventos = eventos;
        this.auditoria = auditoria;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Un usuario nuevo en la empresa queda en la sede principal, salvo que ya tenga sedes asignadas. */
    @TransactionalEventListener(fallbackExecution = true)
    void alIncorporarMiembro(MiembroIncorporado evento) {
        ContextoEmpresa.ejecutarComo(evento.empresaId(), () -> {
            tx.executeWithoutResult(s -> {
                if (!asignaciones.existsByUsuarioId(evento.usuarioId())) {
                    asignaciones.save(new UsuarioSede(evento.usuarioId(), principal(), true));
                }
                // Dentro de la transacción nueva: se olvida al confirmarse esta, aunque el evento llegue tras el
                // commit de otra transacción que ya no ejecutará más acciones.
                invalidar(evento.usuarioId());
            });
        });
    }

    // ---------- Acceso ----------

    @Override
    @Transactional(readOnly = true)
    public UUID principal() {
        return sedes.findByPrincipalTrue().map(Sede::getId)
                .orElseThrow(() -> new IllegalStateException("La empresa no tiene sede principal"));
    }

    /**
     * Usuario de la empresa cuyo acceso se limita a sus sedes; vacío si no hay usuario de empresa, si es un acceso de
     * soporte o si tiene el permiso de todas las sedes.
     */
    private Optional<UUID> usuarioLimitado() {
        if (UsuarioActual.empresaId().isEmpty() || UsuarioActual.accesoSoporte().isPresent()
                || UsuarioActual.permisos().contains(PERMISO_TODAS)) {
            return Optional.empty();
        }
        return UsuarioActual.id();
    }

    /** Usuario de la empresa actual, limitado o no; vacío para procesos y operadores. */
    private Optional<UUID> usuarioDeEmpresa() {
        return UsuarioActual.empresaId().isPresent() && UsuarioActual.accesoSoporte().isEmpty()
                ? UsuarioActual.id() : Optional.empty();
    }

    private Asignacion asignacion(UUID usuarioId) {
        String clave = ContextoEmpresa.requerida() + "|" + usuarioId;
        return cache.get(clave, k -> cargar(usuarioId));
    }

    private Asignacion cargar(UUID usuarioId) {
        Set<UUID> activas = sedes.findByActivoTrueOrderByCodigo().stream().map(Sede::getId).collect(Collectors.toSet());
        List<UsuarioSede> propias = asignaciones.findByUsuarioId(usuarioId).stream()
                .filter(a -> activas.contains(a.getSedeId())).toList();
        if (propias.isEmpty()) {
            UUID principal = principal();
            return new Asignacion(Set.of(principal), principal);
        }
        Set<UUID> ids = propias.stream().map(UsuarioSede::getSedeId).collect(Collectors.toUnmodifiableSet());
        UUID porDefecto = propias.stream().filter(UsuarioSede::isPorDefecto).map(UsuarioSede::getSedeId).findFirst()
                .orElse(propias.get(0).getSedeId());
        return new Asignacion(ids, porDefecto);
    }

    /**
     * Olvida las asignaciones guardadas en memoria de la empresa actual (o de un usuario) después del commit: si se
     * olvidaran antes, una consulta simultánea volvería a guardar las asignaciones anteriores.
     */
    void invalidar(UUID usuarioId) {
        String empresa = ContextoEmpresa.requerida().toString();
        TrasCommit.ejecutar(() -> olvidar(empresa, usuarioId));
    }

    private void olvidar(String empresa, UUID usuarioId) {
        if (usuarioId == null) {
            cache.asMap().keySet().removeIf(k -> k.startsWith(empresa + "|"));
        } else {
            cache.invalidate(empresa + "|" + usuarioId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> accesibles() {
        return usuarioLimitado().map(u -> asignacion(u).sedes());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SedeInfo> todas() {
        return sedes.findAll().stream()
                .map(s -> new SedeInfo(s.getId(), s.getCodigo(), s.getNombre(), s.isActivo(), s.isPrincipal()))
                .sorted(java.util.Comparator.comparing(SedeInfo::codigo)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> accesiblesDe(UUID usuarioId, java.util.Collection<String> permisos) {
        if (usuarioId == null || (permisos != null && permisos.contains(PERMISO_TODAS))) {
            return Optional.empty();
        }
        if (UsuarioActual.accesoSoporte().isPresent() && UsuarioActual.id().map(usuarioId::equals).orElse(false)) {
            return Optional.empty();
        }
        return Optional.of(asignacion(usuarioId).sedes());
    }

    /** Sede por defecto del usuario actual; la principal si no hay usuario de empresa. */
    @Transactional(readOnly = true)
    public UUID porDefecto() {
        return usuarioDeEmpresa().map(u -> asignacion(u).porDefecto()).orElseGet(this::principal);
    }

    /** Como {@link #porDefecto()}, leído en la transacción en curso: para responder después de un cambio. */
    private UUID porDefectoSinMemoria() {
        return usuarioDeEmpresa().map(u -> cargar(u).porDefecto()).orElseGet(this::principal);
    }

    @Override
    @Transactional(readOnly = true)
    public UUID resolver(UUID sedeId) {
        if (sedeId == null) {
            return porDefecto();
        }
        existente(sedeId);
        exigirAcceso(sedeId);
        return sedeId;
    }

    @Override
    @Transactional(readOnly = true)
    public UUID resolverParaEscribir(UUID sedeId) {
        UUID id = resolver(sedeId);
        Sede s = existente(id);
        if (!s.isActivo()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_INACTIVA", "La sede " + s.getNombre() + " está inactiva");
        }
        return id;
    }

    @Override
    @Transactional
    public UUID fijarParaEscribir(UUID sedeId) {
        UUID id = resolverParaEscribir(sedeId);
        boolean activa = sedes.activaFijada(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Sede no encontrada"));
        if (!activa) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_INACTIVA",
                    "La sede " + existente(id).getNombre() + " está inactiva");
        }
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> paraConsulta(UUID sedeId) {
        if (sedeId == null) {
            return accesibles();
        }
        existente(sedeId);
        exigirAcceso(sedeId);
        return Optional.of(Set.of(sedeId));
    }

    private Sede existente(UUID sedeId) {
        return sedes.findById(sedeId).orElseThrow(() -> ErrorNegocio.validacion("sedeId", "Sede no válida: " + sedeId));
    }

    private void exigirAcceso(UUID sedeId) {
        if (!tieneAcceso(sedeId)) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "No tiene acceso a esa sede");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean activa(UUID sedeId) {
        return sedeId != null && sedes.findById(sedeId).map(Sede::isActivo).orElse(false);
    }

    @Override
    public String codigo(UUID sedeId) {
        return sedeId == null ? null : sedes.findById(sedeId).map(Sede::getCodigo).orElse(null);
    }

    @Override
    public String nombre(UUID sedeId) {
        return sedeId == null ? null : sedes.findById(sedeId).map(Sede::getNombre).orElse(null);
    }

    @Override
    public String direccion(UUID sedeId) {
        return sedeId == null ? null : sedes.findById(sedeId).map(Sede::getDireccion).orElse(null);
    }

    // ---------- Sedes de cada usuario ----------

    /** Sedes activas a las que el usuario actual tiene acceso, con su sede por defecto marcada. */
    @Transactional(readOnly = true)
    public List<SedeVista> mias() {
        UUID porDefecto = porDefecto();
        Optional<Set<UUID>> propias = accesibles();
        return sedes.findByActivoTrueOrderByCodigo().stream()
                .filter(s -> propias.map(p -> p.contains(s.getId())).orElse(true))
                .map(s -> SedeVista.de(s, porDefecto)).toList();
    }

    @Transactional(readOnly = true)
    public SedesUsuario sedesDe(UUID usuarioId) {
        exigirMiembro(usuarioId);
        return vista(usuarioId, asignacion(usuarioId));
    }

    private SedesUsuario vista(UUID usuarioId, Asignacion a) {
        List<SedeVista> lista = sedes.findAllById(a.sedes()).stream()
                .sorted(Comparator.comparing(Sede::getCodigo))
                .map(s -> SedeVista.de(s, a.porDefecto())).toList();
        return new SedesUsuario(usuarioId, lista, a.porDefecto());
    }

    @Transactional
    public SedesUsuario asignar(UUID usuarioId, List<UUID> sedeIds, UUID porDefecto) {
        exigirMiembro(usuarioId);
        Set<UUID> ids = sedeIds == null ? Set.of() : new LinkedHashSet<>(sedeIds);
        if (ids.isEmpty()) {
            throw ErrorNegocio.validacion("sedeIds", "Asigne al menos una sede");
        }
        if (porDefecto == null || !ids.contains(porDefecto)) {
            throw ErrorNegocio.validacion("sedePorDefectoId", "La sede por defecto debe estar entre las asignadas");
        }
        List<Sede> encontradas = sedes.findAllById(ids);
        if (encontradas.size() != ids.size() || encontradas.stream().anyMatch(s -> !s.isActivo())) {
            throw ErrorNegocio.validacion("sedeIds", "Solo se asignan sedes activas de la empresa");
        }
        List<UsuarioSede> anteriores = asignaciones.findByUsuarioId(usuarioId);
        asignaciones.borrarDeUsuario(usuarioId);
        for (UUID id : ids) {
            asignaciones.save(new UsuarioSede(usuarioId, id, id.equals(porDefecto)));
        }
        asignaciones.flush();
        invalidar(usuarioId);
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "USUARIOS.SEDES_ASIGNADAS", "USUARIO", usuarioId)
                .cambios(Cambios.nuevos()
                        .de("sedes", anteriores.stream().map(UsuarioSede::getSedeId).toList(), List.copyOf(ids))
                        .de("sedePorDefecto", anteriores.stream().filter(UsuarioSede::isPorDefecto)
                                .map(UsuarioSede::getSedeId).findFirst().orElse(null), porDefecto)));
        // La memoria se vacía recién tras el commit: la respuesta se arma con lo leído en esta transacción.
        return vista(usuarioId, cargar(usuarioId));
    }

    private void exigirMiembro(UUID usuarioId) {
        if (cuentas.membresia(usuarioId, ContextoEmpresa.requerida()).isEmpty()) {
            throw ErrorNegocio.noEncontrado("Usuario no encontrado en la empresa");
        }
    }

    // ---------- Administración ----------

    @Transactional
    public UUID asegurarPrincipal() {
        return sedes.findByPrincipalTrue()
                .orElseGet(() -> sedes.save(new Sede("PRINCIPAL", "Sede principal", null, true)))
                .getId();
    }

    /** Todas las sedes de la empresa, activas e inactivas. */
    @Transactional(readOnly = true)
    public List<SedeVista> listar() {
        UUID porDefecto = porDefecto();
        return sedes.findAll().stream().sorted(Comparator.comparing(Sede::getCodigo))
                .map(s -> SedeVista.de(s, porDefecto)).toList();
    }

    @Transactional
    public SedeVista crear(String codigo, String nombre, String direccion, String telefono) {
        if (sedes.existsByCodigo(codigo)) {
            throw ErrorNegocio.conflicto("Ya existe una sede con el código " + codigo);
        }
        limites.ifAvailable(l -> l.verificar(VerificadorLimites.SEDES, sedes::countByActivoTrue));
        Sede s = new Sede(codigo, nombre, direccion, false);
        s.setTelefono(telefono);
        Sede nueva = sedes.save(s);
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "SEDES.SEDE_CREADA", "SEDE", nueva.getId())
                .sede(nueva.getId()).cambios(Cambios.nuevos().de("codigo", null, codigo).de("nombre", null, nombre)
                        .de("direccion", null, direccion).de("telefono", null, telefono)));
        return SedeVista.de(nueva, porDefecto());
    }

    /**
     * Edita los datos de la sede (el código no cambia) y, con {@code principal} verdadero, la vuelve la sede principal
     * en la misma transacción; la anterior deja de serlo.
     */
    @Transactional
    public SedeVista editar(UUID sedeId, String nombre, String direccion, String telefono, Boolean principal) {
        Sede s = sedes.findById(sedeId).orElseThrow(() -> ErrorNegocio.noEncontrado("Sede no encontrada"));
        Cambios cambios = Cambios.nuevos().de("nombre", s.getNombre(), nombre)
                .de("direccion", s.getDireccion(), direccion).de("telefono", s.getTelefono(), telefono);
        UUID[] principalAnterior = {null};
        s.setNombre(nombre);
        s.setDireccion(direccion);
        s.setTelefono(telefono);
        if (Boolean.TRUE.equals(principal) && !s.isPrincipal()) {
            if (!s.isActivo()) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_INACTIVA",
                        "Una sede inactiva no puede ser la principal");
            }
            sedes.findByPrincipalTrue().ifPresent(anterior -> {
                principalAnterior[0] = anterior.getId();
                anterior.setPrincipal(false);
                sedes.saveAndFlush(anterior);
            });
            s.setPrincipal(true);
            cambios.de("principal", false, true);
        }
        sedes.saveAndFlush(s);
        invalidar(null);
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, "SEDES.SEDE_EDITADA", "SEDE", sedeId).sede(sedeId)
                .cambios(cambios));
        if (s.isPrincipal() && principalAnterior[0] != null) {
            auditoria.accion(Accion.de(Modulos.CONFIGURACION, "SEDES.SEDE_PRINCIPAL_CAMBIADA", "SEDE", sedeId)
                    .sede(sedeId).cambios(Cambios.nuevos().de("sedePrincipal", principalAnterior[0], sedeId)));
        }
        return SedeVista.de(s, porDefectoSinMemoria());
    }

    /**
     * Activa o desactiva una sede. Desactivarla exige que no sea la principal, que no tenga cajas abiertas ni traslados
     * sin recibir y que sus almacenes estén en cero (409 {@code SEDE_CON_PENDIENTES} con los motivos). Sus usuarios la
     * pierden y los demás módulos cierran lo suyo con {@link SedeDesactivada}. Reactivarla respeta el límite del plan;
     * sus almacenes siguen inactivos y nadie la recibe asignada.
     */
    @Transactional
    public SedeVista cambiarEstado(UUID sedeId, boolean activo) {
        // La sede se bloquea antes de leer su estado: primero la sede, luego sus almacenes (cuadrar-stock-al-revertir-y-mudar).
        Sede s = sedes.bloquear(sedeId).orElseThrow(() -> ErrorNegocio.noEncontrado("Sede no encontrada"));
        if (s.isActivo() == activo) {
            return SedeVista.de(s, porDefecto());
        }
        if (activo) {
            limites.ifAvailable(l -> l.verificar(VerificadorLimites.SEDES, sedes::countByActivoTrue));
            s.setActivo(true);
            sedes.saveAndFlush(s);
            auditoria.accion(Accion.de(Modulos.CONFIGURACION, "SEDES.SEDE_REACTIVADA", "SEDE", sedeId).sede(sedeId)
                    .cambios(Cambios.nuevos().de("activo", false, true)));
        } else {
            eventos.publishEvent(new pe.gestion.compartido.api.SedePorDesactivarse(sedeId));
            List<String> motivos = pendientes(s);
            if (!motivos.isEmpty()) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_CON_PENDIENTES",
                        "La sede " + s.getNombre() + " tiene pendientes: " + String.join(", ", motivos))
                        .con("motivos", motivos);
            }
            s.setActivo(false);
            sedes.saveAndFlush(s);
            reasignarUsuarios(sedeId);
            eventos.publishEvent(new SedeDesactivada(sedeId));
            auditoria.accion(Accion.de(Modulos.CONFIGURACION, "SEDES.SEDE_DESACTIVADA", "SEDE", sedeId).sede(sedeId)
                    .cambios(Cambios.nuevos().de("activo", true, false)));
        }
        invalidar(null);
        return SedeVista.de(s, porDefectoSinMemoria());
    }

    private List<String> pendientes(Sede s) {
        List<String> motivos = new ArrayList<>();
        if (s.isPrincipal()) {
            motivos.add("PRINCIPAL");
        }
        CajaConsulta caja = cajas.getIfAvailable();
        if (caja != null && caja.sesionesAbiertas(s.getId()) > 0) {
            motivos.add("CAJA_ABIERTA");
        }
        InventarioConsulta inv = inventario.getIfAvailable();
        if (inv != null && inv.stockEnSede(s.getId())) {
            motivos.add("STOCK");
        }
        if (inv != null && inv.trasladosPendientes(s.getId()) > 0) {
            motivos.add("TRASLADOS");
        }
        return motivos;
    }

    /** Quita la sede a sus usuarios; quien la tenía por defecto pasa a otra de sus sedes o a la principal. */
    private void reasignarUsuarios(UUID sedeId) {
        Set<UUID> activas = sedes.findByActivoTrueOrderByCodigo().stream().map(Sede::getId).collect(Collectors.toSet());
        UUID principal = principal();
        for (UsuarioSede a : asignaciones.findBySedeId(sedeId)) {
            asignaciones.delete(a);
            asignaciones.flush();
            if (!a.isPorDefecto()) {
                continue;
            }
            List<UsuarioSede> restantes = asignaciones.findByUsuarioId(a.getUsuarioId()).stream()
                    .filter(r -> activas.contains(r.getSedeId()))
                    .sorted(Comparator.comparing(r -> !r.getSedeId().equals(principal))).toList();
            if (restantes.isEmpty()) {
                asignaciones.save(new UsuarioSede(a.getUsuarioId(), principal, true));
            } else {
                restantes.get(0).setPorDefecto(true);
            }
        }
        asignaciones.flush();
    }
}
