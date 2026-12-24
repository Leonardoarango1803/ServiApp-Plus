package pe.gestion.tiendaweb.servicio;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.PedidosWebConsulta;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;

/** Pedidos web por teléfono y por número para la mesa de ayuda. */
@Service
class ConsultaPedidosWeb implements PedidosWebConsulta {

    private final PedidoRepositorio pedidos;

    @PersistenceContext
    private EntityManager em;

    ConsultaPedidosWeb(PedidoRepositorio pedidos) {
        this.pedidos = pedidos;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PedidoResumen> porTelefono(String telefono, int limite) {
        if (telefono == null) return List.of();
        return em.createQuery("select p from TWPedidoWeb p where p.clienteTelefono = ?1 order by p.registradoEn desc",
                        PedidoWeb.class)
                .setParameter(1, telefono).setMaxResults(Math.max(1, Math.min(limite, 50))).getResultList().stream()
                .map(ConsultaPedidosWeb::resumen).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PedidoResumen> porNumero(String numero) {
        long n = Pedidos.numero(numero);
        return n < 0 ? Optional.empty() : pedidos.findByNumero(n).map(ConsultaPedidosWeb::resumen);
    }

    private static PedidoResumen resumen(PedidoWeb p) {
        return new PedidoResumen(p.numeroTexto(), p.estado, p.total, p.clienteNombre, p.clienteTelefono,
                p.registradoEn);
    }
}
