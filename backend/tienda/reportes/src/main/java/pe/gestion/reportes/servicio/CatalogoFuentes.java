package pe.gestion.reportes.servicio;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Las fuentes de reportes publicadas por los módulos, con el acceso de cada usuario. */
@Component
public class CatalogoFuentes {

    private static final Pattern IDENTIFICADOR = Pattern.compile("[a-z_][a-z0-9_]*");
    private static final Pattern CODIGO = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");
    private static final Set<String> TIPOS = Set.of(FuenteReporte.TEXTO, FuenteReporte.ENTERO, FuenteReporte.DECIMAL,
            FuenteReporte.DINERO, FuenteReporte.FECHA, FuenteReporte.BOOLEANO);

    private final Map<String, FuenteReporte> fuentes;
    private final AccesoModulo modulos;

    CatalogoFuentes(ObjectProvider<FuenteReporte> fuentes, AccesoModulo modulos) {
        this.fuentes = verificar(fuentes.orderedStream().toList());
        this.modulos = modulos;
    }

    /**
     * Verifica al arrancar que las fuentes estén bien declaradas: códigos únicos, vista y columnas como
     * identificadores simples, tipos conocidos y campo de fecha principal (si hay) de tipo FECHA. Así el SQL nunca recibe otra cosa.
     */
    public static Map<String, FuenteReporte> verificar(List<FuenteReporte> lista) {
        Map<String, FuenteReporte> porCodigo = new LinkedHashMap<>();
        for (FuenteReporte f : lista) {
            if (porCodigo.put(f.codigo(), f) != null) {
                throw new IllegalStateException("Fuente de reportes repetida: " + f.codigo());
            }
            if (!IDENTIFICADOR.matcher(f.vista()).matches()) {
                throw new IllegalStateException("Vista no válida en la fuente " + f.codigo() + ": " + f.vista());
            }
            if (f.columnaSede() != null && !IDENTIFICADOR.matcher(f.columnaSede()).matches()) {
                throw new IllegalStateException("Columna de sede no válida en la fuente " + f.codigo() + ": "
                        + f.columnaSede());
            }
            Set<String> codigos = new HashSet<>();
            for (Campo c : f.campos()) {
                if (!codigos.add(c.codigo()) || !CODIGO.matcher(c.codigo()).matches()) {
                    throw new IllegalStateException("Campo repetido o no válido en " + f.codigo() + ": " + c.codigo());
                }
                if (!IDENTIFICADOR.matcher(c.columna()).matches()) {
                    throw new IllegalStateException("Columna no válida en " + f.codigo() + ": " + c.columna());
                }
                if (!TIPOS.contains(c.tipo())) {
                    throw new IllegalStateException("Tipo no válido en " + f.codigo() + "." + c.codigo());
                }
            }
            Campo fecha = f.campoFecha() == null ? null : f.campo(f.campoFecha());
            if (f.campoFecha() != null && (fecha == null || !FuenteReporte.FECHA.equals(fecha.tipo()))) {
                throw new IllegalStateException("La fuente " + f.codigo() + " no tiene su campo de fecha principal");
            }
        }
        return porCodigo;
    }

    private boolean usable(FuenteReporte f) {
        return modulos.activo(f.modulo()) && UsuarioActual.permisos().contains(f.permiso());
    }

    /** Fuentes que el usuario actual puede usar, por grupo y nombre. */
    public List<FuenteReporte> usables() {
        return fuentes.values().stream().filter(this::usable)
                .sorted(Comparator.comparing(FuenteReporte::grupo).thenComparing(FuenteReporte::nombre)).toList();
    }

    /** Si el usuario actual ve los campos de costo y ganancia. */
    public boolean verCostos() {
        return UsuarioActual.permisos().contains(FuenteReporte.PERMISO_COSTOS);
    }

    public boolean puedeUsar(String codigo) {
        FuenteReporte f = fuentes.get(codigo);
        return f != null && usable(f);
    }

    /** La fuente, si existe (si no, error de validación) y el usuario la puede usar (si no, 403). */
    public FuenteReporte exigir(String codigo) {
        FuenteReporte f = codigo == null ? null : fuentes.get(codigo);
        if (f == null) throw ErrorNegocio.validacion("fuente", "Fuente no encontrada: " + codigo);
        if (!usable(f)) throw new AccessDeniedException("Sin acceso a la fuente " + codigo);
        return f;
    }
}
