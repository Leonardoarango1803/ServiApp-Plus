package pe.gestion.notificaciones.envios;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.api.UsuariosEmpresa.Destinatario;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.datos.EnvioNotificacion;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.EnvioRepositorio;

/** Consulta del registro de resúmenes enviados: los propios, o los de la empresa para quien gestiona. */
@Service
public class EnviosServicio {

    public record EnvioVista(UUID id, UUID usuarioId, String usuario, String canal, LocalDate fecha, String estado,
                             int intentos, String motivo, String destino, int vencidos, int porVencer,
                             OffsetDateTime actualizadoEn) {}

    private final EnvioRepositorio envios;
    private final UsuariosEmpresa usuarios;

    EnviosServicio(EnvioRepositorio envios, UsuariosEmpresa usuarios) {
        this.envios = envios;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public List<EnvioVista> listar(UUID usuario, boolean todos, LocalDate desde, LocalDate hasta) {
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.minusDays(30) : desde;
        if (h.isBefore(d)) throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        List<EnvioNotificacion> lista = todos ? envios.entre(d, h) : envios.deUsuarioEntre(usuario, d, h);
        Map<UUID, String> nombres = usuarios.activos().stream()
                .collect(Collectors.toMap(Destinatario::id, Destinatario::nombre, (a, b) -> a));
        return lista.stream().map(e -> new EnvioVista(e.getId(), e.getUsuarioId(), nombres.get(e.getUsuarioId()),
                e.getCanal(), e.getFecha(), e.getEstado(), e.getIntentos(), e.getMotivo(), e.getDestino(),
                e.getVencidos(), e.getPorVencer(), e.getActualizadoEn())).toList();
    }

}
