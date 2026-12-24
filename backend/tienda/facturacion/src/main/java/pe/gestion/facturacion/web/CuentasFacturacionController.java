package pe.gestion.facturacion.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.ConexionSolicitud;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.CuentaVista;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.ProveedorVista;

/** Cuenta del proveedor de facturación de la empresa (módulo FACTURACION, permiso FACTURACION:CONFIGURAR). */
@RestController
@RequestMapping("/api/v1/facturacion")
@RequiereModulo(Modulos.FACTURACION)
@PreAuthorize("hasAuthority('FACTURACION:CONFIGURAR')")
@Tag(name = "Facturación electrónica")
class CuentasFacturacionController {

    record CredencialesSolicitud(Map<String, String> credenciales) {}

    record EstadoSolicitud(Boolean activa) {}

    private final CuentasFacturacionServicio cuentas;

    CuentasFacturacionController(CuentasFacturacionServicio cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping("/proveedores")
    @Operation(summary = "Proveedores de facturación disponibles, con sus modos y las credenciales que piden")
    public List<ProveedorVista> proveedores() {
        return cuentas.proveedores();
    }

    @GetMapping("/cuentas")
    @Operation(summary = "Cuentas conectadas; las credenciales se muestran enmascaradas")
    public List<CuentaVista> listar() {
        return cuentas.listar();
    }

    @PostMapping("/cuentas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Conecta una cuenta (queda inactiva hasta activarla); 422 PROVEEDOR_NO_DISPONIBLE")
    public CuentaVista conectar(@RequestBody ConexionSolicitud s) {
        return cuentas.conectar(s);
    }

    @GetMapping("/cuentas/{cuentaId}")
    @Operation(summary = "Detalle de la cuenta, con las credenciales enmascaradas")
    public CuentaVista obtener(@PathVariable UUID cuentaId) {
        return cuentas.obtener(cuentaId);
    }

    @PostMapping("/cuentas/{cuentaId}/verificacion")
    @Operation(summary = "Verifica las credenciales con el proveedor; 422 CREDENCIALES_INVALIDAS")
    public CuentaVista verificar(@PathVariable UUID cuentaId) {
        return cuentas.verificar(cuentaId);
    }

    @PutMapping("/cuentas/{cuentaId}/estado")
    @Operation(summary = "Activa (verificando antes) o desactiva la cuenta; producción exige la prueba verificada "
            + "(422 PRUEBA_PENDIENTE) y el RUC verificado (422 RUC_NO_VERIFICADO)")
    public CuentaVista estado(@PathVariable UUID cuentaId, @RequestBody EstadoSolicitud s) {
        if (s == null || s.activa() == null) {
            throw ErrorNegocio.validacion("activa", "Indique si la cuenta queda activa");
        }
        return cuentas.cambiarEstado(cuentaId, s.activa());
    }

    @PutMapping("/cuentas/{cuentaId}/credenciales")
    @Operation(summary = "Reemplaza las credenciales con sus valores completos; se verifican con el proveedor")
    public CuentaVista credenciales(@PathVariable UUID cuentaId, @RequestBody CredencialesSolicitud s) {
        return cuentas.reemplazarCredenciales(cuentaId, s == null ? null : s.credenciales());
    }

    @DeleteMapping("/cuentas/{cuentaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Elimina la cuenta y sus credenciales; 409 COMPROBANTES_EN_CURSO")
    public void eliminar(@PathVariable UUID cuentaId) {
        cuentas.eliminar(cuentaId);
    }
}
