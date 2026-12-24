package pe.gestion.facturacion.servicio;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.facturacion.datos.CuentaFacturacion;
import pe.gestion.facturacion.datos.RepositoriosConfiguracionFacturacion.CuentaFacturacionRepositorio;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;
import pe.gestion.facturacion.proveedores.RegistroProveedores;
import pe.gestion.facturacion.proveedores.RegistroProveedores.Disponible;

/**
 * Cuentas del proveedor de facturación de la empresa ({@code FACTURACION:CONFIGURAR}): conexión con credenciales
 * cifradas, verificación, activación (producción solo con una verificación previa en prueba del mismo proveedor y el
 * RUC verificado), reemplazo de credenciales, desactivación y eliminación. Ninguna vista devuelve una credencial
 * completa: solo "••••" y sus últimos 4 caracteres. Sin la clave de cifrado responde 503
 * {@code FACTURACION_NO_CONFIGURADA}.
 */
@Service
public class CuentasFacturacionServicio {

    private static final Set<String> MODOS = Set.of(CuentaFacturacion.PRUEBA, CuentaFacturacion.PRODUCCION);

    public record ConexionSolicitud(String proveedor, String modo, Map<String, String> credenciales) {}

    public record CuentaVista(UUID id, String proveedor, String modo, Map<String, String> credenciales,
                              boolean activa, OffsetDateTime verificadaEn, OffsetDateTime pruebaVerificadaEn,
                              String verificacionError, OffsetDateTime creadoEn) {}

    public record ProveedorVista(String codigo, String nombre, List<String> credenciales, List<String> modos,
                                 boolean resumenPorPlataforma) {}

    /**
     * Cuenta con la que se emite o se reintenta un envío: proveedor, modo, si es de prueba (sus comprobantes no tienen
     * validez ante SUNAT) y las credenciales descifradas. Nunca se devuelve por la API ni se registra.
     */
    public record CuentaActiva(UUID id, String proveedor, String modo, boolean prueba,
                               Map<String, String> credenciales) {
        @Override
        public String toString() {
            return "CuentaActiva[id=" + id + ", proveedor=" + proveedor + ", modo=" + modo + "]";
        }
    }

    private final CuentaFacturacionRepositorio cuentas;
    private final RegistroProveedores registro;
    private final CredencialesFacturacion credenciales;
    private final LlamadasProveedor llamadas;
    private final EmpresaActual empresa;
    private final RegistroAuditoria auditoria;

    CuentasFacturacionServicio(CuentaFacturacionRepositorio cuentas, RegistroProveedores registro,
                               CredencialesFacturacion credenciales, LlamadasProveedor llamadas, EmpresaActual empresa,
                               RegistroAuditoria auditoria) {
        this.cuentas = cuentas;
        this.registro = registro;
        this.credenciales = credenciales;
        this.llamadas = llamadas;
        this.empresa = empresa;
        this.auditoria = auditoria;
    }

    /** Proveedores activos del catálogo con implementación, con las credenciales que piden. */
    public List<ProveedorVista> proveedores() {
        credenciales.exigir();
        return registro.disponibles().stream().map(d -> new ProveedorVista(d.catalogo().codigo(),
                d.catalogo().nombre(), d.implementacion().credenciales(), d.catalogo().modos(),
                d.catalogo().resumenPorPlataforma())).toList();
    }

    @Transactional(readOnly = true)
    public List<CuentaVista> listar() {
        credenciales.exigir();
        return cuentas.findByEliminadaFalseOrderByCreadoEnAsc().stream().map(CuentasFacturacionServicio::vista)
                .toList();
    }

    @Transactional(readOnly = true)
    public CuentaVista obtener(UUID id) {
        credenciales.exigir();
        return vista(cuentas.findById(id).filter(c -> !c.eliminada).orElseThrow(() -> noEncontrada(id)));
    }

    /** Conecta una cuenta con un proveedor disponible; queda inactiva hasta verificarla y activarla. */
    @Transactional
    public CuentaVista conectar(ConexionSolicitud s) {
        credenciales.exigir();
        if (s == null || s.proveedor() == null || s.proveedor().isBlank()) {
            throw ErrorNegocio.validacion("proveedor", "Indique el proveedor de facturación");
        }
        if (s.modo() == null || !MODOS.contains(s.modo())) {
            throw ErrorNegocio.validacion("modo", "El modo es PRUEBA o PRODUCCION");
        }
        Disponible d = registro.disponibleRequerido(s.proveedor().trim());
        if (!d.catalogo().admite(s.modo())) {
            throw ErrorNegocio.regla("MODO_NO_DISPONIBLE",
                    "El proveedor " + d.catalogo().codigo() + " no admite el modo " + s.modo());
        }
        Map<String, String> valores = valores(d.implementacion(), s.credenciales());
        CuentaFacturacion c = new CuentaFacturacion();
        c.proveedor = d.catalogo().codigo();
        c.modo = s.modo();
        guardarCredenciales(c, valores);
        c.creadoPor = UsuarioActual.id().orElse(null);
        c.modificadoEn = c.creadoEn;
        cuentas.save(c);
        Cambios cambios = Cambios.nuevos();
        valores.keySet().forEach(nombre -> cambios.secreto("credenciales." + nombre, true));
        auditar("FACTURACION.CUENTA_CONECTADA", c, cambios);
        return vista(c);
    }

    /** Reemplaza las credenciales con sus valores completos; se verifican con el proveedor antes de guardarlas. */
    @Transactional
    public CuentaVista reemplazarCredenciales(UUID id, Map<String, String> nuevas) {
        credenciales.exigir();
        CuentaFacturacion c = paraActualizar(id);
        ProveedorFacturacion impl = implementacion(c.proveedor);
        Map<String, String> valores = valores(impl, nuevas);
        verificarConProveedor(impl, valores, c.modo);
        Cambios cambios = credencialesCambiadas(c, valores);
        guardarCredenciales(c, valores);
        marcarVerificada(c);
        auditar("FACTURACION.CREDENCIALES_REEMPLAZADAS", c, cambios);
        return vista(cuentas.save(c));
    }

    /** Verifica las credenciales con el proveedor. Si las rechaza, guarda el motivo y responde 422. */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CuentaVista verificar(UUID id) {
        credenciales.exigir();
        CuentaFacturacion c = paraActualizar(id);
        verificarGuardando(c);
        return vista(cuentas.save(c));
    }

    /**
     * Activa o desactiva la cuenta. Activar exige un proveedor disponible, ninguna otra cuenta activa en el mismo modo
     * y, en producción, una verificación previa en prueba del mismo proveedor y el RUC verificado; luego verifica las
     * credenciales. Desactivar impide emitir con ella, pero lo pendiente se sigue enviando.
     */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CuentaVista cambiarEstado(UUID id, boolean activa) {
        credenciales.exigir();
        CuentaFacturacion c = paraActualizar(id);
        if (!activa) {
            if (c.activa) {
                c.activa = false;
                c.modificadoEn = OffsetDateTime.now();
                auditar("FACTURACION.CUENTA_DESACTIVADA", c, Cambios.nuevos().de("activa", true, false));
            }
            return vista(cuentas.save(c));
        }
        if (c.activa) {
            return vista(c);
        }
        registro.disponibleRequerido(c.proveedor);
        if (CuentaFacturacion.PRODUCCION.equals(c.modo)) {
            if (!cuentas.existsByProveedorAndPruebaVerificadaEnIsNotNull(c.proveedor)) {
                throw ErrorNegocio.regla("PRUEBA_PENDIENTE", "Antes de emitir en producción verifique una cuenta de "
                        + "prueba del proveedor " + c.proveedor);
            }
            if (!empresa.datos().rucVerificado()) {
                throw ErrorNegocio.regla("RUC_NO_VERIFICADO",
                        "El RUC de la empresa no está verificado: no puede emitir comprobantes en producción");
            }
        }
        cuentas.findByModoAndActivaTrue(c.modo).ifPresent(otra -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CUENTA_ACTIVA_EXISTENTE",
                    "Ya hay una cuenta activa en modo " + c.modo + ": desactívela primero").con("cuentaId", otra.id);
        });
        verificarGuardando(c);
        c.activa = true;
        auditar("FACTURACION.CUENTA_ACTIVADA", c, Cambios.nuevos().de("activa", false, true));
        return vista(cuentas.save(c));
    }

    /**
     * Borra las credenciales y retira la cuenta. Prohibido mientras tenga comprobantes, resúmenes o bajas sin estado
     * final (409 {@code COMPROBANTES_EN_CURSO}).
     */
    @Transactional
    public void eliminar(UUID id) {
        credenciales.exigir();
        CuentaFacturacion c = paraActualizar(id);
        if (cuentas.enCurso(c.id) > 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "COMPROBANTES_EN_CURSO", "La cuenta tiene comprobantes, "
                    + "resúmenes o bajas sin estado final: espere a que terminen o desactívela");
        }
        Cambios cambios = Cambios.nuevos().de("activa", c.activa, false).secreto("credenciales", c.credenciales != null);
        c.credenciales = null;
        c.mascara = new LinkedHashMap<>();
        c.activa = false;
        c.eliminada = true;
        c.modificadoEn = OffsetDateTime.now();
        cuentas.save(c);
        auditar("FACTURACION.CUENTA_ELIMINADA", c, cambios);
    }

    // ---------- Para la emisión y el envío ----------

    /**
     * La cuenta con la que se emite: la activa de producción o, si no hay, la activa de prueba (sus comprobantes
     * quedan marcados como de prueba); solo con un proveedor disponible. Vacío sin cuenta usable o sin la clave de
     * cifrado.
     */
    @Transactional(readOnly = true)
    public Optional<CuentaActiva> cuentaParaEmitir() {
        if (!credenciales.configurado()) {
            return Optional.empty();
        }
        for (String modo : List.of(CuentaFacturacion.PRODUCCION, CuentaFacturacion.PRUEBA)) {
            Optional<CuentaFacturacion> c = cuentas.findByModoAndActivaTrue(modo)
                    .filter(x -> registro.disponible(x.proveedor).isPresent());
            if (c.isPresent()) {
                return Optional.of(activa(c.get()));
            }
        }
        return Optional.empty();
    }

    /**
     * Una cuenta con sus credenciales descifradas, activa o no, para reintentar o consultar un envío hecho con ella.
     * Vacío si no existe, se eliminó o falta la clave de cifrado.
     */
    @Transactional(readOnly = true)
    public Optional<CuentaActiva> cuenta(UUID id) {
        if (id == null || !credenciales.configurado()) {
            return Optional.empty();
        }
        return cuentas.findById(id).filter(c -> !c.eliminada && c.credenciales != null).map(this::activa);
    }

    // ---------- Internos ----------

    private CuentaActiva activa(CuentaFacturacion c) {
        return new CuentaActiva(c.id, c.proveedor, c.modo, CuentaFacturacion.PRUEBA.equals(c.modo),
                Map.copyOf(credenciales.descifrar(c.credenciales)));
    }

    private ProveedorFacturacion implementacion(String codigo) {
        return registro.paraConsultar(codigo).orElseThrow(() -> ErrorNegocio.regla("PROVEEDOR_NO_DISPONIBLE",
                "El proveedor de facturación " + codigo + " no está disponible"));
    }

    private void verificarGuardando(CuentaFacturacion c) {
        Map<String, String> valores = credenciales.descifrar(c.credenciales);
        try {
            verificarConProveedor(implementacion(c.proveedor), valores, c.modo);
        } catch (ErrorNegocio e) {
            if ("CREDENCIALES_INVALIDAS".equals(e.codigo())) {
                c.verificacionError = e.getMessage();
                c.modificadoEn = OffsetDateTime.now();
                cuentas.save(c);
            }
            throw e;
        }
        marcarVerificada(c);
    }

    /**
     * Verifica con el proveedor: un rechazo da 422 {@code CREDENCIALES_INVALIDAS} y un fallo de comunicación 503
     * {@code PROVEEDOR_NO_DISPONIBLE}, siempre con el mensaje del proveedor sin las credenciales.
     */
    private void verificarConProveedor(ProveedorFacturacion impl, Map<String, String> valores, String modo) {
        try {
            llamadas.ejecutar(() -> impl.verificarCredenciales(valores, modo));
        } catch (CredencialesRechazadas e) {
            throw ErrorNegocio.regla("CREDENCIALES_INVALIDAS", mensaje(e.getMessage(), valores,
                    "El proveedor rechazó las credenciales"));
        } catch (ProveedorNoDisponible e) {
            throw ErrorNegocio.noDisponible("PROVEEDOR_NO_DISPONIBLE", "El proveedor de facturación no está "
                    + "disponible: " + mensaje(e.getMessage(), valores, "sin respuesta"));
        }
    }

    private static String mensaje(String texto, Map<String, String> valores, String defecto) {
        String limpio = CredencialesFacturacion.limpiar(texto, valores);
        if (limpio == null || limpio.isBlank()) {
            return defecto;
        }
        return limpio.length() <= 300 ? limpio : limpio.substring(0, 300);
    }

    private void marcarVerificada(CuentaFacturacion c) {
        OffsetDateTime ahora = OffsetDateTime.now();
        c.verificadaEn = ahora;
        c.verificacionError = null;
        c.modificadoEn = ahora;
        if (CuentaFacturacion.PRUEBA.equals(c.modo)) {
            c.pruebaVerificadaEn = ahora;
        }
    }

    private void guardarCredenciales(CuentaFacturacion c, Map<String, String> valores) {
        c.credenciales = credenciales.cifrar(valores);
        c.mascara = new LinkedHashMap<>(CredencialesFacturacion.mascara(valores));
    }

    /** Las credenciales que pide el proveedor, todas con su valor completo (400 si falta alguna). */
    private static Map<String, String> valores(ProveedorFacturacion impl, Map<String, String> dadas) {
        Map<String, String> v = new LinkedHashMap<>();
        for (String nombre : impl.credenciales()) {
            String valor = dadas == null ? null : dadas.get(nombre);
            if (valor == null || valor.isBlank()) {
                throw ErrorNegocio.validacion("credenciales", "Falta la credencial " + nombre + " con su valor completo");
            }
            v.put(nombre, valor.trim());
        }
        return v;
    }

    /** Credenciales que cambian, como campos secretos sin valores; si las guardadas no se leen, todas cambian. */
    private Cambios credencialesCambiadas(CuentaFacturacion c, Map<String, String> nuevas) {
        Map<String, String> anteriores;
        try {
            anteriores = c.credenciales == null ? Map.of() : credenciales.descifrar(c.credenciales);
        } catch (RuntimeException e) {
            anteriores = Map.of();
        }
        Cambios cambios = Cambios.nuevos();
        for (Map.Entry<String, String> x : nuevas.entrySet()) {
            cambios.secreto("credenciales." + x.getKey(), !Objects.equals(anteriores.get(x.getKey()), x.getValue()));
        }
        return cambios;
    }

    /**
     * Acción de auditoría de la cuenta, sin sede (la cuenta es de toda la empresa). Nunca lleva credenciales ni su
     * máscara: solo figuran como cambiadas con {@link Cambios#secreto}.
     */
    private void auditar(String codigo, CuentaFacturacion c, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.FACTURACION, codigo, "CUENTA_FACTURACION", c.id)
                .cambios(cambios)
                .detalle("proveedor", c.proveedor)
                .detalle("modo", c.modo));
    }

    private CuentaFacturacion paraActualizar(UUID id) {
        return cuentas.paraActualizar(id).filter(c -> !c.eliminada).orElseThrow(() -> noEncontrada(id));
    }

    private static ErrorNegocio noEncontrada(UUID id) {
        return ErrorNegocio.noEncontrado("No existe la cuenta de facturación " + id);
    }

    private static CuentaVista vista(CuentaFacturacion c) {
        return new CuentaVista(c.id, c.proveedor, c.modo, Map.copyOf(c.mascara), c.activa, c.verificadaEn,
                c.pruebaVerificadaEn, c.verificacionError, c.creadoEn);
    }
}
