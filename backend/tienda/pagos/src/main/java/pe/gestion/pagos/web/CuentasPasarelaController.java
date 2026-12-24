package pe.gestion.pagos.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.pagos.servicio.CuentasPasarelaServicio;
import pe.gestion.pagos.servicio.CuentasPasarelaServicio.ConexionSolicitud;
import pe.gestion.pagos.servicio.CuentasPasarelaServicio.CuentaVista;
import pe.gestion.pagos.servicio.CuentasPasarelaServicio.PasarelaVista;

/** Cuentas de pasarela del negocio (módulo PAGOS_EN_LINEA, permiso PAGOS_EN_LINEA:CONFIGURAR). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.PAGOS_EN_LINEA)
@PreAuthorize("hasAuthority('PAGOS_EN_LINEA:CONFIGURAR')")
@Tag(name = "Pagos en línea")
class CuentasPasarelaController {

    record CredencialesSolicitud(Map<String, String> credenciales) {}

    record EstadoSolicitud(Boolean activa) {}

    record AmbienteSolicitud(String modo, Map<String, String> credenciales) {}

    private final CuentasPasarelaServicio cuentas;

    CuentasPasarelaController(CuentasPasarelaServicio cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping("/pasarelas-pago")
    @Operation(summary = "Pasarelas disponibles con sus medios, modelos, modos y las credenciales que piden")
    public List<PasarelaVista> pasarelas() {
        return cuentas.pasarelas();
    }

    @GetMapping("/cuentas-pasarela")
    @Operation(summary = "Cuentas conectadas; las credenciales se muestran enmascaradas")
    public List<CuentaVista> listar() {
        return cuentas.listar();
    }

    @PostMapping("/cuentas-pasarela")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Conecta una cuenta (queda inactiva hasta activarla); 422 MODELO_NO_DISPONIBLE")
    public CuentaVista conectar(@RequestBody ConexionSolicitud s) {
        return cuentas.conectar(s);
    }

    @GetMapping("/cuentas-pasarela/{cuentaId}")
    @Operation(summary = "Detalle de la cuenta, con la dirección de notificación")
    public CuentaVista obtener(@PathVariable UUID cuentaId) {
        return cuentas.obtener(cuentaId);
    }

    @PutMapping("/cuentas-pasarela/{cuentaId}/credenciales")
    @Operation(summary = "Reemplaza las credenciales con sus valores completos; se verifican con la pasarela")
    public CuentaVista credenciales(@PathVariable UUID cuentaId, @RequestBody CredencialesSolicitud s) {
        return cuentas.reemplazarCredenciales(cuentaId, s.credenciales());
    }

    @PostMapping("/cuentas-pasarela/{cuentaId}/verificacion")
    @Operation(summary = "Verifica las credenciales con la pasarela; 422 CREDENCIALES_INVALIDAS")
    public CuentaVista verificar(@PathVariable UUID cuentaId) {
        return cuentas.verificar(cuentaId);
    }

    @PatchMapping("/cuentas-pasarela/{cuentaId}/estado")
    @Operation(summary = "Activa (verificando antes) o desactiva la cuenta; una activa por modo")
    public CuentaVista estado(@PathVariable UUID cuentaId, @RequestBody EstadoSolicitud s) {
        if (s == null || s.activa() == null) {
            throw ErrorNegocio.validacion("activa", "Indique si la cuenta queda activa");
        }
        return cuentas.cambiarEstado(cuentaId, s.activa());
    }

    @PatchMapping("/cuentas-pasarela/{cuentaId}/ambiente")
    @Operation(summary = "Cambia el modo (PRUEBA o PRODUCCION) con las credenciales de ese ambiente; queda inactiva")
    public CuentaVista ambiente(@PathVariable UUID cuentaId, @RequestBody AmbienteSolicitud s) {
        return cuentas.cambiarAmbiente(cuentaId, s.modo(), s.credenciales());
    }

    @DeleteMapping("/cuentas-pasarela/{cuentaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Elimina la cuenta y sus credenciales; 409 COBROS_EN_CURSO")
    public void eliminar(@PathVariable UUID cuentaId) {
        cuentas.eliminar(cuentaId);
    }
}
