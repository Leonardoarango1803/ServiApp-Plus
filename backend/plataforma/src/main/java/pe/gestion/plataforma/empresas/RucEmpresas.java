package pe.gestion.plataforma.empresas;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;

/**
 * RUC verificado: un operador confirma a qué empresa pertenece un RUC y revisa los que comparten varias empresas. Un
 * RUC verificado queda reservado para su empresa mientras no esté ELIMINADA.
 */
@Service
public class RucEmpresas {

    public record EmpresaRuc(UUID id, String ruc, String razonSocial, String estado, OffsetDateTime registradoEn,
                             boolean rucVerificado) {
        static EmpresaRuc de(Empresa e) {
            return new EmpresaRuc(e.getId(), e.getRuc(), e.getRazonSocial(), e.getEstado().name(), e.getCreadoEn(),
                    e.isRucVerificado());
        }
    }

    public record RucRepetido(String ruc, List<EmpresaRuc> empresas) {}

    private final EmpresaRepositorio empresas;
    private final HistorialEmpresas historial;
    private final TransactionTemplate tx;

    RucEmpresas(EmpresaRepositorio empresas, HistorialEmpresas historial,
                @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.empresas = empresas;
        this.historial = historial;
        this.tx = new TransactionTemplate(txControl);
    }

    private static ErrorNegocio verificadoEnOtra() {
        return new ErrorNegocio(HttpStatus.CONFLICT, "RUC_VERIFICADO_EN_OTRA",
                "Otra empresa ya tiene ese RUC verificado");
    }

    /**
     * Marca como verificado el RUC de la empresa y lo deja en su historial. Si otra empresa no ELIMINADA ya lo tiene
     * verificado responde 409 {@code RUC_VERIFICADO_EN_OTRA} sin cambiar nada, también cuando la carrera la detecta el
     * índice único. Verificar un RUC ya verificado no cambia nada.
     */
    public EmpresaRuc verificar(UUID empresaId) {
        try {
            return tx.execute(s -> {
                Empresa e = empresas.findById(empresaId)
                        .orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
                if (e.getEstado() == Empresa.Estado.ELIMINADA) {
                    throw ErrorNegocio.conflicto("No se verifica el RUC de una empresa eliminada");
                }
                if (e.isRucVerificado()) {
                    return EmpresaRuc.de(e);
                }
                if (empresas.existsByRucAndRucVerificadoTrueAndEstadoNot(e.getRuc(), Empresa.Estado.ELIMINADA)) {
                    throw verificadoEnOtra();
                }
                e.setRucVerificado(true);
                empresas.saveAndFlush(e);
                historial.registrar(e.getId(), HistorialEmpresas.RUC_VERIFICADO,
                        HistorialEmpresas.detalle("ruc", e.getRuc()));
                return EmpresaRuc.de(e);
            });
        } catch (DataIntegrityViolationException ex) {
            // ux_empresa_ruc_verificado: otra empresa verificó el mismo RUC en paralelo.
            throw verificadoEnOtra();
        }
    }

    /** RUC que comparten dos o más empresas no ELIMINADA, con cada empresa en orden de registro. */
    @TransaccionControl(readOnly = true)
    public List<RucRepetido> repetidos() {
        Map<String, List<EmpresaRuc>> porRuc = new LinkedHashMap<>();
        for (Empresa e : empresas.conRucRepetido()) {
            porRuc.computeIfAbsent(e.getRuc(), r -> new ArrayList<>()).add(EmpresaRuc.de(e));
        }
        return porRuc.entrySet().stream().map(r -> new RucRepetido(r.getKey(), r.getValue())).toList();
    }
}
