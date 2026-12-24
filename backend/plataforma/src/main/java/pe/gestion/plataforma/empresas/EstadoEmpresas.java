package pe.gestion.plataforma.empresas;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.persistencia.ResolutorBaseDatos;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.EmpresaEsquema;
import pe.gestion.plataforma.control.Repositorios.EmpresaEsquemaRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;

/**
 * Vista en caché del estado de cada empresa, consultada en cada petición. Se invalida al
 * cambiar el estado; resuelve además el nombre de la base de datos de cada empresa.
 */
@Component
public class EstadoEmpresas implements ResolutorBaseDatos {

    public record Vista(UUID id, Empresa.Estado estado, boolean esquemaFallido, UUID planId, String rubro,
                        String nombreBd, boolean enMantenimiento) {
        /** Sus usuarios pueden entrar: a operar (ACTIVA) o a consultar y exportar (VENCIDA, SUSPENDIDA, DADA_DE_BAJA). */
        public boolean operable() {
            return estado == Empresa.Estado.ACTIVA || estado == Empresa.Estado.VENCIDA
                    || estado == Empresa.Estado.SUSPENDIDA || estado == Empresa.Estado.DADA_DE_BAJA;
        }

        /** Su base no se puede usar ahora: esquema fallido o restauración en curso. */
        public boolean noDisponible() {
            return esquemaFallido || enMantenimiento;
        }
    }

    private final EmpresaRepositorio empresas;
    private final EmpresaEsquemaRepositorio esquemas;
    private final Cache<UUID, Optional<Vista>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30))
            .maximumSize(50_000)
            .build();

    public EstadoEmpresas(EmpresaRepositorio empresas, EmpresaEsquemaRepositorio esquemas) {
        this.empresas = empresas;
        this.esquemas = esquemas;
    }

    public Optional<Vista> de(UUID empresaId) {
        return cache.get(empresaId, this::cargar);
    }

    private Optional<Vista> cargar(UUID id) {
        return empresas.findById(id).map(e -> {
            boolean fallido = esquemas.findById(id).map(s -> EmpresaEsquema.FALLIDA.equals(s.getEstado())).orElse(false);
            return new Vista(e.getId(), e.getEstado(), fallido, e.getPlanId(), e.getRubro(), e.getNombreBd(),
                    e.isEnMantenimiento());
        });
    }

    /** Invalida ahora y, si hay una transacción en curso, también al confirmarse. */
    public void invalidar(UUID empresaId) {
        cache.invalidate(empresaId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    cache.invalidate(empresaId);
                }
            });
        }
    }

    @Override
    public String nombreBaseDatos(UUID empresaId) {
        return de(empresaId).map(Vista::nombreBd)
                .orElseThrow(() -> new IllegalStateException("Empresa desconocida: " + empresaId));
    }
}
