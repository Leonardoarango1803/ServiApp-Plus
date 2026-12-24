package pe.gestion.facturacion.servicio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.CatalogoProveedoresFacturacion;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.RegistroProveedores;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.CuentaActiva;

/**
 * Cuentas y proveedores para enviar resúmenes y bajas y consultar sus tickets, con las mismas reglas que el envío de
 * comprobantes: se envía con la cuenta propia mientras exista y su proveedor esté disponible o, si no, con la cuenta
 * para emitir del mismo modo (lo de prueba nunca sale por producción); lo ya enviado se consulta con su cuenta aunque
 * el proveedor esté desactivado en el catálogo.
 */
@Component
class CuentasDeEnvio {

    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.BASIC_ISO_DATE;

    private final CuentasFacturacionServicio cuentas;
    private final RegistroProveedores registro;
    private final CatalogoProveedoresFacturacion catalogo;

    CuentasDeEnvio(CuentasFacturacionServicio cuentas, RegistroProveedores registro,
                   CatalogoProveedoresFacturacion catalogo) {
        this.cuentas = cuentas;
        this.registro = registro;
        this.catalogo = catalogo;
    }

    /** Cuenta y proveedor con que se envía. */
    record Envio(CuentaActiva cuenta, ProveedorFacturacion proveedor) {}

    /** Cuenta y proveedor para enviar algo emitido con la cuenta {@code cuentaId} (de prueba o no), si hay. */
    Optional<Envio> paraEnviar(UUID cuentaId, boolean prueba) {
        Optional<CuentaActiva> cuenta = cuentas.cuenta(cuentaId)
                .filter(x -> registro.disponible(x.proveedor()).isPresent());
        if (cuenta.isEmpty()) {
            cuenta = cuentas.cuentaParaEmitir().filter(x -> x.prueba() == prueba);
        }
        return cuenta.flatMap(c -> registro.disponible(c.proveedor())
                .map(d -> new Envio(c, d.implementacion())));
    }

    /** Cuenta y proveedor para consultar un ticket obtenido con la cuenta {@code cuentaId}. */
    Optional<Envio> paraConsultar(UUID cuentaId, boolean prueba) {
        Optional<Envio> propia = cuentas.cuenta(cuentaId)
                .flatMap(c -> registro.paraConsultar(c.proveedor()).map(p -> new Envio(c, p)));
        return propia.isPresent() ? propia : paraEnviar(cuentaId, prueba);
    }

    /** Si el proveedor espera que la plataforma arme el resumen diario de boletas (según el catálogo). */
    boolean resumenPorPlataforma(String proveedor) {
        if (proveedor == null) {
            return cuentas.cuentaParaEmitir().map(c -> resumenPorPlataforma(c.proveedor())).orElse(true);
        }
        return registro.catalogo(proveedor).map(CatalogoProveedoresFacturacion.Proveedor::resumenPorPlataforma)
                .orElseGet(() -> registro.paraConsultar(proveedor).map(ProveedorFacturacion::resumenPorPlataforma)
                        .orElse(false));
    }

    /**
     * Códigos de los proveedores que esperan el resumen de la plataforma, más el vacío (comprobantes sin proveedor):
     * nunca vacía, para usarla en un {@code IN}.
     */
    List<String> conResumen() {
        List<String> r = new ArrayList<>(catalogo.listar().stream()
                .filter(CatalogoProveedoresFacturacion.Proveedor::resumenPorPlataforma)
                .map(CatalogoProveedoresFacturacion.Proveedor::codigo).toList());
        r.add("");
        return r;
    }

    /** Prefijo de los identificadores de un día: RC-20270311- o RA-20270311-. */
    static String prefijo(String tipo, OffsetDateTime ahora) {
        LocalDate dia = ahora.atZoneSameInstant(Fechas.ZONA).toLocalDate();
        return tipo + "-" + dia.format(AAAAMMDD) + "-";
    }
}
