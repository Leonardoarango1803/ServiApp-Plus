package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;

/** Parámetros de caja por empresa o sede: modo de caja, caja obligatoria y tolerancia de arqueo. */
@Component
public class ConfiguracionCaja {

    public static final String POR_USUARIO = "POR_USUARIO";
    public static final String COMPARTIDA = "COMPARTIDA";
    public static final Set<String> MODOS = Set.of(POR_USUARIO, COMPARTIDA);

    public record Configuracion(UUID sedeId, String modoCaja, boolean cajaObligatoria, BigDecimal toleranciaCaja) {}

    private final Parametros parametros;
    private final SedeConsulta sedes;

    ConfiguracionCaja(Parametros parametros, SedeConsulta sedes) {
        this.parametros = parametros;
        this.sedes = sedes;
    }

    public String modoCaja(UUID sede) {
        String modo = parametros.valor(Parametros.MODO_CAJA, sede).orElse(POR_USUARIO);
        return MODOS.contains(modo) ? modo : POR_USUARIO;
    }

    public boolean obligatoria(UUID sede) {
        return parametros.booleano(Parametros.CAJA_OBLIGATORIA, sede, false);
    }

    public BigDecimal tolerancia(UUID sede) {
        return parametros.decimal(Parametros.TOLERANCIA_CAJA, sede, BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public Configuracion consultar(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        return new Configuracion(sede, modoCaja(sede), obligatoria(sede), tolerancia(sede));
    }

    /** Establece los valores indicados a nivel de empresa (sin sede) o de la sede. */
    @Transactional
    public Configuracion establecer(UUID sedeId, String modoCaja, Boolean cajaObligatoria, BigDecimal tolerancia) {
        if (sedeId == null && !sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Solo quien tiene acceso a todas las sedes cambia la configuración de toda la empresa; indique la sede");
        }
        UUID sede = sedeId == null ? null : sedes.resolverParaEscribir(sedeId);
        if (modoCaja != null) {
            if (!MODOS.contains(modoCaja)) {
                throw ErrorNegocio.validacion("modoCaja", "Modo de caja no válido; use uno de " + MODOS);
            }
            parametros.establecer(Parametros.MODO_CAJA, modoCaja, sede);
        }
        if (cajaObligatoria != null) {
            parametros.establecer(Parametros.CAJA_OBLIGATORIA, cajaObligatoria.toString(), sede);
        }
        if (tolerancia != null) {
            if (tolerancia.signum() < 0) {
                throw ErrorNegocio.validacion("toleranciaCaja", "La tolerancia no puede ser negativa");
            }
            parametros.establecer(Parametros.TOLERANCIA_CAJA, tolerancia.toPlainString(), sede);
        }
        return consultar(sedeId);
    }
}
