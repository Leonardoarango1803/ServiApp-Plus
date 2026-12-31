package pe.gestion.plataforma.marca;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.datos.MarcaEmpresa;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.MarcaEmpresaRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/**
 * Marca con que cada empresa ve la aplicación. Con un plan pagado es la suya; con uno de prueba, la del producto. La
 * configuran los operadores. Se guarda en la base de la empresa, junto a sus archivos, para que una restauración
 * devuelva la fila y el logo del mismo respaldo.
 */
@Service
public class MarcaEmpresas {

    /** Nombre que se muestra en el plan de prueba. */
    public static final String PRODUCTO = "ServiApp Plus";

    private static final Logger log = LoggerFactory.getLogger(MarcaEmpresas.class);
    private static final int MAX_NOMBRE = 60;
    private static final long MAX_LOGO = 1024L * 1024;
    private static final String CARPETA = "marca";

    /** Lo que muestra la aplicación; {@code logo} es la huella del logo, o nulo si no hay. */
    public record MarcaVisible(String nombre, boolean propia, String logo, boolean mostrarPie) {}

    /** Con qué reconoce una persona a una de sus empresas; {@code logo} es la huella del logo, o nulo si no hay. */
    public record MarcaPropia(String nombre, String logo) {}

    /** Lo guardado, se muestre o no: con {@code planDePrueba} la empresa ve la marca del producto. */
    public record MarcaGuardada(String nombreComercial, String razonSocial, String logo, boolean planDePrueba) {}

    public record Logo(String tipo, String sha256, byte[] contenido) {}

    private final CuentasApi cuentas;
    private final MarcaEmpresaRepositorio marcas;
    private final EmpresaRepositorio empresas;
    private final Suscripciones suscripciones;
    private final EstadoEmpresas estados;
    private final HistorialEmpresas historial;
    private final AlmacenArchivos archivos;
    private final TransactionTemplate txEmpresa;

    MarcaEmpresas(CuentasApi cuentas, MarcaEmpresaRepositorio marcas, EmpresaRepositorio empresas, Suscripciones suscripciones,
                  EstadoEmpresas estados, HistorialEmpresas historial, AlmacenArchivos archivos,
                  PlatformTransactionManager transactionManager) {
        this.cuentas = cuentas;
        this.marcas = marcas;
        this.empresas = empresas;
        this.suscripciones = suscripciones;
        this.estados = estados;
        this.historial = historial;
        this.archivos = archivos;
        this.txEmpresa = new TransactionTemplate(transactionManager);
        this.txEmpresa.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---- Empresa del contexto ----

    public MarcaVisible visible() {
        Empresa e = empresa(ContextoEmpresa.requerida());
        if (suscripciones.esPrueba(e.getPlanId())) {
            return new MarcaVisible(PRODUCTO, false, null, true);
        }
        MarcaEmpresa m = leer(e.getId());
        return new MarcaVisible(m.getNombreComercial() == null ? e.getRazonSocial() : m.getNombreComercial(), true,
                m.getLogoSha256(), false);
    }

    public Logo logoVisible() {
        Empresa e = empresa(ContextoEmpresa.requerida());
        if (suscripciones.esPrueba(e.getPlanId())) {
            throw sinLogo();
        }
        return logo(leer(e.getId()));
    }

    // ---- Empresas de la persona, haya elegido una o no ----

    /** Con un plan de prueba va la razón social: el nombre del producto no serviría para distinguir empresas. */
    public MarcaPropia propia(UUID empresaId) {
        exigirPropia(empresaId);
        Empresa e = conBaseDisponible(empresaId);
        if (suscripciones.esPrueba(e.getPlanId())) {
            return new MarcaPropia(e.getRazonSocial(), null);
        }
        MarcaEmpresa m = leerPropia(empresaId);
        return new MarcaPropia(m.getNombreComercial() == null ? e.getRazonSocial() : m.getNombreComercial(),
                m.getLogoSha256());
    }

    public Logo logoPropio(UUID empresaId) {
        exigirPropia(empresaId);
        Empresa e = conBaseDisponible(empresaId);
        if (suscripciones.esPrueba(e.getPlanId())) {
            throw sinLogo();
        }
        return logo(leerPropia(empresaId));
    }

    /** Una base que falla sin que la plataforma lo haya anotado todavía responde igual que una no disponible. */
    private MarcaEmpresa leerPropia(UUID empresaId) {
        try {
            return leer(empresaId);
        } catch (RuntimeException ex) {
            if (EsperaBloqueos.sinConexionLibre(ex)) {
                throw ex;
            }
            log.warn("No se pudo leer la marca de la empresa {}", empresaId, ex);
            throw noDisponible();
        }
    }

    /**
     * La empresa viene en la dirección: la persona debe estar activa en ella ahora, diga lo que diga su token. Un
     * acceso de soporte no la hace suya.
     */
    private void exigirPropia(UUID empresaId) {
        boolean suya = UsuarioActual.accesoSoporte().isEmpty() && UsuarioActual.id()
                .flatMap(u -> cuentas.membresia(u, empresaId)).orElse(false);
        if (!suya) {
            throw ErrorNegocio.noEncontrado("Empresa no encontrada");
        }
    }

    // ---- Operadores ----

    public MarcaGuardada consultar(UUID empresaId) {
        Empresa e = conBaseDisponible(empresaId);
        return guardada(e, leer(empresaId));
    }

    public Logo logo(UUID empresaId) {
        conBaseDisponible(empresaId);
        return logo(leer(empresaId));
    }

    public MarcaGuardada cambiarNombre(UUID empresaId, String nombreComercial) {
        Empresa e = conPlanPagado(empresaId);
        String nombre = nombreComercial == null ? null : nombreValido(nombreComercial);
        String[] anterior = new String[1];
        MarcaEmpresa m = enEmpresa(empresaId, () -> {
            MarcaEmpresa actual = marcas.paraCambiar();
            anterior[0] = actual.getNombreComercial();
            actual.setNombreComercial(nombre);
            return marcas.saveAndFlush(actual);
        });
        if (!Objects.equals(anterior[0], nombre)) {
            registrar(empresaId, HistorialEmpresas.detalle("cambio", nombre == null ? "NOMBRE_QUITADO" : "NOMBRE",
                    "anterior", anterior[0], "nuevo", nombre));
        }
        return guardada(e, m);
    }

    public MarcaGuardada cambiarLogo(UUID empresaId, byte[] contenido) {
        Empresa e = conPlanPagado(empresaId);
        Imagenes.Imagen img = Imagenes.validar(contenido, MAX_LOGO, 64, 2000, "archivo");
        String ruta = archivos.guardar(empresaId, CARPETA, img.extension(), img.contenido());
        String[] anterior = new String[1];
        MarcaEmpresa m;
        try {
            m = enEmpresa(empresaId, () -> {
                MarcaEmpresa actual = marcas.paraCambiar();
                anterior[0] = actual.getLogoRuta();
                actual.setLogo(ruta, img.tipo(), img.sha256());
                return marcas.saveAndFlush(actual);
            });
        } catch (RuntimeException ex) {
            borrar(ruta);
            throw ex;
        }
        borrar(anterior[0]);
        registrar(empresaId, HistorialEmpresas.detalle("cambio", "LOGO", "logo", img.sha256()));
        return guardada(e, m);
    }

    /** Se permite con cualquier plan: quitar un logo nunca muestra una marca que el plan no incluye. */
    public MarcaGuardada quitarLogo(UUID empresaId) {
        Empresa e = conBaseDisponible(empresaId);
        String[] anterior = new String[1];
        MarcaEmpresa m = enEmpresa(empresaId, () -> {
            MarcaEmpresa actual = marcas.paraCambiar();
            anterior[0] = actual.getLogoRuta();
            actual.setLogo(null, null, null);
            return marcas.saveAndFlush(actual);
        });
        if (anterior[0] != null) {
            borrar(anterior[0]);
            registrar(empresaId, HistorialEmpresas.detalle("cambio", "LOGO_QUITADO"));
        }
        return guardada(e, m);
    }

    // ---- Apoyo ----

    private static String nombreValido(String nombre) {
        String n = nombre.strip();
        if (n.isEmpty() || n.codePointCount(0, n.length()) > MAX_NOMBRE) {
            throw ErrorNegocio.validacion("nombreComercial", "El nombre comercial debe tener de 1 a " + MAX_NOMBRE
                    + " caracteres");
        }
        if (n.chars().anyMatch(Character::isISOControl)) {
            throw ErrorNegocio.validacion("nombreComercial", "El nombre comercial tiene caracteres no permitidos");
        }
        return n;
    }

    private Empresa empresa(UUID id) {
        return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
    }

    /** La empresa, leída de la base de control sin caché: un mantenimiento recién empezado cuenta de inmediato. */
    private Empresa conBaseDisponible(UUID id) {
        estados.invalidar(id);
        Empresa e = empresa(id);
        if (e.isEnMantenimiento()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_EN_MANTENIMIENTO",
                    "La empresa está en mantenimiento: intente de nuevo cuando termine");
        }
        if (!estados.de(id).map(v -> v.operable() && !v.noDisponible()).orElse(false)) {
            throw noDisponible();
        }
        return e;
    }

    private static ErrorNegocio noDisponible() {
        return new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_NO_DISPONIBLE",
                "La base de datos de la empresa no está disponible");
    }

    private Empresa conPlanPagado(UUID id) {
        Empresa e = conBaseDisponible(id);
        if (suscripciones.esPrueba(e.getPlanId())) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PLAN_SIN_MARCA",
                    "El plan de prueba usa la marca de " + PRODUCTO + ": la empresa necesita un plan pagado");
        }
        return e;
    }

    private MarcaEmpresa leer(UUID empresaId) {
        return enEmpresa(empresaId, () -> marcas.findById(MarcaEmpresa.ID).orElseThrow());
    }

    private <T> T enEmpresa(UUID empresaId, Supplier<T> accion) {
        return ContextoEmpresa.ejecutarComo(empresaId, () -> txEmpresa.execute(s -> accion.get()));
    }

    private MarcaGuardada guardada(Empresa e, MarcaEmpresa m) {
        return new MarcaGuardada(m.getNombreComercial(), e.getRazonSocial(), m.getLogoSha256(),
                suscripciones.esPrueba(e.getPlanId()));
    }

    private Logo logo(MarcaEmpresa m) {
        if (m.getLogoRuta() == null) {
            throw sinLogo();
        }
        return archivos.abrir(m.getLogoRuta()).map(c -> new Logo(m.getLogoTipo(), m.getLogoSha256(), c))
                .orElseThrow(MarcaEmpresas::sinLogo);
    }

    private static ErrorNegocio sinLogo() {
        return ErrorNegocio.noEncontrado("La empresa no tiene logo");
    }

    /** El cambio ya se guardó: un archivo que no se pudo borrar solo ocupa espacio. */
    private void borrar(String ruta) {
        if (ruta == null) return;
        try {
            archivos.eliminar(ruta);
        } catch (RuntimeException ex) {
            log.warn("No se pudo borrar el logo {}: {}", ruta, ex.getMessage());
        }
    }

    /** El historial está en la base de control: si falla, el cambio de marca ya guardado se conserva. */
    private void registrar(UUID empresaId, Map<String, Object> detalle) {
        try {
            historial.registrar(empresaId, HistorialEmpresas.MARCA, detalle);
        } catch (RuntimeException ex) {
            log.error("No se pudo registrar en el historial el cambio de marca de la empresa {}", empresaId, ex);
        }
    }
}
