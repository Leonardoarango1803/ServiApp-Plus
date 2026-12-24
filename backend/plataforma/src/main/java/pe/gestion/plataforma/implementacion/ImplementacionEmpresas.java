package pe.gestion.plataforma.implementacion;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.compartido.api.ContadorRecursos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Implementacion;
import pe.gestion.plataforma.control.ImplementacionPaso;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.ImplementacionRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.PasoRepositorio;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.empresas.RecursosEmpresa;

/** Checklist de puesta en marcha de cada empresa. */
@Service
public class ImplementacionEmpresas {

    /** Un paso: el recurso que lo completa, la meta y el módulo que debe estar contratado. */
    private record Definicion(String recurso, long meta, String modulo) {}

    private static final Map<String, Definicion> PASOS = new LinkedHashMap<>();
    static {
        PASOS.put("SEDE", new Definicion(ContadorRecursos.SEDES, 1, null));
        PASOS.put("ALMACEN", new Definicion(ContadorRecursos.ALMACENES, 1, Modulos.INVENTARIO));
        PASOS.put("PRODUCTOS", new Definicion(ContadorRecursos.PRODUCTOS, 10, Modulos.INVENTARIO));
        PASOS.put("USUARIOS", new Definicion(ContadorRecursos.USUARIOS, 2, null));
        PASOS.put("CAJA", new Definicion(ContadorRecursos.CAJAS, 1, Modulos.CAJA));
        PASOS.put("PRIMERA_VENTA", new Definicion(ContadorRecursos.VENTAS, 1, Modulos.VENTAS));
        PASOS.put("CAPACITACION", new Definicion(null, 0, null));
    }

    public static final String COMPLETO = "COMPLETO";
    public static final String PENDIENTE = "PENDIENTE";
    public static final String OMITIDO = "OMITIDO";
    public static final String NO_APLICA = "NO_APLICA";

    public record PasoVista(String paso, String estado, boolean automatico, Long valor, Long meta, String nota,
                            UUID operadorId, OffsetDateTime fecha) {}

    public record Checklist(String estado, int resueltos, int aplicables, int porcentaje, UUID responsableId,
                            OffsetDateTime completadaEn, boolean datosDisponibles, List<PasoVista> pasos) {}

    private final ImplementacionRepositorio implementaciones;
    private final PasoRepositorio pasos;
    private final EmpresaRepositorio empresas;
    private final EmpresaModuloRepositorio contrataciones;
    private final RecursosEmpresa recursos;
    private final HistorialEmpresas historial;
    private final CuentasApi cuentas;
    private final TransactionTemplate txControl;

    ImplementacionEmpresas(ImplementacionRepositorio implementaciones, PasoRepositorio pasos,
                           EmpresaRepositorio empresas, EmpresaModuloRepositorio contrataciones,
                           RecursosEmpresa recursos, HistorialEmpresas historial, CuentasApi cuentas,
                           @org.springframework.beans.factory.annotation.Qualifier(
                                   pe.gestion.compartido.persistencia.ConfiguracionPersistencia.TX_CONTROL)
                           org.springframework.transaction.PlatformTransactionManager txControl) {
        this.implementaciones = implementaciones;
        this.pasos = pasos;
        this.empresas = empresas;
        this.contrataciones = contrataciones;
        this.recursos = recursos;
        this.historial = historial;
        this.cuentas = cuentas;
        this.txControl = new TransactionTemplate(txControl);
    }

    private Set<String> contratados(UUID empresaId) {
        LocalDate hoy = Fechas.hoy();
        return contrataciones.findByEmpresaId(empresaId).stream()
                .filter(m -> !m.getInicio().isAfter(hoy) && (m.getFin() == null || !m.getFin().isBefore(hoy)))
                .map(EmpresaModulo::getModulo).collect(Collectors.toSet());
    }

    private Implementacion implementacion(UUID empresaId) {
        if (!empresas.existsById(empresaId)) {
            throw ErrorNegocio.noEncontrado("Empresa no encontrada");
        }
        return implementaciones.findById(empresaId).orElseGet(() -> implementaciones.save(new Implementacion(empresaId)));
    }

    /** Calcula el checklist con los datos de la empresa (si se pudieron contar) y guarda el avance. */
    public Checklist consultar(UUID empresaId) {
        return consultar(empresaId, recursos.contar(empresaId));
    }

    public Checklist consultar(UUID empresaId, Optional<Map<String, Long>> conteo) {
        return txControl.execute(tx -> calcular(empresaId, conteo));
    }

    private Checklist calcular(UUID empresaId, Optional<Map<String, Long>> conteo) {
        Implementacion impl = implementacion(empresaId);
        Set<String> modulos = contratados(empresaId);
        Map<String, ImplementacionPaso> manuales = new HashMap<>();
        pasos.findByEmpresaId(empresaId).forEach(p -> manuales.put(p.getPaso(), p));

        List<PasoVista> lista = new ArrayList<>();
        int resueltos = 0;
        int aplicables = 0;
        for (Map.Entry<String, Definicion> e : PASOS.entrySet()) {
            String paso = e.getKey();
            Definicion d = e.getValue();
            boolean automatico = d.recurso() != null;
            ImplementacionPaso manual = manuales.get(paso);
            Long valor = automatico ? conteo.map(c -> c.getOrDefault(d.recurso(), 0L)).orElse(null) : null;
            String estado;
            if (d.modulo() != null && !modulos.contains(d.modulo())) {
                estado = NO_APLICA;
            } else if (manual != null) {
                estado = manual.getEstado();
            } else if (automatico && valor != null && valor >= d.meta()) {
                estado = COMPLETO;
            } else {
                estado = PENDIENTE;
            }
            if (!NO_APLICA.equals(estado)) {
                aplicables++;
                if (!PENDIENTE.equals(estado)) resueltos++;
            }
            lista.add(new PasoVista(paso, estado, automatico, valor, automatico ? d.meta() : null,
                    manual == null ? null : manual.getNota(), manual == null ? null : manual.getOperadorId(),
                    manual == null ? null : manual.getFecha()));
        }
        // Solo se guarda el avance cuando se pudieron leer los datos de la empresa.
        if (conteo.isPresent() && impl.avance(resueltos, aplicables)) {
            historial.registrar(empresaId, HistorialEmpresas.IMPLEMENTACION,
                    HistorialEmpresas.detalle("estado", Implementacion.COMPLETA));
        }
        return new Checklist(impl.getEstado(), resueltos, aplicables, aplicables == 0 ? 0 : resueltos * 100 / aplicables,
                impl.getResponsableId(), impl.getCompletadaEn(), conteo.isPresent(), lista);
    }

    /** Marca un paso: COMPLETO (solo CAPACITACION), OMITIDO con motivo o PENDIENTE para deshacer. */
    public Checklist marcar(UUID empresaId, String paso, String estado, String nota) {
        if (!PASOS.containsKey(paso)) {
            throw ErrorNegocio.validacion("paso", "Paso no válido: " + paso);
        }
        if (!COMPLETO.equals(estado) && !OMITIDO.equals(estado) && !PENDIENTE.equals(estado)) {
            throw ErrorNegocio.validacion("estado", "El estado debe ser COMPLETO, OMITIDO o PENDIENTE");
        }
        if (COMPLETO.equals(estado) && PASOS.get(paso).recurso() != null) {
            throw ErrorNegocio.validacion("estado", "El paso " + paso + " se completa solo con los datos de la empresa");
        }
        if (OMITIDO.equals(estado) && (nota == null || nota.isBlank())) {
            throw ErrorNegocio.validacion("nota", "Indique el motivo para omitir el paso");
        }
        if (nota != null && nota.length() > 500) {
            throw ErrorNegocio.validacion("nota", "La nota admite hasta 500 caracteres");
        }
        txControl.executeWithoutResult(tx -> {
            implementacion(empresaId);
            ImplementacionPaso.Clave clave = new ImplementacionPaso.Clave(empresaId, paso);
            if (PENDIENTE.equals(estado)) {
                pasos.deleteById(clave);
            } else {
                ImplementacionPaso p = pasos.findById(clave).orElseGet(() -> new ImplementacionPaso(empresaId, paso));
                p.resolver(estado, nota == null ? null : nota.trim(), UsuarioActual.id().orElse(null));
                pasos.save(p);
            }
            historial.registrar(empresaId, HistorialEmpresas.IMPLEMENTACION,
                    HistorialEmpresas.detalle("paso", paso, "estado", estado, "nota", nota));
        });
        return consultar(empresaId);
    }

    @TransaccionControl
    public void responsable(UUID empresaId, UUID operadorId) {
        if (operadorId != null && cuentas.buscarOperador(operadorId).filter(CuentasApi.Operador::activo).isEmpty()) {
            throw ErrorNegocio.validacion("operadorId", "El responsable debe ser un operador activo");
        }
        implementacion(empresaId).setResponsableId(operadorId);
        historial.registrar(empresaId, HistorialEmpresas.IMPLEMENTACION,
                HistorialEmpresas.detalle("responsable", operadorId));
    }

    /** Recalcula el avance de las empresas activas en curso (proceso nocturno). */
    public void recalcularEnCurso() {
        List<UUID> ids = txControl.execute(tx -> implementaciones.enCursoActivas());
        for (UUID id : ids) {
            consultar(id);
        }
    }
}
