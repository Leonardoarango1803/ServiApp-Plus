package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.RepositoriosVentas.CuentaCobrarRepositorio;

/**
 * Saldo de un cliente que puede ver el usuario actual: el total con acceso a todas las sedes; si no, lo que debe en las
 * suyas (cambio limitar-ventas-por-sede). El límite de crédito se comprueba siempre con el saldo total del cliente.
 */
@Component
class SaldosVisibles {

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final CuentaCobrarRepositorio cuentas;
    private final SedeConsulta sedes;

    SaldosVisibles(CuentaCobrarRepositorio cuentas, SedeConsulta sedes) {
        this.cuentas = cuentas;
        this.sedes = sedes;
    }

    Map<UUID, BigDecimal> de(Collection<Cliente> clientes) {
        Map<UUID, BigDecimal> r = new HashMap<>();
        Optional<Set<UUID>> propias = sedes.accesibles();
        if (propias.isEmpty()) {
            clientes.forEach(c -> r.put(c.getId(), c.getSaldo()));
            return r;
        }
        clientes.forEach(c -> r.put(c.getId(), CERO));
        if (!r.isEmpty() && !propias.get().isEmpty()) {
            cuentas.saldos(List.copyOf(r.keySet()), propias.get())
                    .forEach(f -> r.put((UUID) f[0], (BigDecimal) f[1]));
        }
        return r;
    }

    BigDecimal de(Cliente c) {
        return de(List.of(c)).get(c.getId());
    }
}
