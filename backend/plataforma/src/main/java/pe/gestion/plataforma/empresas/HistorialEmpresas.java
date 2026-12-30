package pe.gestion.plataforma.empresas;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.EmpresaEvento;
import pe.gestion.plataforma.control.RepositoriosBackoffice.EventoRepositorio;

/** Historial de lo que operadores y procesos hicieron con cada empresa. */
@Service
public class HistorialEmpresas {

    public static final String REGISTRO = "REGISTRO";
    public static final String ACTIVACION = "ACTIVACION";
    public static final String ESTADO = "ESTADO";
    public static final String PLAN = "PLAN";
    public static final String PAGO = "PAGO";
    public static final String PAGO_ANULADO = "PAGO_ANULADO";
    public static final String PRUEBA_EXTENDIDA = "PRUEBA_EXTENDIDA";
    public static final String MODULO = "MODULO";
    public static final String NOTA = "NOTA";
    public static final String IMPLEMENTACION = "IMPLEMENTACION";
    public static final String SOPORTE = "SOPORTE";
    public static final String RESPALDO = "RESPALDO";
    public static final String RESTAURACION = "RESTAURACION";
    public static final String BAJA = "BAJA";
    public static final String RUC_VERIFICADO = "RUC_VERIFICADO";
    public static final String MARCA = "MARCA";
    /** Primer acceso entregado al administrador, con su forma de entrega: quién vio una clave. */
    public static final String ACCESO = "ACCESO";

    /** Enlace de recuperación enviado al administrador por pedido de un operador, con su motivo. */
    public static final String RECUPERACION = "RECUPERACION";

    private static final java.util.Set<String> TIPOS = java.util.Set.of(REGISTRO, ACTIVACION, ESTADO, PLAN, PAGO,
            PAGO_ANULADO, PRUEBA_EXTENDIDA, MODULO, NOTA, IMPLEMENTACION, SOPORTE, RESPALDO, RESTAURACION, BAJA,
            RUC_VERIFICADO, MARCA, ACCESO, RECUPERACION);

    public record EventoVista(UUID id, String tipo, Map<String, Object> detalle, UUID operadorId,
                              OffsetDateTime fecha) {
        static EventoVista de(EmpresaEvento e) {
            return new EventoVista(e.getId(), e.getTipo(), e.getDetalle(), e.getOperadorId(), e.getFecha());
        }
    }

    private final EventoRepositorio eventos;

    HistorialEmpresas(EventoRepositorio eventos) {
        this.eventos = eventos;
    }

    /** Detalle a partir de pares clave, valor; los valores nulos se omiten. */
    public static Map<String, Object> detalle(Object... claveValor) {
        Map<String, Object> d = new LinkedHashMap<>();
        for (int i = 0; i + 1 < claveValor.length; i += 2) {
            if (claveValor[i + 1] != null) {
                Object v = claveValor[i + 1];
                d.put(String.valueOf(claveValor[i]), v instanceof UUID || v instanceof java.time.temporal.Temporal
                        || v instanceof Enum<?> ? v.toString() : v);
            }
        }
        return d;
    }

    /** Registra un evento en la transacción de control en curso; el operador sale del token, nulo en procesos. */
    @TransaccionControl
    public void registrar(UUID empresaId, String tipo, Map<String, Object> detalle) {
        UUID operador = UsuarioActual.rolOperador().isPresent() ? UsuarioActual.id().orElse(null) : null;
        eventos.save(new EmpresaEvento(empresaId, tipo, detalle, operador));
    }

    @TransaccionControl(readOnly = true)
    public Pagina<EventoVista> listar(UUID empresaId, String tipo, int pagina, int tamano) {
        PageRequest p = PageRequest.of(Math.max(0, pagina), Math.min(Math.max(1, tamano), 100));
        if (tipo == null || tipo.isBlank()) {
            return Pagina.de(eventos.de(empresaId, p), EventoVista::de);
        }
        if (!TIPOS.contains(tipo)) {
            throw ErrorNegocio.validacion("tipo", "Tipo de evento no válido: " + tipo);
        }
        // PAGO trae los pagos registrados y los anulados.
        java.util.List<String> tipos = PAGO.equals(tipo) ? java.util.List.of(PAGO, PAGO_ANULADO) : java.util.List.of(tipo);
        return Pagina.de(eventos.deTipos(empresaId, tipos, p), EventoVista::de);
    }
}
