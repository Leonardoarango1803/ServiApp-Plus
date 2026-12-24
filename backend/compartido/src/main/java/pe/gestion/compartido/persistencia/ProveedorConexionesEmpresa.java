package pe.gestion.compartido.persistencia;

import java.util.UUID;

import javax.sql.DataSource;

import org.hibernate.engine.jdbc.connections.spi.AbstractDataSourceBasedMultiTenantConnectionProviderImpl;

/** Entrega a Hibernate el DataSource de la empresa indicada por el identificador de tenant. */
public class ProveedorConexionesEmpresa extends AbstractDataSourceBasedMultiTenantConnectionProviderImpl<String> {

    private final transient DataSource cualquiera;
    private final transient FuentesDatosEmpresa fuentes;

    public ProveedorConexionesEmpresa(DataSource cualquiera, FuentesDatosEmpresa fuentes) {
        this.cualquiera = cualquiera;
        this.fuentes = fuentes;
    }

    @Override
    protected DataSource selectAnyDataSource() {
        return cualquiera;
    }

    @Override
    protected DataSource selectDataSource(String empresa) {
        if (ResolutorEmpresaActual.NINGUNA.equals(empresa)) {
            throw new IllegalStateException("Operación de empresa sin empresa seleccionada");
        }
        return fuentes.de(UUID.fromString(empresa));
    }
}
