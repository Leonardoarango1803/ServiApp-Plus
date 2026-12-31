package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.VerificadorUsoLista;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.ReporteDiarioRepositorio;

/** Registro básico de clientes, único por documento dentro de la empresa. */
@Service
public class ClientesServicio implements VerificadorUsoLista {

    public record Datos(String tipoDocumento, String numeroDocumento, String nombre, String telefono) {}

    public record ClienteVista(UUID id, String tipoDocumento, String numeroDocumento, String nombre, String telefono,
                               BigDecimal saldo, boolean activo, BigDecimal limiteCredito) {
        static ClienteVista de(Cliente c, BigDecimal saldo) {
            return new ClienteVista(c.getId(), c.getTipoDocumento(), c.getNumeroDocumento(), c.getNombre(),
                    c.getTelefono(), saldo, c.isActivo(), c.getLimiteCredito());
        }
    }

    private final ClienteRepositorio clientes;
    private final ListasValores listas;
    private final PagoVentaRepositorio pagos;
    private final ReporteDiarioRepositorio reportes;
    private final SaldosVisibles saldos;

    ClientesServicio(ClienteRepositorio clientes, ListasValores listas, PagoVentaRepositorio pagos,
                     ReporteDiarioRepositorio reportes, SaldosVisibles saldos) {
        this.clientes = clientes;
        this.listas = listas;
        this.pagos = pagos;
        this.reportes = reportes;
        this.saldos = saldos;
    }

    private ClienteVista vista(Cliente c) {
        return ClienteVista.de(c, saldos.de(c));
    }

    private void validarDocumento(String tipo, String numero) {
        listas.activoRequerido(ListasValores.TIPO_DOCUMENTO, tipo, "tipoDocumento");
        if (numero == null || numero.isBlank()) {
            throw ErrorNegocio.validacion("numeroDocumento", "El número de documento es obligatorio");
        }
        if ("DNI".equals(tipo) && !numero.matches("\\d{8}")) {
            throw ErrorNegocio.validacion("numeroDocumento", "El DNI debe tener 8 dígitos");
        }
        if ("RUC".equals(tipo) && !numero.matches("(10|15|17|20)\\d{9}")) {
            throw ErrorNegocio.validacion("numeroDocumento", "El RUC debe tener 11 dígitos y empezar con 10, 15, 17 o 20");
        }
    }

    @Transactional
    public ClienteVista crear(Datos d) {
        return vista(crearEntidad(d));
    }

    @Transactional
    public ClienteVista crear(Datos d, BigDecimal limiteCredito) {
        Cliente c = crearEntidad(d);
        c.setLimiteCredito(limite(limiteCredito));
        return vista(c);
    }

    private static BigDecimal limite(BigDecimal v) {
        if (v != null && v.signum() < 0) {
            throw ErrorNegocio.validacion("limiteCredito", "El límite de crédito no puede ser negativo");
        }
        return v == null ? null : v.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    Cliente crearEntidad(Datos d) {
        String numero = d.numeroDocumento() == null ? null : d.numeroDocumento().trim();
        validarDocumento(d.tipoDocumento(), numero);
        clientes.findByTipoDocumentoAndNumeroDocumento(d.tipoDocumento(), numero).ifPresent(c -> {
            throw ErrorNegocio.conflicto("Ya existe el cliente " + d.tipoDocumento() + " " + numero)
                    .con("clienteId", c.getId());
        });
        if (d.nombre() == null || d.nombre().isBlank()) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio");
        }
        return clientes.saveAndFlush(new Cliente(d.tipoDocumento(), numero, d.nombre().trim(), d.telefono()));
    }

    /** Devuelve el cliente con ese documento o lo registra. */
    Cliente obtenerOCrear(Datos d) {
        String numero = d.numeroDocumento() == null ? null : d.numeroDocumento().trim();
        return clientes.findByTipoDocumentoAndNumeroDocumento(d.tipoDocumento(), numero)
                .orElseGet(() -> crearEntidad(d));
    }

    @Transactional
    public ClienteVista actualizar(UUID id, String nombre, String telefono, Boolean activo) {
        return actualizar(id, nombre, telefono, activo, null, false);
    }

    /** Edita el cliente; el límite de crédito se cambia si se indica y se quita con {@code quitarLimite}. */
    @Transactional
    public ClienteVista actualizar(UUID id, String nombre, String telefono, Boolean activo, BigDecimal limiteCredito,
                                   boolean quitarLimite) {
        // Bloqueado: guardar reescribe toda la fila, también el saldo que un cobro puede estar cambiando.
        Cliente c = clientes.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Cliente no encontrado"));
        if (quitarLimite) {
            c.setLimiteCredito(null);
        } else if (limiteCredito != null) {
            c.setLimiteCredito(limite(limiteCredito));
        }
        if (nombre != null && !nombre.isBlank()) c.setNombre(nombre.trim());
        c.setTelefono(telefono);
        if (activo != null) c.setActivo(activo);
        return vista(c);
    }

    @Transactional(readOnly = true)
    public ClienteVista consultar(UUID id) {
        return clientes.findById(id).map(this::vista)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Cliente no encontrado"));
    }

    @Transactional(readOnly = true)
    public List<ClienteVista> buscar(String texto) {
        String patron = "%" + (texto == null ? "" : texto.trim().toLowerCase()) + "%";
        List<Cliente> encontrados = clientes.buscar(patron).stream().limit(200).toList();
        java.util.Map<UUID, BigDecimal> deuda = saldos.de(encontrados);
        return encontrados.stream().map(c -> ClienteVista.de(c, deuda.get(c.getId()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean enUso(String lista, String codigo) {
        return switch (lista) {
            case ListasValores.TIPO_DOCUMENTO -> clientes.existsByTipoDocumento(codigo);
            case ListasValores.MEDIO_PAGO -> pagos.existsByMedioPago(codigo) || reportes.usaMedio(codigo);
            default -> false;
        };
    }
}
