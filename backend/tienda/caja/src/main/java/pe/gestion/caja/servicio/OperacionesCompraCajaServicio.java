package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.caja.datos.CajaMovimiento;
import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.FondoMovimiento;
import pe.gestion.caja.datos.RepositoriosCaja.MovimientoRepositorio;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesCompraCaja;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Dinero de las compras: egresos y reversiones en la caja, salidas y reversiones en el fondo de guardado. */
@Service
class OperacionesCompraCajaServicio implements OperacionesCompraCaja {

    private final RegistroCajaServicio registro;
    private final SesionesServicio sesiones;
    private final MovimientoRepositorio movimientos;
    private final CategoriasCaja categorias;
    private final FondoServicio fondo;
    private final AccesoModulo acceso;

    OperacionesCompraCajaServicio(RegistroCajaServicio registro, SesionesServicio sesiones,
                                  MovimientoRepositorio movimientos, CategoriasCaja categorias, FondoServicio fondo,
                                  AccesoModulo acceso) {
        this.registro = registro;
        this.sesiones = sesiones;
        this.movimientos = movimientos;
        this.categorias = categorias;
        this.fondo = fondo;
        this.acceso = acceso;
    }

    @Override
    public boolean disponible() {
        return acceso.activo(Modulos.CAJA);
    }

    @Override
    public String naturalezaEgreso(String categoria, String campo) {
        return categorias.requerida(ListasValores.CATEGORIA_EGRESO_CAJA, categoria, campo).naturaleza().name();
    }

    private CajaSesion sesion(UUID sede, UUID cajaId) {
        CajaSesion s = registro.resolver(sede, cajaId, true).orElseThrow(() -> ErrorNegocio.regla("CAJA_NO_ABIERTA",
                "No hay una sesión de caja abierta para registrar el pago; abra una sesión o indique la caja"));
        return sesiones.bloquearAbierta(s.getId());
    }

    private CajaMovimiento movimiento(CajaSesion s, String tipo, String origen, String categoria, BigDecimal monto,
                                      UUID proveedorId, String proveedor, UUID empleadoId, UUID referencia,
                                      String motivo) {
        String naturaleza = naturalezaEgreso(categoria, "categoria");
        CajaMovimiento m = new CajaMovimiento(s.getId(), tipo, origen, categoria, naturaleza,
                categorias.medioEfectivo(), true, monto, referencia, empleadoId, motivo,
                UsuarioActual.id().orElse(null));
        m.proveedor(proveedorId, proveedor);
        return movimientos.save(m);
    }

    @Override
    @Transactional
    public Salida egresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, UUID proveedorId,
                             String proveedor, UUID empleadoId, String origen, UUID referenciaId, String motivo) {
        CajaSesion s = sesion(sedeId, cajaId);
        sesiones.exigirEfectivo(s, monto);
        CajaMovimiento m = movimiento(s, CajaMovimiento.EGRESO, origen, categoria, monto, proveedorId, proveedor,
                empleadoId, referenciaId, motivo);
        return new Salida(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Salida revertirEnCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, UUID proveedorId,
                                 String proveedor, String origen, UUID referenciaId, String motivo) {
        CajaSesion s = sesion(sedeId, cajaId);
        CajaMovimiento m = movimiento(s, CajaMovimiento.INGRESO, origen, categoria, monto, proveedorId, proveedor,
                null, referenciaId, motivo);
        m.setReversion(true);
        return new Salida(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Salida salidaFondo(UUID sedeId, UUID apartadoId, UUID proveedorId, String proveedor, BigDecimal monto,
                              LocalDate fecha, String origen, UUID referenciaId, String motivo) {
        FondoMovimiento m = fondo.salidaCompra(sedeId, apartadoId, proveedorId, proveedor, monto, fecha, origen,
                categoria(origen), referenciaId, motivo);
        return new Salida(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional
    public Salida revertirEnFondo(UUID sedeId, UUID apartadoId, UUID proveedorId, String proveedor, BigDecimal monto,
                                  LocalDate fecha, String origen, UUID referenciaId, String motivo) {
        FondoMovimiento m = fondo.reversionCompra(sedeId, apartadoId, proveedorId, proveedor, monto, fecha, origen,
                categoria(origen), referenciaId, motivo);
        return new Salida(m.getId(), null, m.getApartadoId());
    }

    private static String categoria(String origen) {
        return ORIGEN_ABONO.equals(origen) || ORIGEN_ANULACION_ABONO.equals(origen)
                ? CATEGORIA_PAGO_PROVEEDOR : CATEGORIA_COMPRA;
    }
}
