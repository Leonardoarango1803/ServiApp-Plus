package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.precios.datos.Cupon;
import pe.gestion.precios.datos.RepositoriosPrecios.CuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoCuponRepositorio;

/** Registro, edición limitada, desactivación y consulta de cupones con código. */
@Service
public class CuponesServicio {

    public static final String CUPON_CON_USOS = "CUPON_CON_USOS";
    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9_-]{3,40}");

    /** {@code canales}: MOSTRADOR, WHATSAPP o WEB; vacío = todos. */
    public record CuponDatos(String codigo, String tipo, BigDecimal valor, BigDecimal tope, BigDecimal minimo,
                             Integer limiteUsos, Boolean acumulable, LocalDate desde, LocalDate hasta,
                             List<String> canales) {

        public CuponDatos(String codigo, String tipo, BigDecimal valor, BigDecimal tope, BigDecimal minimo,
                          Integer limiteUsos, Boolean acumulable, LocalDate desde, LocalDate hasta) {
            this(codigo, tipo, valor, tope, minimo, limiteUsos, acumulable, desde, hasta, null);
        }
    }

    public record CuponVista(UUID id, String codigo, String tipo, BigDecimal valor, BigDecimal tope, BigDecimal minimo,
                             Integer limiteUsos, long usos, Long disponibles, boolean acumulable, LocalDate desde,
                             LocalDate hasta, boolean activo, List<String> canales, UUID campanaId) {}

    private final CuponRepositorio cupones;
    private final UsoCuponRepositorio usos;
    private final RegistroAuditoria auditoria;

    CuponesServicio(CuponRepositorio cupones, UsoCuponRepositorio usos, RegistroAuditoria auditoria) {
        this.cupones = cupones;
        this.usos = usos;
        this.auditoria = auditoria;
    }

    /** Campos del cupón que se comparan en la auditoría; las fechas como texto. */
    static Map<String, Object> foto(Cupon c) {
        Map<String, Object> f = new java.util.LinkedHashMap<>();
        f.put("codigo", c.getCodigo());
        f.put("tipo", c.getTipo());
        f.put("valor", c.getValor());
        f.put("tope", c.getTope());
        f.put("minimo", c.getMinimo());
        f.put("limiteUsos", c.getLimiteUsos());
        f.put("acumulable", c.isAcumulable());
        f.put("desde", c.getDesde() == null ? null : c.getDesde().toString());
        f.put("hasta", c.getHasta() == null ? null : c.getHasta().toString());
        f.put("canales", java.util.Set.copyOf(c.getCanales()));
        f.put("activo", c.isActivo());
        return f;
    }

    private void auditar(String codigo, Cupon c, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.PRECIOS, codigo, "CUPON", c.getId()).cambios(cambios)
                .detalle("codigo", c.getCodigo()));
    }

    CuponVista vista(Cupon c, long usados) {
        Long disponibles = c.getLimiteUsos() == null ? null : Math.max(0, c.getLimiteUsos() - usados);
        return new CuponVista(c.getId(), c.getCodigo(), c.getTipo(), c.getValor(), c.getTope(), c.getMinimo(),
                c.getLimiteUsos(), usados, disponibles, c.isAcumulable(), c.getDesde(), c.getHasta(), c.isActivo(),
                List.copyOf(c.getCanales()), c.getCampanaId());
    }

    private CuponVista vista(Cupon c) {
        return vista(c, c.getId() == null ? 0 : usos.countByCuponIdAndAnuladoFalse(c.getId()));
    }

    private Cupon entidad(UUID id) {
        return cupones.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Cupón no encontrado"));
    }

    @Transactional(readOnly = true)
    public List<CuponVista> listar() {
        List<Cupon> todos = cupones.findAllByOrderByCodigoAsc();
        Map<UUID, Long> usados = todos.isEmpty() ? Map.of() : usos.usosVigentes(todos.stream().map(Cupon::getId).toList())
                .stream().collect(Collectors.toMap(f -> (UUID) f[0], f -> ((Number) f[1]).longValue()));
        return todos.stream().map(c -> vista(c, usados.getOrDefault(c.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public CuponVista consultar(UUID id) {
        return vista(entidad(id));
    }

    @Transactional
    public CuponVista crear(CuponDatos d) {
        validar(d);
        if (cupones.existsByCodigoNormalizado(Cupon.normalizar(d.codigo()))) {
            throw ErrorNegocio.conflicto("Ya existe un cupón con el código " + d.codigo().trim())
                    .con("codigo", d.codigo().trim());
        }
        Cupon c = new Cupon();
        aplicar(c, d);
        CuponVista v = vista(cupones.saveAndFlush(c));
        auditar("PRECIOS.CUPON_CREADO", c, PromocionesServicio.cambios(null, foto(c)));
        return v;
    }

    @Transactional
    public CuponVista actualizar(UUID id, CuponDatos d) {
        Cupon c = entidad(id);
        Map<String, Object> antes = foto(c);
        validar(d);
        String normalizado = Cupon.normalizar(d.codigo());
        if (!normalizado.equals(c.getCodigoNormalizado()) && cupones.existsByCodigoNormalizado(normalizado)) {
            throw ErrorNegocio.conflicto("Ya existe un cupón con el código " + d.codigo().trim());
        }
        if (usos.existsByCuponId(id)) {
            boolean mismoDescuento = normalizado.equals(c.getCodigoNormalizado()) && d.tipo().equals(c.getTipo())
                    && d.valor().compareTo(c.getValor()) == 0
                    && (d.tope() == null ? c.getTope() == null : c.getTope() != null && d.tope().compareTo(c.getTope()) == 0);
            if (!mismoDescuento || d.hasta().isAfter(c.getHasta()) || !d.desde().equals(c.getDesde())
                    || !PromocionesServicio.canales(d.canales()).equals(c.getCanales())
                    || !Objects.equals(d.acumulable() == null || d.acumulable(), c.isAcumulable())) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, CUPON_CON_USOS,
                        "El cupón ya se usó: no puede cambiar su código, su descuento ni alargar su vigencia")
                        .con("cuponId", id);
            }
        }
        aplicar(c, d);
        auditar("PRECIOS.CUPON_EDITADO", c, PromocionesServicio.cambios(antes, foto(c)));
        return vista(c);
    }

    @Transactional
    public CuponVista desactivar(UUID id) {
        Cupon c = entidad(id);
        boolean antes = c.isActivo();
        c.setActivo(false);
        auditar("PRECIOS.CUPON_DESACTIVADO", c, Cambios.nuevos().de("activo", antes, false));
        return vista(c);
    }

    private static void validar(CuponDatos d) {
        if (d == null || d.codigo() == null || !CODIGO.matcher(d.codigo().trim()).matches()) {
            throw ErrorNegocio.validacion("codigo", "El código tiene de 3 a 40 letras, números, - o _");
        }
        if (!MotorCupones.PORCENTAJE.equals(d.tipo()) && !MotorCupones.MONTO.equals(d.tipo())) {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser PORCENTAJE o MONTO");
        }
        if (d.valor() == null || d.valor().signum() <= 0) {
            throw ErrorNegocio.validacion("valor", "El valor debe ser mayor que 0");
        }
        if (MotorCupones.PORCENTAJE.equals(d.tipo()) && d.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ErrorNegocio.validacion("valor", "El porcentaje no puede pasar de 100");
        }
        if (d.tope() != null && (d.tope().signum() <= 0 || MotorCupones.MONTO.equals(d.tipo()))) {
            throw ErrorNegocio.validacion("tope", "El tope es mayor que 0 y solo aplica a cupones de porcentaje");
        }
        if (d.minimo() != null && d.minimo().signum() < 0) {
            throw ErrorNegocio.validacion("minimo", "El monto mínimo no puede ser negativo");
        }
        if (d.limiteUsos() != null && d.limiteUsos() <= 0) {
            throw ErrorNegocio.validacion("limiteUsos", "El límite de usos debe ser mayor que 0");
        }
        if (d.desde() == null || d.hasta() == null) {
            throw ErrorNegocio.validacion("desde", "Las fechas de inicio y fin son obligatorias");
        }
        if (d.hasta().isBefore(d.desde())) {
            throw ErrorNegocio.validacion("hasta", "La fecha de fin no puede ser anterior a la de inicio");
        }
        PromocionesServicio.canales(d.canales());
    }

    private static void aplicar(Cupon c, CuponDatos d) {
        c.setCodigo(d.codigo());
        c.setTipo(d.tipo());
        c.setValor(d.valor());
        c.setTope(d.tope());
        c.setMinimo(d.minimo());
        c.setLimiteUsos(d.limiteUsos());
        c.setAcumulable(d.acumulable() == null || d.acumulable());
        c.setDesde(d.desde());
        c.setHasta(d.hasta());
        c.getCanales().clear();
        c.getCanales().addAll(PromocionesServicio.canales(d.canales()));
    }
}
