package pe.gestion.caja.servicio;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.RepositoriosCaja.SesionRepositorio;
import pe.gestion.compartido.api.CajaConsulta;

@Service
class CajaConsultaServicio implements CajaConsulta, pe.gestion.compartido.api.CajaResumen {

    private final SesionRepositorio sesiones;

    CajaConsultaServicio(SesionRepositorio sesiones) {
        this.sesiones = sesiones;
    }

    @Override
    @Transactional(readOnly = true)
    public long sesionesAbiertas(UUID sedeId) {
        return sesiones.countBySedeIdAndEstado(sedeId, CajaSesion.ABIERTA);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, java.math.BigDecimal> diferencias(java.time.LocalDate desde, java.time.LocalDate hasta) {
        java.util.Map<UUID, java.math.BigDecimal> r = new java.util.HashMap<>();
        for (Object[] f : sesiones.diferenciasPorSede(desde, hasta)) {
            r.put((UUID) f[0], (java.math.BigDecimal) f[1]);
        }
        return r;
    }
}
