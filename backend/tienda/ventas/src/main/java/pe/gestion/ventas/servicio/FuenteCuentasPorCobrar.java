package pe.gestion.ventas.servicio;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.CuentaCobrar;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.CuentaCobrarRepositorio;

/** Fuente de la bandeja de avisos: créditos de clientes con saldo y vencimiento. */
@Component
@Order(50)
class FuenteCuentasPorCobrar implements FuenteVencimientos {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CuentaCobrarRepositorio cuentas;
    private final ClienteRepositorio clientes;

    FuenteCuentasPorCobrar(CuentaCobrarRepositorio cuentas, ClienteRepositorio clientes) {
        this.cuentas = cuentas;
        this.clientes = clientes;
    }

    @Override public String fuente() { return CUENTA_POR_COBRAR; }
    @Override public String modulo() { return Modulos.VENTAS; }
    @Override public Set<String> permisos() { return Set.of("VENTAS:CUENTAS", "VENTAS:COBRAR"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        List<CuentaCobrar> lista = cuentas
                .findByEstadoAndVencimientoLessThanEqualOrderByVencimientoAsc(CuentaCobrar.PENDIENTE, hasta)
                .stream().filter(c -> c.getSaldo().signum() > 0).toList();
        Map<UUID, String> nombres = clientes.findAllById(lista.stream().map(CuentaCobrar::getClienteId).distinct().toList())
                .stream().collect(Collectors.toMap(Cliente::getId, Cliente::getNombre, (a, b) -> a));
        return lista.stream()
                .map(c -> new Vencimiento(c.getId(), "Cobro del crédito del " + c.getEmision().format(FECHA),
                        nombres.get(c.getClienteId()), c.getSaldo(), c.getVencimiento(), c.getSedeId()))
                .toList();
    }

}
