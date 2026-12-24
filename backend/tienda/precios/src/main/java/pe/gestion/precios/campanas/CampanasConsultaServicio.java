package pe.gestion.precios.campanas;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CampanasConsulta;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.precios.datos.Campana;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.RepositoriosPrecios.CampanaRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;

/** Campañas activas para la tienda web, con sus promociones vigentes en la fecha. */
@Service
class CampanasConsultaServicio implements CampanasConsulta {

    private final CampanaRepositorio campanas;
    private final PromocionRepositorio promociones;
    private final CampanasServicio servicio;
    private final AccesoModulo modulos;

    CampanasConsultaServicio(CampanaRepositorio campanas, PromocionRepositorio promociones,
                             CampanasServicio servicio, AccesoModulo modulos) {
        this.modulos = modulos;
        this.campanas = campanas;
        this.promociones = promociones;
        this.servicio = servicio;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CampanaVigente> activa(String codigo, LocalDate fecha) {
        return buscar(codigo, fecha).map(c -> new CampanaVigente(c.getId(), c.getCodigo(), c.getNombre(),
                c.getDescripcion(), c.getDesde(), c.getHasta(), List.copyOf(c.getCanales()), c.getBannerRuta() != null,
                c.getDestacados().stream().map(x -> new Destacado(x.getProductoId(), x.getModeloId())).toList(),
                promociones.findByCampanaIdOrderByNombreAsc(c.getId()).stream()
                        .filter(p -> Promocion.ACTIVA.equals(p.getEstado()) && !fecha.isBefore(p.getDesde())
                                && !fecha.isAfter(p.getHasta()))
                        .map(p -> new PromocionVigente(p.getId(), p.getNombre(), p.getTipo(), p.getHasta()))
                        .toList()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Banner> banner(String codigo, LocalDate fecha) {
        return buscar(codigo, fecha).flatMap(servicio::banner)
                .map(b -> new Banner(b.tipo(), b.sha256(), b.contenido()));
    }

    private Optional<Campana> buscar(String codigo, LocalDate fecha) {
        if (codigo == null || codigo.isBlank() || !modulos.activo(Modulos.PRECIOS)) return Optional.empty();
        return campanas.findByCodigoNormalizado(Campana.normalizar(codigo))
                .filter(c -> Campana.ACTIVA.equals(c.estado(fecha)));
    }
}
