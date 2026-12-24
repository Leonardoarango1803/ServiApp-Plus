package pe.gestion.plataforma.observabilidad;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaEsquemaRepositorio;
import pe.gestion.plataforma.control.RepositoriosRespaldos.RespaldoRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;

/**
 * Estado técnico de una empresa para soporte: estado, base y versión de esquema, pool, solicitudes y último error de
 * esta instancia y último respaldo. Lo que depende de la instancia lleva {@code "alcance": "INSTANCIA"}. Si la base de
 * la empresa no responde, el resto se devuelve igual con la base marcada como no disponible.
 */
@Service
public class EstadoTecnico {

    public static final String INSTANCIA = "INSTANCIA";
    private static final int ESPERA_BASE_SEGUNDOS = 3;

    public record Esquema(String version, String estado, String error) {}

    public record Base(boolean disponible, Esquema esquema) {}

    public record Pool(String alcance, boolean abierto, Integer activas, Integer ociosas, Integer total,
                       Integer maximo) {}

    public record Solicitudes(String alcance, OffsetDateTime desde, long total, long ok, long cliente,
                              long servidor) {}

    public record UltimoError(String alcance, OffsetDateTime fecha, String ruta, String idSolicitud) {}

    public record UltimoRespaldo(UUID id, String tipo, String estado, OffsetDateTime creadoEn,
                                 OffsetDateTime terminadoEn, String error) {}

    public record Vista(UUID empresaId, String estado, boolean enMantenimiento, Base base, Pool pool,
                        Solicitudes solicitudes, UltimoError ultimoError, UltimoRespaldo ultimoRespaldo) {}

    private final EstadoEmpresas estados;
    private final EmpresaEsquemaRepositorio esquemas;
    private final RespaldoRepositorio respaldos;
    private final FuentesDatosEmpresa fuentes;
    private final MetricasEmpresa metricas;

    EstadoTecnico(EstadoEmpresas estados, EmpresaEsquemaRepositorio esquemas, RespaldoRepositorio respaldos,
                  FuentesDatosEmpresa fuentes, MetricasEmpresa metricas) {
        this.estados = estados;
        this.esquemas = esquemas;
        this.respaldos = respaldos;
        this.fuentes = fuentes;
        this.metricas = metricas;
    }

    public Vista de(UUID empresaId) {
        EstadoEmpresas.Vista v = estados.de(empresaId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
        Esquema esquema = esquemas.findById(empresaId)
                .map(e -> new Esquema(e.getVersion(), e.getEstado(), e.getError())).orElse(null);
        Base base = new Base(responde(empresaId), esquema);
        Pool pool = fuentes.estadoPool(empresaId)
                .map(p -> new Pool(INSTANCIA, true, p.activas(), p.ociosas(), p.total(), p.maximo()))
                .orElse(new Pool(INSTANCIA, false, null, null, null, null));
        Optional<MetricasEmpresa.Contadores> c = metricas.de(empresaId);
        Solicitudes solicitudes = new Solicitudes(INSTANCIA, metricas.arranque(),
                c.map(MetricasEmpresa.Contadores::solicitudes).orElse(0L),
                c.map(MetricasEmpresa.Contadores::ok).orElse(0L),
                c.map(MetricasEmpresa.Contadores::cliente).orElse(0L),
                c.map(MetricasEmpresa.Contadores::servidor).orElse(0L));
        UltimoError ultimoError = c.map(MetricasEmpresa.Contadores::ultimoError)
                .map(e -> new UltimoError(INSTANCIA, e.fecha(), e.ruta(), e.idSolicitud())).orElse(null);
        UltimoRespaldo respaldo = respaldos.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream().findFirst()
                .map(r -> new UltimoRespaldo(r.getId(), r.getTipo(), r.getEstado(), r.getCreadoEn(),
                        r.getTerminadoEn(), r.getError()))
                .orElse(null);
        return new Vista(empresaId, v.estado().name(), v.enMantenimiento(), base, pool, solicitudes, ultimoError,
                respaldo);
    }

    private boolean responde(UUID empresaId) {
        try {
            return fuentes.responde(empresaId, ESPERA_BASE_SEGUNDOS);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
