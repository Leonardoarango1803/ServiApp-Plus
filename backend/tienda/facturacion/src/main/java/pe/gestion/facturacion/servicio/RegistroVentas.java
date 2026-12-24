package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.RepositoriosConsultaComprobantes.ComprobanteConsultaRepositorio;

/**
 * Registro de ventas del mes ({@code FACTURACION:CONSULTAR}): una fila por comprobante emitido en el mes (por su fecha
 * de emisión), en todos sus estados, de las sedes del usuario. Los comprobantes de prueba no entran.
 * <p>
 * Convenciones del registro de ventas de SUNAT: el tipo es el código del catálogo 01 (01 factura, 03 boleta, 07 nota de
 * crédito) y el tipo de documento del cliente el del catálogo 06; las notas de crédito van con sus importes en negativo
 * y la serie-número del comprobante al que se refieren; un comprobante dado de baja ({@code ANULADO}) o rechazado va con
 * sus importes en cero, porque no tiene efecto tributario, y su estado lo identifica.
 */
@Service
public class RegistroVentas {

    public static final List<String> COLUMNAS = List.of("fecha", "tipo", "serie", "numero", "tipo_doc_cliente",
            "num_doc_cliente", "cliente", "gravadas", "exoneradas", "inafectas", "igv", "total", "estado",
            "referencia");

    /** Estados sin efecto tributario: sus importes van en cero. */
    private static final Set<String> SIN_EFECTO = Set.of(Comprobante.ANULADO, Comprobante.RECHAZADO);

    private final ComprobanteConsultaRepositorio consulta;
    private final ConsultaComprobantes comprobantes;
    private final SedeConsulta sedes;

    RegistroVentas(ComprobanteConsultaRepositorio consulta, ConsultaComprobantes comprobantes, SedeConsulta sedes) {
        this.consulta = consulta;
        this.comprobantes = comprobantes;
        this.sedes = sedes;
    }

    /** Periodo AAAA-MM; otro formato responde 400 {@code VALIDACION} en {@code periodo}. */
    public static YearMonth periodo(String periodo) {
        if (periodo == null || !periodo.trim().matches("\\d{4}-\\d{2}")) {
            throw ErrorNegocio.validacion("periodo", "Indique el periodo como AAAA-MM");
        }
        try {
            return YearMonth.parse(periodo.trim());
        } catch (DateTimeParseException e) {
            throw ErrorNegocio.validacion("periodo", "Indique el periodo como AAAA-MM");
        }
    }

    /**
     * Tabla del registro del periodo, ordenada por fecha, tipo, serie y número. Con {@code sedeId}, solo esa sede (403
     * sin acceso); sin él, las sedes del usuario.
     */
    @Transactional(readOnly = true)
    public Tabla registro(YearMonth periodo, UUID sedeId) {
        Optional<Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        Specification<Comprobante> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            visibles.ifPresent(v -> ps.add(v.isEmpty() ? cb.disjunction() : root.get("sedeId").in(v)));
            ps.add(cb.between(root.get("fechaEmision"), periodo.atDay(1), periodo.atEndOfMonth()));
            ps.add(cb.isFalse(root.get("prueba")));
            return cb.and(ps.toArray(Predicate[]::new));
        };
        List<Comprobante> lista = consulta.findAll(spec, Sort.by("fechaEmision", "tipoSunat", "serie", "numero"));
        Map<UUID, Comprobante> referencias = comprobantes.referencias(lista);
        List<List<Object>> filas = new ArrayList<>();
        for (Comprobante c : lista) {
            Comprobante r = c.referenciaId == null ? null : referencias.get(c.referenciaId);
            filas.add(java.util.Arrays.asList(c.fechaEmision, c.tipoSunat, c.serie, c.numero,
                    c.clienteTipoDocumento, c.clienteNumeroDocumento, c.clienteNombre, importe(c, c.gravadas),
                    importe(c, c.exoneradas), importe(c, c.inafectas), importe(c, c.igv), importe(c, c.total),
                    c.estado, r == null ? null : r.numeroCompleto()));
        }
        return new Tabla("Registro de ventas " + periodo, COLUMNAS, filas, null);
    }

    /** Importe con el signo del registro: negativo en las notas de crédito, cero sin efecto tributario. */
    private static BigDecimal importe(Comprobante c, BigDecimal valor) {
        BigDecimal v = valor == null || SIN_EFECTO.contains(c.estado) ? BigDecimal.ZERO : valor;
        v = v.setScale(2, java.math.RoundingMode.HALF_UP);
        return Comprobante.NOTA_CREDITO.equals(c.tipo) && v.signum() != 0 ? v.negate() : v;
    }
}
