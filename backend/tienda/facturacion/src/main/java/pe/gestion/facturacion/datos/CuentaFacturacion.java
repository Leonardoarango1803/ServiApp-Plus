package pe.gestion.facturacion.datos;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Cuenta de la empresa con un proveedor de facturación, en modo PRUEBA o PRODUCCION. */
@Entity(name = "CuentaFacturacion")
@Table(name = "cuenta_facturacion")
public class CuentaFacturacion {

    public static final String PRUEBA = "PRUEBA";
    public static final String PRODUCCION = "PRODUCCION";

    @Id
    public UUID id = UUID.randomUUID();
    public String proveedor;
    public String modo;
    /** JSON de las credenciales cifrado; nulo al eliminar la cuenta. */
    public String credenciales;
    /** Cada credencial como "••••" y sus últimos 4 caracteres. */
    @JdbcTypeCode(SqlTypes.JSON)
    public Map<String, String> mascara = new LinkedHashMap<>();
    public boolean activa;
    public OffsetDateTime verificadaEn;
    public OffsetDateTime pruebaVerificadaEn;
    public String verificacionError;
    public boolean eliminada;
    public UUID creadoPor;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
    public OffsetDateTime modificadoEn;
    @Version
    public long version;
}
