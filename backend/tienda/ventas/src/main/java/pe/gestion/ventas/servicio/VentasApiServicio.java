package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaSinRegistroRepositorio;
import pe.gestion.ventas.datos.VentaSinRegistro;

@Service
class VentasApiServicio implements VentasApi {

    private final ModoVentas modo;
    private final ReportesDiariosServicio reportes;
    private final VentaSinRegistroRepositorio sinRegistro;
    private final SedeConsulta sedes;
    private final ListasValores listas;

    @PersistenceContext
    private EntityManager em;

    private final VentasServicio ventas;
    private final ClientesServicio clientes;
    private final pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio clientesRepo;

    VentasApiServicio(ModoVentas modo, ReportesDiariosServicio reportes, VentaSinRegistroRepositorio sinRegistro,
                      SedeConsulta sedes, ListasValores listas, VentasServicio ventas, ClientesServicio clientes,
                      pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio clientesRepo) {
        this.ventas = ventas;
        this.clientes = clientes;
        this.clientesRepo = clientesRepo;
        this.modo = modo;
        this.reportes = reportes;
        this.sinRegistro = sinRegistro;
        this.sedes = sedes;
        this.listas = listas;
    }

    @Override
    public String modo(UUID sedeId) {
        return modo.modo(sedeId);
    }

    @Override
    @Transactional
    public void aportarCierre(UUID sedeId, LocalDate fecha, Map<String, BigDecimal> montos, UUID sesionId) {
        reportes.aportarCierre(sedeId, fecha, montos, sesionId);
    }

    @Override
    @Transactional
    public void registrarVentaSinRegistro(UUID sedeId, LocalDate fecha, String medioPago, BigDecimal monto,
                                          UUID sesionId) {
        if (monto == null || monto.signum() <= 0) {
            throw ErrorNegocio.validacion("ventaSinRegistro", "El monto de la venta sin registro debe ser mayor que cero");
        }
        listas.activoRequerido(ListasValores.MEDIO_PAGO, medioPago, "medioPago");
        sinRegistro.save(new VentaSinRegistro(sedes.resolverParaEscribir(sedeId), fecha, medioPago, monto, sesionId));
    }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<LineaVendida> lineasVendidas(LocalDate desde, LocalDate hasta, UUID sedeId,
                                             Collection<UUID> productoIds, Collection<String> canales) {
        boolean todos = productoIds == null || productoIds.isEmpty();
        boolean todosCanales = canales == null || canales.isEmpty();
        // Se leen todas las líneas de las ventas que tienen algún producto pedido, porque el cupón se reparte entre
        // todas las líneas de la venta.
        String sql = """
                SELECT v.id, (v.fecha_hora AT TIME ZONE 'America/Lima')::date, v.sede_id, l.producto_id, l.cantidad,
                       l.precio_unitario, l.descuento, v.descuento_cupon, l.promocion_id, v.movimiento_id,
                       v.canal, v.cupon_id
                  FROM venta v JOIN venta_linea l ON l.venta_id = v.id
                 WHERE v.estado <> 'ANULADA'
                   AND (v.fecha_hora AT TIME ZONE 'America/Lima')::date BETWEEN :desde AND :hasta
                   AND (CAST(:sede AS uuid) IS NULL OR v.sede_id = CAST(:sede AS uuid))
                """ + (todos ? "" : """
                   AND v.id IN (SELECT x.venta_id FROM venta_linea x WHERE x.producto_id IN (:productos))
                """) + (todosCanales ? "" : " AND v.canal IN (:canales)") + " ORDER BY v.fecha_hora, v.id, l.id";
        var q = em.createNativeQuery(sql)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .setParameter("sede", sedeId == null ? null : sedeId.toString());
        if (!todos) q.setParameter("productos", productoIds);
        if (!todosCanales) q.setParameter("canales", canales);
        List<Object[]> filas = q.getResultList();

        List<LineaVendida> resultado = new ArrayList<>();
        int i = 0;
        while (i < filas.size()) {
            UUID venta = (UUID) filas.get(i)[0];
            int fin = i;
            while (fin < filas.size() && venta.equals(filas.get(fin)[0])) fin++;
            List<Object[]> deVenta = filas.subList(i, fin);
            List<BigDecimal> brutos = new ArrayList<>();
            List<BigDecimal> netos = new ArrayList<>();
            for (Object[] f : deVenta) {
                BigDecimal bruto = ((BigDecimal) f[4]).multiply((BigDecimal) f[5]).setScale(2, java.math.RoundingMode.HALF_UP);
                brutos.add(bruto);
                netos.add(bruto.subtract((BigDecimal) f[6]));
            }
            List<BigDecimal> cupon = Prorrateo.repartir((BigDecimal) deVenta.get(0)[7], netos);
            for (int k = 0; k < deVenta.size(); k++) {
                Object[] f = deVenta.get(k);
                UUID producto = (UUID) f[3];
                if (!todos && !productoIds.contains(producto)) continue;
                resultado.add(new LineaVendida(venta, (f[1] instanceof LocalDate d ? d : ((java.sql.Date) f[1]).toLocalDate()), (UUID) f[2], producto,
                        (BigDecimal) f[4], (BigDecimal) f[5], brutos.get(k), (BigDecimal) f[6], cupon.get(k),
                        (UUID) f[8], (UUID) f[9], (String) f[10], (UUID) f[11]));
            }
            i = fin;
        }
        return resultado;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public VentaPedido registrarDePedido(PedidoVenta pedido) {
        if (!pe.gestion.compartido.seguridad.UsuarioActual.permisos().contains("VENTAS:CREAR")) {
            throw pe.gestion.compartido.error.ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO",
                    "Entregar un pedido registra una venta y requiere el permiso VENTAS:CREAR");
        }
        VentasServicio.VentaVista v = ventas.registrarDePedido(pedido);
        return new VentaPedido(v.id(), v.numero(), v.total());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteContacto> clientesPorTelefono(String telefono) {
        String digitos = telefono == null ? "" : telefono.replaceAll("\\D", "");
        if (digitos.length() < 9) {
            return List.of();
        }
        String ultimos = digitos.substring(digitos.length() - 9);
        @SuppressWarnings("unchecked")
        List<java.util.UUID> ids = em.createNativeQuery("SELECT id FROM cliente WHERE activo AND telefono IS NOT NULL "
                + "AND right(regexp_replace(telefono, '\\D', '', 'g'), 9) = :u ORDER BY nombre", java.util.UUID.class)
                .setParameter("u", ultimos).getResultList();
        return ids.stream().map(clientesRepo::findById).flatMap(java.util.Optional::stream)
                .map(VentasApiServicio::contacto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<ResumenCliente> resumenCliente(UUID clienteId) {
        return clientesRepo.findById(clienteId).map(c -> {
            // Con un usuario limitado, solo las ventas de sus sedes.
            java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(null);
            var consulta = visibles.isPresent()
                    ? em.createQuery("select v from Venta v where v.clienteId = ?1 and v.sedeId in ?2 "
                            + "order by v.fechaHora desc", pe.gestion.ventas.datos.Venta.class)
                            .setParameter(1, clienteId).setParameter(2, visibles.get())
                    : em.createQuery("select v from Venta v where v.clienteId = ?1 "
                            + "order by v.fechaHora desc", pe.gestion.ventas.datos.Venta.class)
                            .setParameter(1, clienteId);
            List<pe.gestion.ventas.datos.Venta> encontradas = visibles.isPresent() && visibles.get().isEmpty()
                    ? List.of() : consulta.setMaxResults(5).getResultList();
            List<VentaResumen> ultimas = encontradas.stream()
                    .map(v -> new VentaResumen(v.getId(), v.getNumero(), v.getFechaHora(), v.getTotal(), v.getEstado(),
                            v.getCanal())).toList();
            return new ResumenCliente(contacto(c), c.getSaldo(), ultimas);
        });
    }

    @Override
    @Transactional
    public ClienteContacto crearCliente(String tipoDocumento, String numeroDocumento, String nombre, String telefono) {
        ClientesServicio.ClienteVista v = clientes.crear(new ClientesServicio.Datos(tipoDocumento, numeroDocumento,
                nombre, telefono));
        return new ClienteContacto(v.id(), v.nombre(), v.tipoDocumento(), v.numeroDocumento(), v.telefono());
    }

    private static ClienteContacto contacto(pe.gestion.ventas.datos.Cliente c) {
        return new ClienteContacto(c.getId(), c.getNombre(), c.getTipoDocumento(), c.getNumeroDocumento(),
                c.getTelefono());
    }

    @Override
    public java.util.Optional<String> estadoVenta(UUID ventaId) {
        try {
            return java.util.Optional.of(ventas.consultar(ventaId).estado());
        } catch (pe.gestion.compartido.error.ErrorNegocio e) {
            return java.util.Optional.empty();
        }
    }
}
