package pe.gestion.facturacion.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.facturacion.datos.RepositoriosConfiguracionFacturacion.SedeFacturacionRepositorio;
import pe.gestion.facturacion.datos.RepositoriosConfiguracionFacturacion.SerieComprobanteRepositorio;
import pe.gestion.facturacion.datos.SedeFacturacion;
import pe.gestion.facturacion.datos.SerieComprobante;

/**
 * Series de comprobantes por sede y código de establecimiento SUNAT de cada sede ({@code FACTURACION:CONFIGURAR}).
 * <ul>
 *   <li>Una serie es {@code B} (boletas y sus notas de crédito) o {@code F} (facturas y sus notas) y tres letras o
 *   dígitos, única en la empresa (409 {@code SERIE_DUPLICADA}).</li>
 *   <li>Su correlativo empieza en 1 o en el número indicado, para continuar una numeración anterior.</li>
 *   <li>Una sede tiene a lo sumo una serie activa por tipo: crear o activar otra responde 409
 *   {@code SERIE_ACTIVA_EXISTE} (hay que desactivar la anterior primero; no se reemplaza sola).</li>
 *   <li>Una serie con comprobantes no se borra ni cambia de tipo o sede (409 {@code SERIE_EN_USO}): solo se
 *   desactiva.</li>
 * </ul>
 * Para la emisión ofrece {@link #serieActivaBloqueada}, {@link #tomarNumero} y {@link #codigoEstablecimiento}.
 */
@Service
public class SeriesFacturacionServicio {

    /** Código de establecimiento del domicilio fiscal, que se usa para la sede principal si no se configuró otro. */
    public static final String DOMICILIO_FISCAL = "0000";
    public static final long NUMERO_MAXIMO = 99_999_999L;
    private static final Pattern FORMATO_SERIE = Pattern.compile("^[BF][A-Z0-9]{3}$");
    private static final Pattern FORMATO_ESTABLECIMIENTO = Pattern.compile("^[0-9]{4}$");
    private static final Map<String, Character> PREFIJOS = Map.of(SerieComprobante.BOLETA, 'B',
            SerieComprobante.NOTA_CREDITO_BOLETA, 'B', SerieComprobante.FACTURA, 'F',
            SerieComprobante.NOTA_CREDITO_FACTURA, 'F');

    public record SerieSolicitud(UUID sedeId, String tipo, String serie, Long inicio) {}

    /** Cambios de una serie: estado y, si no tiene comprobantes, tipo o sede. Los campos nulos no cambian. */
    public record SerieEdicion(Boolean activa, String tipo, UUID sedeId) {}

    public record SerieVista(UUID id, UUID sedeId, String sedeNombre, String tipo, String serie, long siguiente,
                             boolean activa, boolean enUso, OffsetDateTime creadoEn) {}

    public record EstablecimientoVista(UUID sedeId, String sedeNombre, boolean principal,
                                       String codigoEstablecimiento) {}

    private final SerieComprobanteRepositorio series;
    private final SedeFacturacionRepositorio establecimientos;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    SeriesFacturacionServicio(SerieComprobanteRepositorio series, SedeFacturacionRepositorio establecimientos,
                              SedeConsulta sedes, RegistroAuditoria auditoria) {
        this.series = series;
        this.establecimientos = establecimientos;
        this.sedes = sedes;
        this.auditoria = auditoria;
    }

    // ---------- Series ----------

    /** Series de las sedes del usuario, opcionalmente de una sola sede. */
    @Transactional(readOnly = true)
    public List<SerieVista> listar(UUID sedeId) {
        if (sedeId != null) {
            sedes.resolver(sedeId);
        }
        return series.findAllByOrderBySerieAsc().stream()
                .filter(s -> sedeId == null || sedeId.equals(s.sedeId))
                .filter(s -> sedes.tieneAcceso(s.sedeId))
                .map(this::vista).toList();
    }

    @Transactional
    public SerieVista crear(SerieSolicitud s) {
        if (s == null || s.sedeId() == null) {
            throw ErrorNegocio.validacion("sedeId", "Indique la sede de la serie");
        }
        UUID sede = sedes.resolverParaEscribir(s.sedeId());
        String tipo = tipo(s.tipo());
        String serie = serie(s.serie(), tipo);
        long inicio = s.inicio() == null ? 1 : s.inicio();
        if (inicio < 1 || inicio > NUMERO_MAXIMO) {
            throw ErrorNegocio.validacion("inicio", "El número inicial va de 1 a " + NUMERO_MAXIMO);
        }
        if (series.existsBySerie(serie)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SERIE_DUPLICADA",
                    "La serie " + serie + " ya existe en la empresa").con("serie", serie);
        }
        exigirSinOtraActiva(sede, tipo, null);
        SerieComprobante n = new SerieComprobante();
        n.sedeId = sede;
        n.tipo = tipo;
        n.serie = serie;
        n.siguiente = inicio;
        n.activa = true;
        n.creadoPor = UsuarioActual.id().orElse(null);
        series.saveAndFlush(n);
        auditar("FACTURACION.SERIE_CREADA", n, Cambios.nuevos().de("serie", null, serie).de("tipo", null, tipo)
                .de("siguiente", null, inicio));
        return vista(n);
    }

    /**
     * Activa o desactiva la serie, o cambia su tipo o su sede si todavía no tiene comprobantes (409
     * {@code SERIE_EN_USO}). Activarla exige que la sede no tenga otra serie activa del mismo tipo.
     */
    @Transactional
    public SerieVista editar(UUID id, SerieEdicion e) {
        if (e == null) {
            throw ErrorNegocio.validacion("activa", "Indique los cambios de la serie");
        }
        SerieComprobante s = paraActualizar(id);
        String tipo = e.tipo() == null ? s.tipo : tipo(e.tipo());
        UUID sede = e.sedeId() == null ? s.sedeId : sedes.resolverParaEscribir(e.sedeId());
        boolean activa = e.activa() == null ? s.activa : e.activa();
        Cambios cambios = Cambios.nuevos();
        if (!tipo.equals(s.tipo) || !sede.equals(s.sedeId)) {
            if (series.enUso(s.serie)) {
                throw enUso(s);
            }
            serie(s.serie, tipo);
            cambios.de("tipo", s.tipo, tipo).de("sedeId", s.sedeId, sede);
        }
        if (activa) {
            exigirSinOtraActiva(sede, tipo, s.id);
        }
        boolean antes = s.activa;
        s.tipo = tipo;
        s.sedeId = sede;
        s.activa = activa;
        series.saveAndFlush(s);
        if (antes != activa) {
            auditar(activa ? "FACTURACION.SERIE_ACTIVADA" : "FACTURACION.SERIE_DESACTIVADA", s,
                    cambios.de("activa", antes, activa));
        } else if (!cambios.vacio()) {
            auditar("FACTURACION.SERIE_EDITADA", s, cambios);
        }
        return vista(s);
    }

    /** Borra una serie sin comprobantes; con comprobantes responde 409 {@code SERIE_EN_USO} (solo se desactiva). */
    @Transactional
    public void eliminar(UUID id) {
        SerieComprobante s = paraActualizar(id);
        if (series.enUso(s.serie)) {
            throw enUso(s);
        }
        series.delete(s);
        auditar("FACTURACION.SERIE_ELIMINADA", s, Cambios.nuevos().de("serie", s.serie, null));
    }

    // ---------- Para la emisión ----------

    /**
     * La serie activa de la sede para el tipo (BOLETA, FACTURA, NOTA_CREDITO_BOLETA o NOTA_CREDITO_FACTURA), con su
     * fila bloqueada ({@code SELECT … FOR UPDATE}) hasta el fin de la transacción en curso: dos emisiones a la vez
     * toman números distintos y consecutivos, y si la transacción se revierte el número no se pierde. Debe llamarse
     * dentro de la transacción que guarda el comprobante.
     */
    @Transactional
    public Optional<SerieComprobante> serieActivaBloqueada(UUID sedeId, String tipo) {
        if (sedeId == null || tipo == null) {
            return Optional.empty();
        }
        return series.activaBloqueada(sedeId, tipo);
    }

    /**
     * Devuelve el próximo número de la serie y lo incrementa, en la misma transacción que la bloqueó con
     * {@link #serieActivaBloqueada}. Con la serie agotada responde 422 {@code SERIE_AGOTADA}.
     */
    @Transactional
    public long tomarNumero(SerieComprobante s) {
        if (s.siguiente > NUMERO_MAXIMO) {
            throw ErrorNegocio.regla("SERIE_AGOTADA", "La serie " + s.serie + " llegó a su último número");
        }
        long numero = s.siguiente;
        s.siguiente = numero + 1;
        series.saveAndFlush(s);
        return numero;
    }

    /**
     * Código de establecimiento SUNAT de la sede: el configurado o, si no hay, {@value #DOMICILIO_FISCAL} para la sede
     * principal (el domicilio fiscal). Vacío para otra sede sin código.
     */
    @Transactional(readOnly = true)
    public Optional<String> codigoEstablecimiento(UUID sedeId) {
        if (sedeId == null) {
            return Optional.empty();
        }
        Optional<String> propio = establecimientos.findById(sedeId).map(x -> x.codigoEstablecimiento);
        if (propio.isPresent()) {
            return propio;
        }
        return sedeId.equals(sedes.principal()) ? Optional.of(DOMICILIO_FISCAL) : Optional.empty();
    }

    // ---------- Códigos de establecimiento ----------

    /** Sedes del usuario con su código de establecimiento (el de la principal, {@code 0000} si no se configuró). */
    @Transactional(readOnly = true)
    public List<EstablecimientoVista> establecimientos() {
        UUID principal = sedes.principal();
        return sedes.todas().stream().filter(x -> sedes.tieneAcceso(x.id()))
                .map(x -> new EstablecimientoVista(x.id(), x.nombre(), x.id().equals(principal),
                        codigoEstablecimiento(x.id()).orElse(null)))
                .toList();
    }

    @Transactional
    public EstablecimientoVista fijarEstablecimiento(UUID sedeId, String codigo) {
        UUID sede = sedes.resolver(sedeId);
        String c = codigo == null ? "" : codigo.trim();
        if (!FORMATO_ESTABLECIMIENTO.matcher(c).matches()) {
            throw ErrorNegocio.validacion("codigoEstablecimiento",
                    "El código de establecimiento tiene cuatro dígitos (0000 para el domicilio fiscal)");
        }
        SedeFacturacion f = establecimientos.findById(sede).orElseGet(() -> {
            SedeFacturacion n = new SedeFacturacion();
            n.sedeId = sede;
            return n;
        });
        String antes = f.codigoEstablecimiento;
        f.codigoEstablecimiento = c;
        f.modificadoEn = OffsetDateTime.now();
        establecimientos.save(f);
        auditoria.accion(Accion.de(Modulos.FACTURACION, "FACTURACION.ESTABLECIMIENTO_CAMBIADO", "SEDE", sede)
                .sede(sede).cambios(Cambios.nuevos().de("codigoEstablecimiento", antes, c)));
        return new EstablecimientoVista(sede, sedes.nombre(sede), sede.equals(sedes.principal()), c);
    }

    // ---------- Internos ----------

    private static String tipo(String tipo) {
        if (tipo == null || !PREFIJOS.containsKey(tipo)) {
            throw ErrorNegocio.validacion("tipo",
                    "El tipo es BOLETA, FACTURA, NOTA_CREDITO_BOLETA o NOTA_CREDITO_FACTURA");
        }
        return tipo;
    }

    /** La serie en mayúsculas, con el formato B o F y tres letras o dígitos, y la letra que pide el tipo. */
    private static String serie(String serie, String tipo) {
        String s = serie == null ? "" : serie.trim().toUpperCase(Locale.ROOT);
        if (!FORMATO_SERIE.matcher(s).matches()) {
            throw ErrorNegocio.validacion("serie", "La serie es B o F seguida de tres letras o dígitos, por ejemplo B001");
        }
        char prefijo = PREFIJOS.get(tipo);
        if (s.charAt(0) != prefijo) {
            throw ErrorNegocio.validacion("serie", "Una serie de " + tipo + " empieza por " + prefijo);
        }
        return s;
    }

    private void exigirSinOtraActiva(UUID sede, String tipo, UUID propia) {
        series.findBySedeIdAndTipoAndActivaTrue(sede, tipo).filter(o -> !o.id.equals(propia)).ifPresent(o -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SERIE_ACTIVA_EXISTE", "La sede ya tiene activa la serie "
                    + o.serie + " para " + tipo + ": desactívela primero").con("serieId", o.id).con("serie", o.serie);
        });
    }

    private static ErrorNegocio enUso(SerieComprobante s) {
        return new ErrorNegocio(HttpStatus.CONFLICT, "SERIE_EN_USO", "La serie " + s.serie
                + " ya tiene comprobantes: no se puede borrar ni cambiar de tipo o sede, solo desactivarse")
                .con("serie", s.serie);
    }

    /** La serie con su fila bloqueada, si el usuario tiene acceso a su sede (si no, 403 de la sede). */
    private SerieComprobante paraActualizar(UUID id) {
        SerieComprobante s = series.paraActualizar(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la serie " + id));
        sedes.resolver(s.sedeId);
        return s;
    }

    private void auditar(String codigo, SerieComprobante s, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.FACTURACION, codigo, "SERIE_COMPROBANTE", s.id).sede(s.sedeId)
                .cambios(cambios).detalle("serie", s.serie).detalle("tipo", s.tipo));
    }

    private SerieVista vista(SerieComprobante s) {
        return new SerieVista(s.id, s.sedeId, sedes.nombre(s.sedeId), s.tipo, s.serie, s.siguiente, s.activa,
                series.enUso(s.serie), s.creadoEn);
    }
}
