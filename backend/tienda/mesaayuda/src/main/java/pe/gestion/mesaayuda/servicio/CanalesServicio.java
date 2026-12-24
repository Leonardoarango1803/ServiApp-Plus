package pe.gestion.mesaayuda.servicio;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.DirectorioCanales;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.mesaayuda.canales.CanalMensajeria;
import pe.gestion.mesaayuda.canales.WhatsAppCloud;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio;

/**
 * Canales de atención ({@code MESA_AYUDA:CONFIGURAR}): conexión del WhatsApp del negocio con credenciales cifradas,
 * verificación con Meta, activación (uno activo por tipo) y desactivación. Ninguna vista devuelve una credencial
 * completa; el token de verificación del webhook sí se muestra, porque el negocio lo registra en Meta.
 */
@Service
public class CanalesServicio {

    static final String RUTA_WEBHOOK = "/api/v1/publico/mesa-ayuda/whatsapp/";

    public record ConexionSolicitud(String nombre, Map<String, String> credenciales) {}

    public record CanalVista(UUID id, String tipo, String nombre, Map<String, String> credenciales, boolean activo,
                             OffsetDateTime verificadoEn, String verificacionError, String urlWebhook,
                             String tokenVerificacion, OffsetDateTime creadoEn) {}

    private final CanalRepositorio canales;
    private final CredencialesCanal credenciales;
    private final WhatsAppCloud whatsapp;
    private final DirectorioCanales directorio;
    private final String urlPublica;
    private final RegistroAuditoria auditoria;
    private final SecureRandom azar = new SecureRandom();

    CanalesServicio(CanalRepositorio canales, CredencialesCanal credenciales, WhatsAppCloud whatsapp,
                    DirectorioCanales directorio,
                    @Value("${app.mesa-ayuda.url-publica:http://localhost:8080}") String url,
                    RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.canales = canales;
        this.credenciales = credenciales;
        this.whatsapp = whatsapp;
        this.directorio = directorio;
        this.urlPublica = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @Transactional(readOnly = true)
    public List<CanalVista> listar() {
        return canales.findByEliminadoFalseOrderByCreadoEnAsc().stream().map(this::vista).toList();
    }

    @Transactional(readOnly = true)
    public CanalVista obtener(UUID id) {
        return vista(requerido(id));
    }

    /** Conecta un número de WhatsApp: queda inactivo hasta activarlo, con su webhook y su token de verificación. */
    @Transactional
    public CanalVista conectar(ConexionSolicitud s) {
        credenciales.exigir();
        Map<String, String> valores = valores(s == null ? null : s.credenciales());
        Canal c = new Canal();
        c.tipo = MesaAyuda.WHATSAPP;
        c.nombre = s.nombre() == null || s.nombre().isBlank() ? "WhatsApp" : recortar(s.nombre().trim(), 80);
        c.credenciales = credenciales.cifrar(valores);
        c.mascara = new LinkedHashMap<>(CredencialesCanal.mascara(valores));
        c.token = aleatorio(32);
        c.tokenVerificacion = credenciales.cifrarTexto(aleatorio(24));
        c.creadoPor = UsuarioActual.id().orElse(null);
        canales.save(c);
        directorio.registrar(c.token, ContextoEmpresa.requerida(), c.id);
        Cambios cambios = Cambios.nuevos();
        valores.keySet().forEach(nombre -> cambios.secreto("credenciales." + nombre, true));
        cambios.secreto("tokenVerificacion", true);
        auditar("MESA_AYUDA.CANAL_CONECTADO", c, cambios);
        return vista(c);
    }

    /** Reemplaza las credenciales con sus valores completos; se verifican con Meta antes de guardarlas. */
    @Transactional
    public CanalVista reemplazarCredenciales(UUID id, Map<String, String> nuevas) {
        credenciales.exigir();
        Canal c = whatsapp(id);
        Map<String, String> valores = valores(nuevas);
        Optional<String> error = verificarConMeta(valores);
        if (error.isPresent()) {
            throw ErrorNegocio.regla("CREDENCIALES_INVALIDAS", error.get());
        }
        auditar("MESA_AYUDA.CREDENCIALES_CAMBIADAS", c, credencialesCambiadas(c, valores));
        c.credenciales = credenciales.cifrar(valores);
        c.mascara = new LinkedHashMap<>(CredencialesCanal.mascara(valores));
        marcarVerificado(c);
        return vista(canales.save(c));
    }

    /** Verifica las credenciales con Meta. Si fallan, guarda el motivo y responde 422 CREDENCIALES_INVALIDAS. */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CanalVista verificar(UUID id) {
        Canal c = whatsapp(id);
        verificarGuardando(c);
        return vista(canales.save(c));
    }

    /** Activa (verificando antes; uno activo por tipo) o desactiva el canal. El historial se conserva. */
    @Transactional(noRollbackFor = ErrorNegocio.class)
    public CanalVista cambiarEstado(UUID id, boolean activo) {
        Canal c = whatsapp(id);
        c.modificadoEn = OffsetDateTime.now();
        if (!activo) {
            if (c.activo) {
                auditar("MESA_AYUDA.CANAL_DESACTIVADO", c, Cambios.nuevos().de("activo", true, false));
            }
            c.activo = false;
            return vista(canales.save(c));
        }
        if (c.activo) {
            return vista(c);
        }
        canales.findFirstByTipoAndActivoTrue(c.tipo).ifPresent(otro -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CANAL_ACTIVO_EXISTENTE",
                    "Ya hay un canal de " + c.tipo + " activo: desactívelo primero").con("canalId", otro.id);
        });
        verificarGuardando(c);
        c.activo = true;
        auditar("MESA_AYUDA.CANAL_ACTIVADO", c, Cambios.nuevos().de("activo", false, true));
        return vista(canales.save(c));
    }

    // ---------- Auditoría ----------

    /**
     * Acción de auditoría del canal, sin sede (los canales son de toda la empresa). Nunca lleva credenciales, su
     * máscara ni los tokens del webhook: solo figuran como cambiados con {@link Cambios#secreto}.
     */
    private void auditar(String codigo, Canal c, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.MESA_AYUDA, codigo, "CANAL", c.id)
                .cambios(cambios)
                .detalle("tipo", c.tipo)
                .detalle("nombre", c.nombre));
    }

    /**
     * Credenciales que cambian, comparadas con las guardadas, como campos secretos sin valores. Si las guardadas no se
     * pueden leer, todas cuentan como cambiadas.
     */
    private Cambios credencialesCambiadas(Canal c, Map<String, String> nuevas) {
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

    // ---------- Para la recepción y los envíos ----------

    /** Credenciales descifradas del canal. */
    public Map<String, String> credencialesDe(Canal c) {
        return credenciales.descifrar(c.credenciales);
    }

    public String tokenVerificacion(Canal c) {
        return c.tokenVerificacion == null ? null : credenciales.descifrarTexto(c.tokenVerificacion);
    }

    public CanalMensajeria implementacion(Canal c) {
        if (!MesaAyuda.WHATSAPP.equals(c.tipo)) {
            throw new IllegalStateException("El canal " + c.tipo + " no tiene proveedor externo");
        }
        return whatsapp;
    }

    // ---------- Internos ----------

    private void verificarGuardando(Canal c) {
        Map<String, String> valores = credenciales.descifrar(c.credenciales);
        Optional<String> error = verificarConMeta(valores);
        c.modificadoEn = OffsetDateTime.now();
        if (error.isPresent()) {
            c.verificacionError = error.get();
            canales.save(c);
            throw ErrorNegocio.regla("CREDENCIALES_INVALIDAS", c.verificacionError);
        }
        marcarVerificado(c);
    }

    private Optional<String> verificarConMeta(Map<String, String> valores) {
        try {
            return whatsapp.verificar(valores).map(e -> CredencialesCanal.limpiar(e, valores));
        } catch (CanalMensajeria.EnvioRechazado e) {
            throw ErrorNegocio.noDisponible("CANAL_NO_DISPONIBLE",
                    CredencialesCanal.limpiar(e.getMessage(), valores) + ": intente en unos minutos");
        }
    }

    private static void marcarVerificado(Canal c) {
        c.verificadoEn = OffsetDateTime.now();
        c.verificacionError = null;
        c.modificadoEn = c.verificadoEn;
    }

    private Map<String, String> valores(Map<String, String> dadas) {
        Map<String, String> v = new LinkedHashMap<>();
        for (String nombre : whatsapp.credenciales()) {
            String valor = dadas == null ? null : dadas.get(nombre);
            if (valor == null || valor.isBlank()) {
                throw ErrorNegocio.validacion("credenciales", "Falta la credencial " + nombre + " con su valor completo");
            }
            v.put(nombre, valor.trim());
        }
        return v;
    }

    private Canal whatsapp(UUID id) {
        Canal c = canales.paraActualizar(id).filter(x -> !x.eliminado)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el canal " + id));
        if (!MesaAyuda.WHATSAPP.equals(c.tipo)) {
            throw ErrorNegocio.regla("CANAL_NO_CONFIGURABLE",
                    "El chat web se habilita en la configuración de la mesa de ayuda");
        }
        return c;
    }

    private Canal requerido(UUID id) {
        return canales.findById(id).filter(c -> !c.eliminado)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el canal " + id));
    }

    private String aleatorio(int bytes) {
        byte[] b = new byte[bytes];
        azar.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String recortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private CanalVista vista(Canal c) {
        boolean wa = MesaAyuda.WHATSAPP.equals(c.tipo);
        String verificacion = wa && credenciales.configurado() ? tokenVerificacion(c) : null;
        return new CanalVista(c.id, c.tipo, c.nombre, Map.copyOf(c.mascara), c.activo, c.verificadoEn,
                c.verificacionError, wa && c.token != null ? urlPublica + RUTA_WEBHOOK + c.token : null, verificacion,
                c.creadoEn);
    }
}
