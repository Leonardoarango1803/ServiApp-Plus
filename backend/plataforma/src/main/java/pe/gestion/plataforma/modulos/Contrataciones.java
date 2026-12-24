package pe.gestion.plataforma.modulos;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Modulo;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.ModuloRepositorio;

/** Contratación de módulos por empresa en la base de control. */
@Service
public class Contrataciones {

    public record ContratacionVista(String modulo, String origen, LocalDate inicio, LocalDate fin, boolean vigente) {
        static ContratacionVista de(EmpresaModulo m) {
            return new ContratacionVista(m.getModulo(), m.getOrigen(), m.getInicio(), m.getFin(), m.vigente(Fechas.hoy()));
        }
    }

    private final EmpresaRepositorio empresas;
    private final ModuloRepositorio modulos;
    private final EmpresaModuloRepositorio contrataciones;
    private final ApplicationEventPublisher eventos;
    private final HistorialEmpresas historial;

    Contrataciones(EmpresaRepositorio empresas, ModuloRepositorio modulos, EmpresaModuloRepositorio contrataciones,
                   ApplicationEventPublisher eventos, HistorialEmpresas historial) {
        this.empresas = empresas;
        this.modulos = modulos;
        this.contrataciones = contrataciones;
        this.eventos = eventos;
        this.historial = historial;
    }

    private void validarEmpresa(UUID empresaId) {
        if (!empresas.existsById(empresaId)) {
            throw ErrorNegocio.noEncontrado("Empresa no encontrada");
        }
    }

    @TransaccionControl(readOnly = true)
    public List<ContratacionVista> listar(UUID empresaId) {
        validarEmpresa(empresaId);
        return contrataciones.findByEmpresaId(empresaId).stream().map(ContratacionVista::de).toList();
    }

    @TransaccionControl
    public ContratacionVista contratar(UUID empresaId, String codigo, LocalDate inicio, LocalDate fin) {
        validarEmpresa(empresaId);
        Modulo modulo = modulos.findById(codigo)
                .orElseThrow(() -> ErrorNegocio.validacion("modulo", "Módulo inexistente: " + codigo));
        if (contrataciones.existsById(new EmpresaModulo.Clave(empresaId, codigo))) {
            throw ErrorNegocio.conflicto("La empresa ya tiene contratado el módulo " + codigo);
        }
        Set<String> actuales = contrataciones.findByEmpresaId(empresaId).stream()
                .map(EmpresaModulo::getModulo).collect(Collectors.toSet());
        List<String> faltantes = modulo.getDependencias().stream().filter(d -> !actuales.contains(d)).sorted().toList();
        if (!faltantes.isEmpty()) {
            throw ErrorNegocio.regla("DEPENDENCIA_FALTANTE",
                    "El módulo " + codigo + " requiere contratar primero: " + String.join(", ", faltantes))
                    .con("faltantes", faltantes);
        }
        validarFechas(inicio, fin);
        EmpresaModulo m = contrataciones.save(new EmpresaModulo(empresaId, codigo, EmpresaModulo.ORIGEN_ADICIONAL,
                inicio == null ? Fechas.hoy() : inicio, fin));
        historial.registrar(empresaId, HistorialEmpresas.MODULO, HistorialEmpresas.detalle(
                "accion", "CONTRATACION", "modulo", codigo, "inicio", m.getInicio(), "fin", fin));
        eventos.publishEvent(new ContratacionCambiada(empresaId));
        return ContratacionVista.de(m);
    }

    @TransaccionControl
    public ContratacionVista cambiarVigencia(UUID empresaId, String codigo, LocalDate inicio, LocalDate fin) {
        EmpresaModulo m = contrataciones.findById(new EmpresaModulo.Clave(empresaId, codigo))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El módulo no está contratado"));
        validarFechas(inicio == null ? m.getInicio() : inicio, fin);
        if (inicio != null) m.setInicio(inicio);
        m.setFin(fin);
        historial.registrar(empresaId, HistorialEmpresas.MODULO, HistorialEmpresas.detalle(
                "accion", "VIGENCIA", "modulo", codigo, "inicio", m.getInicio(), "fin", fin));
        eventos.publishEvent(new ContratacionCambiada(empresaId));
        return ContratacionVista.de(m);
    }

    @TransaccionControl
    public void retirar(UUID empresaId, String codigo) {
        EmpresaModulo m = contrataciones.findById(new EmpresaModulo.Clave(empresaId, codigo))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El módulo no está contratado"));
        if (modulos.findById(codigo).map(Modulo::isBase).orElse(false)) {
            throw ErrorNegocio.conflicto("El módulo base " + codigo + " no se puede retirar");
        }
        Set<String> actuales = contrataciones.findByEmpresaId(empresaId).stream()
                .map(EmpresaModulo::getModulo).collect(Collectors.toSet());
        List<String> dependientes = modulos.findAllById(actuales).stream()
                .filter(x -> x.getDependencias().contains(codigo)).map(Modulo::getCodigo).sorted().toList();
        if (!dependientes.isEmpty()) {
            throw ErrorNegocio.conflicto("Otros módulos contratados dependen de " + codigo)
                    .con("dependientes", dependientes);
        }
        contrataciones.delete(m);
        historial.registrar(empresaId, HistorialEmpresas.MODULO, HistorialEmpresas.detalle(
                "accion", "RETIRO", "modulo", codigo));
        eventos.publishEvent(new ContratacionCambiada(empresaId));
    }

    private static void validarFechas(LocalDate inicio, LocalDate fin) {
        if (inicio != null && fin != null && fin.isBefore(inicio)) {
            throw ErrorNegocio.validacion("fin", "La fecha de fin no puede ser anterior al inicio");
        }
    }
}
