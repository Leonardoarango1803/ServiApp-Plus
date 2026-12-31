package pe.gestion.notificaciones.envios;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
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
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.EmpresasActivas;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.api.UsuariosEmpresa.Destinatario;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.notificaciones.avisos.AvisosServicio;
import pe.gestion.notificaciones.avisos.AvisosServicio.AvisoVista;
import pe.gestion.notificaciones.avisos.ConfiguracionAvisos;
import pe.gestion.notificaciones.datos.EnvioNotificacion;
import pe.gestion.notificaciones.datos.PreferenciaNotificacion;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.EnvioRepositorio;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.PreferenciaRepositorio;
import pe.gestion.notificaciones.envios.CanalEnvio.Destino;
import pe.gestion.notificaciones.envios.CanalEnvio.Resumen;

/**
 * Resumen diario por usuario y canal: una vez pasada la hora de la empresa, reclama el envío del día (clave única por
 * usuario, canal y fecha), lo envía o lo omite, y reintenta los fallidos hasta tres intentos en el día.
 */
@Service
public class ResumenesServicio {

    private static final Logger LOG = LoggerFactory.getLogger(ResumenesServicio.class);
    public static final int MAXIMO_INTENTOS = 3;

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String FALLIDO = "FALLIDO";
    public static final String OMITIDO = "OMITIDO";

    public record Procesamiento(int empresas, int envios) {}

    private final EmpresasActivas empresas;
    private final AccesoModulo modulos;
    private final EmpresaActual empresa;
    private final UsuariosEmpresa usuarios;
    private final PreferenciaRepositorio preferencias;
    private final EnvioRepositorio envios;
    private final AvisosServicio avisos;
    private final ConfiguracionAvisos configuracion;
    private final ObjectProvider<CanalEnvio> canales;
    private final TransactionTemplate tx;

    @PersistenceContext
    private EntityManager em;

    ResumenesServicio(EmpresasActivas empresas, AccesoModulo modulos, EmpresaActual empresa, UsuariosEmpresa usuarios,
                      PreferenciaRepositorio preferencias, EnvioRepositorio envios, AvisosServicio avisos,
                      ConfiguracionAvisos configuracion, ObjectProvider<CanalEnvio> canales,
                      PlatformTransactionManager transacciones) {
        this.empresas = empresas;
        this.modulos = modulos;
        this.empresa = empresa;
        this.usuarios = usuarios;
        this.preferencias = preferencias;
        this.envios = envios;
        this.avisos = avisos;
        this.configuracion = configuracion;
        this.canales = canales;
        this.tx = new TransactionTemplate(transacciones);
    }

    /** Procesa todas las empresas activas en el momento indicado (hora de Lima). */
    public Procesamiento procesar(LocalDateTime ahora) {
        return procesar(ahora, empresas.activas());
    }

    public Procesamiento procesar(LocalDateTime ahora, Collection<UUID> ids) {
        int n = 0;
        int total = 0;
        for (UUID id : ids) {
            try {
                total += ContextoEmpresa.ejecutarComo(id, () -> procesarEmpresa(ahora));
                n++;
            } catch (RuntimeException e) {
                LOG.warn("No se pudo procesar el resumen de la empresa {}: {}", id, e.getMessage());
            }
        }
        return new Procesamiento(n, total);
    }

    /** Envíos intentados en la empresa actual; 0 si el módulo está inactivo o aún no es la hora. */
    int procesarEmpresa(LocalDateTime ahora) {
        if (!modulos.activo(Modulos.NOTIFICACIONES)) return 0;
        if (ahora.toLocalTime().isBefore(configuracion.horaResumen())) return 0;
        LocalDate fecha = ahora.toLocalDate();
        List<PreferenciaNotificacion> conCanal = tx.execute(s -> preferencias.conCanal());
        List<EnvioNotificacion> fallidos = tx.execute(s ->
                envios.findByFechaAndEstadoAndIntentosLessThan(fecha, FALLIDO, MAXIMO_INTENTOS));
        if ((conCanal == null || conCanal.isEmpty()) && (fallidos == null || fallidos.isEmpty())) return 0;

        Map<UUID, Destinatario> activos = usuarios.activos().stream()
                .collect(Collectors.toMap(Destinatario::id, Function.identity(), (a, b) -> a));
        Map<UUID, PreferenciaNotificacion> prefs = conCanal == null ? Map.of() : conCanal.stream()
                .collect(Collectors.toMap(PreferenciaNotificacion::getUsuarioId, Function.identity()));
        Map<String, CanalEnvio> porCanal = new LinkedHashMap<>();
        canales.orderedStream().forEach(c -> porCanal.putIfAbsent(c.canal(), c));
        String nombreEmpresa = Optional.ofNullable(empresa.datos().razonSocial()).orElse("tu empresa");
        // El envío del día es uno solo: con una fuente ocupada saldría incompleto. Se intenta en la próxima vuelta.
        if (!avisos.sincronizar()) return 0;

        int n = 0;
        List<EnvioNotificacion> pendientes = new ArrayList<>();
        for (PreferenciaNotificacion p : prefs.values()) {
            if (!activos.containsKey(p.getUsuarioId())) continue;
            for (String canal : List.of(CanalEnvio.CORREO, CanalEnvio.WHATSAPP)) {
                boolean activo = CanalEnvio.CORREO.equals(canal) ? p.isCorreoActivo() : p.isWhatsappActivo();
                if (!activo) continue;
                UUID nuevo = UUID.randomUUID();
                Integer reclamado = tx.execute(s -> envios.reclamar(nuevo, p.getUsuarioId(), canal, fecha));
                if (reclamado != null && reclamado == 1) {
                    pendientes.add(tx.execute(s -> envios.findById(nuevo).orElseThrow()));
                }
            }
        }
        if (fallidos != null) pendientes.addAll(fallidos);
        for (EnvioNotificacion e : pendientes) {
            Destinatario d = activos.get(e.getUsuarioId());
            enviar(e, d, prefs.get(e.getUsuarioId()), porCanal.get(e.getCanal()), nombreEmpresa, fecha);
            n++;
        }
        return n;
    }

    private void enviar(EnvioNotificacion e, Destinatario d, PreferenciaNotificacion p, CanalEnvio canal,
                        String nombreEmpresa, LocalDate fecha) {
        boolean activo = p != null && (CanalEnvio.CORREO.equals(e.getCanal()) ? p.isCorreoActivo() : p.isWhatsappActivo());
        if (d == null || !activo) {
            cerrar(e, OMITIDO, "El usuario ya no está activo o desactivó el canal", null, 0, 0, false);
            return;
        }
        List<AvisoVista> lista = tx.execute(s -> avisos.visibles(d.id(), d.permisos(), fecha));
        Resumen resumen = new Resumen(nombreEmpresa, fecha, lista == null ? List.of() : lista);
        boolean correo = CanalEnvio.CORREO.equals(e.getCanal());
        String direccion = correo ? d.correo() : p.getTelefono();
        String destino = correo ? Enmascarado.correo(direccion) : Enmascarado.telefono(direccion);
        int vencidos = (int) resumen.vencidos();
        int porVencer = (int) resumen.porVencer();
        if (resumen.avisos().isEmpty()) {
            cerrar(e, OMITIDO, "Sin avisos", destino, 0, 0, false);
        } else if (canal == null || !canal.configurado()) {
            cerrar(e, OMITIDO, "Canal no configurado en la plataforma", destino, vencidos, porVencer, false);
        } else if (direccion == null || direccion.isBlank()) {
            cerrar(e, OMITIDO, "Sin destino para el canal", destino, vencidos, porVencer, false);
        } else {
            try {
                canal.enviar(new Destino(d.nombre(), direccion), resumen);
                cerrar(e, ENVIADO, null, destino, vencidos, porVencer, true);
            } catch (RuntimeException ex) {
                String motivo = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                cerrar(e, FALLIDO, motivo.length() > 300 ? motivo.substring(0, 300) : motivo, destino, vencidos,
                        porVencer, true);
            }
        }
    }

    private void cerrar(EnvioNotificacion e, String estado, String motivo, String destino, int vencidos,
                        int porVencer, boolean intento) {
        tx.executeWithoutResult(s -> {
            // El resumen ya salió: su resultado se guarda aunque haya que esperar, para no enviarlo dos veces.
            EsperaBloqueos.sinLimite(em);
            EnvioNotificacion x = envios.findById(e.getId()).orElseThrow();
            x.setEstado(estado);
            x.setMotivo(motivo);
            if (destino != null) x.setDestino(destino);
            x.setVencidos(vencidos);
            x.setPorVencer(porVencer);
            if (intento) x.setIntentos(x.getIntentos() + 1);
            x.setActualizadoEn(OffsetDateTime.now());
            envios.save(x);
        });
    }
}
