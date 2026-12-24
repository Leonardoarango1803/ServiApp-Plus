package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.Cupon;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.RepositoriosPrecios.CuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoCuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoPromocionRepositorio;

/** Balance de promociones y cupones por rango y sede, solo con ventas no anuladas. */
@Service
public class ReportePromocionesServicio {

    public record PromocionUso(UUID promocionId, String nombre, String tipo, long lineas, BigDecimal unidades,
                               BigDecimal descuento) {}

    public record CuponUso(UUID cuponId, String codigo, long usos, BigDecimal descuento) {}

    public record Reporte(LocalDate desde, LocalDate hasta, UUID sedeId, List<PromocionUso> promociones,
                          List<CuponUso> cupones, BigDecimal descuentoPromociones, BigDecimal descuentoCupones) {}

    private final UsoPromocionRepositorio usosPromocion;
    private final UsoCuponRepositorio usosCupon;
    private final PromocionRepositorio promociones;
    private final CuponRepositorio cupones;
    private final SedeConsulta sedes;
    private static final UUID SIN_SEDE = new UUID(0, 0);

    ReportePromocionesServicio(UsoPromocionRepositorio usosPromocion, UsoCuponRepositorio usosCupon,
                               PromocionRepositorio promociones, CuponRepositorio cupones, SedeConsulta sedes) {
        this.usosPromocion = usosPromocion;
        this.usosCupon = usosCupon;
        this.promociones = promociones;
        this.cupones = cupones;
        this.sedes = sedes;
    }

    @Transactional(readOnly = true)
    public Reporte reporte(LocalDate desde, LocalDate hasta, UUID sedeId) {
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.minusDays(30) : desde;
        if (d.isAfter(h)) {
            throw ErrorNegocio.validacion("desde", "La fecha de inicio no puede ser posterior a la de fin");
        }
        // Con sedeId: esa sede, si el usuario tiene acceso (403 si no). Sin sedeId: solo las sedes del usuario
        // (cambio completar-filtros-por-sede); vacío es acceso a todas.
        if (sedeId != null) {
            sedes.resolver(sedeId);
        }
        Optional<Set<UUID>> visibles = sedeId != null ? Optional.of(Set.of(sedeId)) : sedes.accesibles();
        boolean todas = visibles.isEmpty();
        // Un conjunto vacío no es válido en "in": se pasa una sede que no existe.
        Set<UUID> filtro = visibles.filter(v -> !v.isEmpty()).orElse(Set.of(SIN_SEDE));
        List<PromocionUso> ps = usosPromocion.resumen(d, h, todas, filtro).stream().map(f -> {
            UUID id = (UUID) f[0];
            Promocion p = promociones.findById(id).orElse(null);
            return new PromocionUso(id, p == null ? null : p.getNombre(), p == null ? null : p.getTipo(),
                    ((Number) f[1]).longValue(), (BigDecimal) f[2], (BigDecimal) f[3]);
        }).sorted(Comparator.comparing(PromocionUso::descuento).reversed()).toList();
        List<CuponUso> cs = usosCupon.resumen(d, h, todas, filtro).stream().map(f -> {
            UUID id = (UUID) f[0];
            return new CuponUso(id, cupones.findById(id).map(Cupon::getCodigo).orElse(null),
                    ((Number) f[1]).longValue(), (BigDecimal) f[2]);
        }).sorted(Comparator.comparing(CuponUso::descuento).reversed()).toList();
        return new Reporte(d, h, sedeId, ps, cs,
                ps.stream().map(PromocionUso::descuento).reduce(BigDecimal.ZERO, BigDecimal::add),
                cs.stream().map(CuponUso::descuento).reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
