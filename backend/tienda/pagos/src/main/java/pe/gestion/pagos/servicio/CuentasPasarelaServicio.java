package pe.gestion.pagos.servicio;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CatalogoPasarelas;
import pe.gestion.compartido.api.CatalogoPasarelas.Pasarela;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.DirectorioPagos;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.pagos.datos.Pagos;
import pe.gestion.pagos.datos.Pagos.CuentaPasarela;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CuentaRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.ReembolsoRepositorio;
import pe.gestion.pagos.pasarelas.PasarelaPago;
import pe.gestion.pagos.pasarelas.PasarelaPago.PasarelaNoDisponible;
import pe.gestion.pagos.pasarelas.RegistroPasarelas;

/**
 * Cuentas de pasarela del negocio ({@code PAGOS_EN_LINEA:CONFIGURAR}): conexión con credenciales cifradas,
 * verificación, activación (producción solo después de verificar en prueba), cambio de ambiente, desactivación y
 * eliminación. Ninguna vista devuelve una credencial completa.
 */
@Service
public class CuentasPasarelaServicio {

    /** Cobros que todavía pueden cambiar: impiden eliminar la cuenta. */
    static final Set<String> SIN_ESTADO_FINAL = Set.of(CobrosEnLinea.CREADO, CobrosEnLinea.PENDIENTE,
            CobrosEnLinea.RECHAZADO, CobrosEnLinea.EN_REVISION);
    private static final Set<String> MODOS = Set.of(Pagos.PRUEBA, Pagos.PRODUCCION);
    static final String RUTA_NOTIFICACIONES = "/api/v1/publico/pagos/notificaciones/";

    public record ConexionSolicitud(String pasarela, String modelo, String modo, Map<String, String> credenciales,
                                    List<String> medios) {}

    public record CuentaVista(UUID id, String pasarela, String modelo, String modo, List<String> medios,
                              Map<String, String> credenciales, boolean activa, OffsetDateTime verificadaEn,
                              OffsetDateTime pruebaVerificadaEn, String verificacionError, String urlNotificacion,
                              OffsetDateTime creadoEn) {}

    public record PasarelaVista(String codigo, String nombre, List<String> medios, List<String> modelos,
                                List<String> modos, boolean reembolsoParcial, List<String> credenciales) {}

    private final CuentaRepositorio cuentas;
    private final CobroRepositorio cobros;
    private final ReembolsoRepositorio reembolsos;
    private final CatalogoPasarelas catalogo;
    private final RegistroPasarelas registro;
    private final Credenciales credenciales;
    private final LlamadasPasarela llamadas;
    private final DirectorioPagos directorio;
    private final String urlPublica;
    private final RegistroAuditoria auditoria;
    private final SecureRandom azar = new SecureRandom();

    CuentasPasarelaServicio(CuentaRepositorio cuentas, CobroRepositorio cobros, CatalogoPasarelas catalogo,
                    RegistroPasarelas registro, Credenciales credenciales, LlamadasPasarela llamadas,
                    DirectorioPagos directorio, @Value("${app.pagos.url-publica:http://localhost:8080}") String url,
                    RegistroAuditoria auditoria, ReembolsoRepositorio reembolsos) {
        this.reembolsos = reembolsos;
        this.auditoria = auditoria;
        this.cuentas = cuentas;
        this.cobros = cobros;
        this.catalogo = catalogo;
        this.registro = registro;
        this.credenciales = credenciales;
        this.llamadas = llamadas;
        this.directorio = directorio;
        this.urlPublica = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Pasarelas activas del catálogo que tienen implementación, con las credenciales que piden. */
    public List<PasarelaVista> pasarelas() {
        return catalogo.listar().stream().filter(Pasarela::activa)
                .flatMap(p -> registro.pasarela(p.codigo()).stream().map(impl -> new PasarelaVista(p.codigo(),
                        p.nombre(), p.medios(), p.modelos(), p.modos(), p.reembolsoParcial(), impl.credenciales())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CuentaVista> listar() {
        return cuentas.findByEliminadaFalseOrderByCreadoEnAsc().stream().map(this::vista).toList();
    }

    @Transactional(readOnly = true)
    public CuentaVista obtener(UUID id) {
        return vista(requerida(id));
    }

    @Transactional
    public CuentaVista conectar(ConexionSolicitud s) {
        credenciales.exigir();
        if (s.pasarela() == null || s.pasarela().isBlank()) {
            throw ErrorNegocio.validacion("pasarela", "Indique la pasarela");
        }
        Pasarela p = disponible(s.pasarela());
        PasarelaPago impl = registro.pasarela(p.codigo()).orElseThrow();
        String modelo = s.modelo() == null || s.modelo().isBlank() ? CatalogoPasarelas.CUENTA_PROPIA : s.modelo();
        if (!CatalogoPasarelas.CUENTA_PROPIA.equals(modelo) && !CatalogoPasarelas.PLATAFORMA.equals(modelo)) {
            throw ErrorNegocio.validacion("modelo", "El modelo de cobro es CUENTA_PROPIA o PLATAFORMA");
        }
        if (!p.admite(modelo) || !catalogo.modeloDisponible(modelo)) {
            throw ErrorNegocio.regla("MODELO_NO_DISPONIBLE",
                    "El modelo de cobro " + modelo + " no está disponible con la pasarela " + p.codigo());
        }
        String modo = modo(s.modo(), p);
        Map<String, String> valores = valores(impl, s.credenciales());
        List<String> medios = medios(s.medios(), p);
        CuentaPasarela c = new CuentaPasarela();
        c.pasarela = p.codigo();
        c.modelo = modelo;
        c.modo = modo;
        c.medios = new ArrayList<>(medios);
        c.credenciales = credenciales.cifrar(valores);
        c.mascara = new LinkedHashMap<>(Credenciales.mascara(valores));
        c.token = token();
        c.creadoPor = UsuarioActual.id().orElse(null);
        cuentas.save(c);
        directorio.registrar(c.token, ContextoEmpresa.requerida(), c.id);
        Cambios cambios = Cambios.nuevos();
        valores.keySet().forEach(nombre -> cambios.secreto("credenciales." + nombre, true));
        auditar("PAGOS.CUENTA_CONECTADA", c, cambios);
        return vista(c);
    }

    /** Reemplaza las credenciales con sus valores completos; se verifican antes de guardarlas. */
    @Transactional
    public CuentaVista reemplazarCredenciales(UUID id, Map<String, String> nuevas) {
        credenciales.exigir();
        CuentaPasarela c = paraActualizar(id);
        sinReembolsosPendientes(c);
        PasarelaPago impl = implementacion(c.pasarela);
        Map<String, String> valores = valores(impl, nuevas);
        verificarConPasarela(impl, valores);
        Cambios cambios = credencialesCambiadas(c, valores);
        guardarCredenciales(c, valores);
        marcarVerificada(c);
        auditar("PAGOS.CREDENCIALES_CAMBIADAS", c, cambios);
        return vista(cuentas.save(c));
    }

    /** Verifica las credenciales con la pasarela. Si fallan, guarda el motivo y responde 422. */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CuentaVista verificar(UUID id) {
        CuentaPasarela c = paraActualizar(id);
        verificarGuardando(c);
        return vista(cuentas.save(c));
    }

    /** Activa o desactiva la cuenta. Activar verifica las credenciales y exige que no haya otra activa en el modo. */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CuentaVista cambiarEstado(UUID id, boolean activa) {
        CuentaPasarela c = paraActualizar(id);
        if (!activa) {
            boolean antes = c.activa;
            c.activa = false;
            c.modificadoEn = OffsetDateTime.now();
            if (antes) {
                auditar("PAGOS.CUENTA_DESACTIVADA", c, Cambios.nuevos().de("activa", true, false));
            }
            return vista(cuentas.save(c));
        }
        if (c.activa) {
            return vista(c);
        }
        disponible(c.pasarela);
        if (Pagos.PRODUCCION.equals(c.modo) && !pruebaVerificada(c.pasarela)) {
            throw ErrorNegocio.regla("PRUEBA_REQUERIDA", "Antes de cobrar en producción verifique una cuenta de "
                    + "prueba de la pasarela " + c.pasarela);
        }
        cuentas.findByModoAndActivaTrue(c.modo).ifPresent(otra -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CUENTA_ACTIVA_EXISTENTE",
                    "Ya hay una cuenta activa en modo " + c.modo + ": desactívela primero").con("cuentaId", otra.id);
        });
        verificarGuardando(c);
        c.activa = true;
        auditar("PAGOS.CUENTA_ACTIVADA", c, Cambios.nuevos().de("activa", false, true));
        return vista(cuentas.save(c));
    }

    /**
     * Cambia el ambiente de la cuenta (por ejemplo, de PRUEBA a PRODUCCION) con las credenciales de ese ambiente. Pasar
     * a producción exige una verificación exitosa en prueba de la misma pasarela. La cuenta queda inactiva.
     */
    @Transactional
    public CuentaVista cambiarAmbiente(UUID id, String modo, Map<String, String> nuevas) {
        credenciales.exigir();
        CuentaPasarela c = paraActualizar(id);
        sinReembolsosPendientes(c);
        Pasarela p = disponible(c.pasarela);
        String destino = modo(modo, p);
        if (destino.equals(c.modo)) {
            throw ErrorNegocio.validacion("modo", "La cuenta ya está en modo " + destino);
        }
        if (Pagos.PRODUCCION.equals(destino) && !pruebaVerificada(c.pasarela)) {
            throw ErrorNegocio.regla("PRUEBA_REQUERIDA", "Antes de pasar a producción verifique la cuenta en prueba");
        }
        PasarelaPago impl = implementacion(c.pasarela);
        Map<String, String> valores = valores(impl, nuevas);
        verificarConPasarela(impl, valores);
        Cambios cambios = Cambios.nuevos().de("modo", c.modo, destino).de("activa", c.activa, false);
        credencialesCambiadas(c, valores).lista().forEach(x -> cambios.secreto(x.campo(), true));
        c.modo = destino;
        c.activa = false;
        guardarCredenciales(c, valores);
        marcarVerificada(c);
        auditar("PAGOS.AMBIENTE_CAMBIADO", c, cambios);
        return vista(cuentas.save(c));
    }

    /** Borra las credenciales y la dirección de notificación. Prohibido con cobros sin estado final. */
    @Transactional
    public void eliminar(UUID id) {
        CuentaPasarela c = paraActualizar(id);
        if (cobros.existsByCuentaIdAndEstadoIn(c.id, SIN_ESTADO_FINAL)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "COBROS_EN_CURSO",
                    "La cuenta tiene cobros sin estado final: espere a que terminen o desactívela");
        }
        sinReembolsosPendientes(c);
        if (c.token != null) {
            directorio.eliminar(c.token);
        }
        Cambios cambios = Cambios.nuevos().de("activa", c.activa, false).secreto("credenciales", c.credenciales != null);
        c.token = null;
        c.credenciales = null;
        c.mascara = new LinkedHashMap<>();
        c.activa = false;
        c.eliminada = true;
        c.modificadoEn = OffsetDateTime.now();
        cuentas.save(c);
        auditar("PAGOS.CUENTA_ELIMINADA", c, cambios);
    }

    /**
     * Las devoluciones sin confirmar se consultan con las credenciales de la cuenta: con las de otro comercio o ambiente,
     * la pasarela diría que no existen y se darían por no hechas.
     */
    private void sinReembolsosPendientes(CuentaPasarela c) {
        if (reembolsos.pendientesDeCuenta(c.id)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "REEMBOLSO_PENDIENTE",
                    "La cuenta tiene devoluciones sin confirmar: espere a que se resuelvan o ciérrelas primero");
        }
    }

    // ---------- Auditoría ----------

    /**
     * Acción de auditoría de la cuenta, sin sede (las cuentas son de toda la empresa). Nunca lleva credenciales, su
     * máscara ni el token de notificación: las credenciales solo figuran como cambiadas con {@link Cambios#secreto}.
     */
    private void auditar(String codigo, CuentaPasarela c, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.PAGOS_EN_LINEA, codigo, "CUENTA_PASARELA", c.id)
                .cambios(cambios)
                .detalle("pasarela", c.pasarela)
                .detalle("modelo", c.modelo)
                .detalle("modo", c.modo)
                .detalle("medios", c.medios == null ? null : List.copyOf(c.medios)));
    }

    /**
     * Credenciales que cambian, comparadas con las guardadas, como campos secretos sin valores. Si las guardadas no se
     * pueden leer, todas cuentan como cambiadas.
     */
    private Cambios credencialesCambiadas(CuentaPasarela c, Map<String, String> nuevas) {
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

    // ---------- Para cobros ----------

    /** La cuenta con la que se cobra: la activa de producción o, si no hay, la de prueba; con pasarela disponible. */
    @Transactional(readOnly = true)
    public Optional<CuentaPasarela> paraCobrar() {
        if (!credenciales.configurado()) {
            return Optional.empty();
        }
        for (String modo : List.of(Pagos.PRODUCCION, Pagos.PRUEBA)) {
            Optional<CuentaPasarela> c = cuentas.findByModoAndActivaTrue(modo).filter(x -> usable(x.pasarela));
            if (c.isPresent()) return c;
        }
        return Optional.empty();
    }

    public String urlNotificacion(CuentaPasarela c) {
        return c.token == null ? null : urlPublica + RUTA_NOTIFICACIONES + c.token;
    }

    public PasarelaPago implementacion(String codigo) {
        return registro.pasarela(codigo).orElseThrow(() -> ErrorNegocio.regla("PASARELA_NO_DISPONIBLE",
                "La pasarela " + codigo + " no está disponible"));
    }

    // ---------- Internos ----------

    private boolean usable(String codigo) {
        return catalogo.pasarela(codigo).map(Pasarela::activa).orElse(false) && registro.pasarela(codigo).isPresent();
    }

    private Pasarela disponible(String codigo) {
        Pasarela p = catalogo.pasarela(codigo).filter(Pasarela::activa).orElse(null);
        if (p == null || registro.pasarela(codigo).isEmpty()) {
            throw ErrorNegocio.regla("PASARELA_NO_DISPONIBLE", "La pasarela " + codigo + " no está disponible");
        }
        return p;
    }

    private boolean pruebaVerificada(String pasarela) {
        return cuentas.findAll().stream().anyMatch(x -> x.pasarela.equals(pasarela) && x.pruebaVerificadaEn != null);
    }

    private void verificarGuardando(CuentaPasarela c) {
        Map<String, String> valores = credenciales.descifrar(c.credenciales);
        PasarelaPago impl = implementacion(c.pasarela);
        Optional<String> error;
        try {
            error = llamadas.ejecutar(() -> impl.verificarCredenciales(valores));
        } catch (PasarelaNoDisponible e) {
            throw LlamadasPasarela.noDisponible(e, valores);
        }
        c.modificadoEn = OffsetDateTime.now();
        if (error.isPresent()) {
            c.verificacionError = Credenciales.limpiar(error.get(), valores);
            cuentas.save(c);
            throw ErrorNegocio.regla("CREDENCIALES_INVALIDAS", c.verificacionError);
        }
        marcarVerificada(c);
    }

    private void verificarConPasarela(PasarelaPago impl, Map<String, String> valores) {
        Optional<String> error;
        try {
            error = llamadas.ejecutar(() -> impl.verificarCredenciales(valores));
        } catch (PasarelaNoDisponible e) {
            throw LlamadasPasarela.noDisponible(e, valores);
        }
        if (error.isPresent()) {
            throw ErrorNegocio.regla("CREDENCIALES_INVALIDAS", Credenciales.limpiar(error.get(), valores));
        }
    }

    private void marcarVerificada(CuentaPasarela c) {
        OffsetDateTime ahora = OffsetDateTime.now();
        c.verificadaEn = ahora;
        c.verificacionError = null;
        c.modificadoEn = ahora;
        if (Pagos.PRUEBA.equals(c.modo)) {
            c.pruebaVerificadaEn = ahora;
        }
    }

    private void guardarCredenciales(CuentaPasarela c, Map<String, String> valores) {
        c.credenciales = credenciales.cifrar(valores);
        c.mascara = new LinkedHashMap<>(Credenciales.mascara(valores));
    }

    private static String modo(String modo, Pasarela p) {
        if (modo == null || !MODOS.contains(modo)) {
            throw ErrorNegocio.validacion("modo", "El modo es PRUEBA o PRODUCCION");
        }
        if (!p.modos().contains(modo)) {
            throw ErrorNegocio.regla("MODO_NO_DISPONIBLE", "La pasarela " + p.codigo() + " no admite el modo " + modo);
        }
        return modo;
    }

    private static Map<String, String> valores(PasarelaPago impl, Map<String, String> dadas) {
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

    private static List<String> medios(List<String> medios, Pasarela p) {
        if (medios == null || medios.isEmpty()) {
            throw ErrorNegocio.validacion("medios", "Indique al menos un medio de pago");
        }
        for (String m : medios) {
            if (!p.medios().contains(m)) {
                throw ErrorNegocio.validacion("medios", "La pasarela " + p.codigo() + " no soporta el medio " + m);
            }
        }
        return medios.stream().distinct().toList();
    }

    private String token() {
        byte[] b = new byte[32];
        azar.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private CuentaPasarela requerida(UUID id) {
        return cuentas.findById(id).filter(c -> !c.eliminada)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la cuenta de pasarela " + id));
    }

    private CuentaPasarela paraActualizar(UUID id) {
        return cuentas.paraActualizar(id).filter(c -> !c.eliminada)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la cuenta de pasarela " + id));
    }

    private CuentaVista vista(CuentaPasarela c) {
        return new CuentaVista(c.id, c.pasarela, c.modelo, c.modo, List.copyOf(c.medios), Map.copyOf(c.mascara),
                c.activa, c.verificadaEn, c.pruebaVerificadaEn, c.verificacionError, urlNotificacion(c), c.creadoEn);
    }
}
