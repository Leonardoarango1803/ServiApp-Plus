package pe.gestion.precios.campanas;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.Campana;
import pe.gestion.precios.datos.FechaEspecial;
import pe.gestion.precios.datos.RepositoriosPrecios.FechaEspecialRepositorio;

/**
 * Calendario de fechas especiales: las sugeridas por la plataforma (que la empresa puede ocultar) y las propias, cada
 * ocurrencia con las campañas que la cubren.
 */
@Service
public class FechasEspecialesServicio {

    public static final String DIAS_AVISO_FECHA_ESPECIAL = "DIAS_AVISO_FECHA_ESPECIAL";
    public static final int DIAS_AVISO_DEFECTO = 21;
    public static final String FECHA_DE_PLATAFORMA = "FECHA_DE_PLATAFORMA";
    static final int MAX_DIAS_CALENDARIO = 731;

    /** Fecha propia: mes y día; con año es única, sin año se repite cada año. */
    public record FechaDatos(String nombre, Integer mes, Integer dia, Integer anio) {}

    /** Oculta o muestra una fecha. */
    public record VisibilidadDatos(Boolean oculta) {}

    public record FechaVista(UUID id, String codigo, String nombre, Integer mes, Integer dia, String regla,
                             Integer anio, String origen, boolean oculta, LocalDate proxima) {}

    public record CampanaCorta(UUID id, String codigo, String nombre, String estado) {}

    public record FechaCalendario(UUID fechaId, String codigo, String nombre, LocalDate fecha, String origen,
                                  boolean oculta, boolean conCampana, List<CampanaCorta> campanas) {}

    private final FechaEspecialRepositorio fechas;
    private final CampanasServicio campanas;
    private final Parametros parametros;

    FechasEspecialesServicio(FechaEspecialRepositorio fechas, CampanasServicio campanas, Parametros parametros) {
        this.fechas = fechas;
        this.campanas = campanas;
        this.parametros = parametros;
    }

    @Transactional(readOnly = true)
    public List<FechaVista> listar() {
        LocalDate hoy = Fechas.hoy();
        return fechas.findAllByOrderByNombreAsc().stream().map(f -> vista(f, hoy)).toList();
    }

    @Transactional
    public FechaVista crear(FechaDatos d) {
        validar(d);
        FechaEspecial f = new FechaEspecial();
        f.setNombre(d.nombre().trim());
        f.setFecha(d.mes(), d.dia(), d.anio());
        return vista(fechas.saveAndFlush(f), Fechas.hoy());
    }

    @Transactional
    public FechaVista actualizar(UUID id, FechaDatos d) {
        FechaEspecial f = propia(id);
        validar(d);
        f.setNombre(d.nombre().trim());
        f.setFecha(d.mes(), d.dia(), d.anio());
        return vista(fechas.saveAndFlush(f), Fechas.hoy());
    }

    @Transactional
    public void eliminar(UUID id) {
        fechas.delete(propia(id));
    }

    @Transactional
    public FechaVista visibilidad(UUID id, VisibilidadDatos d) {
        if (d == null || d.oculta() == null) throw ErrorNegocio.validacion("oculta", "Indique si la fecha se oculta");
        FechaEspecial f = entidad(id);
        f.setOculta(d.oculta());
        return vista(f, Fechas.hoy());
    }

    /** Ocurrencias entre dos fechas (por defecto, desde hoy un año), ordenadas por fecha. */
    @Transactional(readOnly = true)
    public List<FechaCalendario> calendario(LocalDate desde, LocalDate hasta, boolean incluirOcultas) {
        LocalDate d = desde == null ? Fechas.hoy() : desde;
        LocalDate h = hasta == null ? d.plusYears(1).minusDays(1) : hasta;
        if (h.isBefore(d)) throw ErrorNegocio.validacion("hasta", "La fecha final no puede ser anterior a la inicial");
        if (d.plusDays(MAX_DIAS_CALENDARIO).isBefore(h)) {
            throw ErrorNegocio.validacion("hasta", "El calendario abarca hasta dos años");
        }
        return ocurrencias(d, h, incluirOcultas);
    }

    /** Ocurrencias visibles sin campaña desde hoy hasta la anticipación configurada (y a lo sumo {@code hasta}). */
    @Transactional(readOnly = true)
    public List<FechaCalendario> sinCampana(LocalDate hasta) {
        LocalDate hoy = Fechas.hoy();
        int dias = Math.max(0, parametros.entero(DIAS_AVISO_FECHA_ESPECIAL, null, DIAS_AVISO_DEFECTO));
        LocalDate limite = hoy.plusDays(dias);
        if (hasta != null && hasta.isBefore(limite)) limite = hasta;
        if (limite.isBefore(hoy)) return List.of();
        return ocurrencias(hoy, limite, false).stream().filter(o -> !o.conCampana()).toList();
    }

    private List<FechaCalendario> ocurrencias(LocalDate desde, LocalDate hasta, boolean incluirOcultas) {
        List<Campana> cs = campanas.queCubren(desde, hasta);
        LocalDate hoy = Fechas.hoy();
        List<FechaCalendario> r = new ArrayList<>();
        for (FechaEspecial f : fechas.findAll()) {
            if (f.isOculta() && !incluirOcultas) continue;
            for (LocalDate dia : CalendarioFechas.entre(f.getMes(), f.getDia(), f.getRegla(), f.getAnio(), desde,
                    hasta)) {
                List<CampanaCorta> cubren = cs.stream().filter(c -> c.cubre(dia))
                        .map(c -> new CampanaCorta(c.getId(), c.getCodigo(), c.getNombre(), c.estado(hoy))).toList();
                r.add(new FechaCalendario(f.getId(), f.getCodigo(), f.getNombre(), dia, f.getOrigen(), f.isOculta(),
                        !cubren.isEmpty(), cubren));
            }
        }
        r.sort(Comparator.comparing(FechaCalendario::fecha).thenComparing(FechaCalendario::nombre));
        return r;
    }

    private FechaEspecial entidad(UUID id) {
        return fechas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Fecha especial no encontrada"));
    }

    private FechaEspecial propia(UUID id) {
        FechaEspecial f = entidad(id);
        if (!FechaEspecial.EMPRESA.equals(f.getOrigen())) {
            throw ErrorNegocio.regla(FECHA_DE_PLATAFORMA,
                    "Las fechas sugeridas por la plataforma no se editan ni se eliminan: se pueden ocultar");
        }
        return f;
    }

    private static void validar(FechaDatos d) {
        if (d == null || d.nombre() == null || d.nombre().isBlank() || d.nombre().trim().length() > 120) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio, de hasta 120 caracteres");
        }
        if (d.mes() == null || d.mes() < 1 || d.mes() > 12) {
            throw ErrorNegocio.validacion("mes", "El mes va de 1 a 12");
        }
        if (d.anio() != null && (d.anio() < 2000 || d.anio() > 2100)) {
            throw ErrorNegocio.validacion("anio", "El año va de 2000 a 2100");
        }
        // Sin año se admite el 29 de febrero (cae el 28 en los años no bisiestos).
        int maximo = YearMonth.of(d.anio() == null ? 2028 : d.anio(), d.mes()).lengthOfMonth();
        if (d.dia() == null || d.dia() < 1 || d.dia() > maximo) {
            throw ErrorNegocio.validacion("dia", "El día no existe en ese mes");
        }
    }

    private static FechaVista vista(FechaEspecial f, LocalDate hoy) {
        LocalDate proxima = CalendarioFechas.entre(f.getMes(), f.getDia(), f.getRegla(), f.getAnio(), hoy,
                hoy.plusYears(1)).stream().findFirst().orElse(null);
        return new FechaVista(f.getId(), f.getCodigo(), f.getNombre(), f.getMes() == null ? null : (int) f.getMes(),
                f.getDia() == null ? null : (int) f.getDia(), f.getRegla(), f.getAnio(), f.getOrigen(), f.isOculta(),
                proxima);
    }
}
