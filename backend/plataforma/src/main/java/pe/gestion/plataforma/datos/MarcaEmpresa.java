package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Marca de la empresa: nombre comercial y logo, ambos opcionales. Es una sola fila, creada por la migración. */
@Entity
@Table(name = "marca_empresa")
public class MarcaEmpresa {

    public static final short ID = 1;

    @Id
    private short id = ID;
    private String nombreComercial;
    private String logoRuta;
    private String logoTipo;
    private String logoSha256;
    private OffsetDateTime modificadoEn = OffsetDateTime.now();

    protected MarcaEmpresa() {}

    @PreUpdate
    void alModificar() { modificadoEn = OffsetDateTime.now(); }

    public String getNombreComercial() { return nombreComercial; }
    public void setNombreComercial(String nombreComercial) { this.nombreComercial = nombreComercial; }
    public String getLogoRuta() { return logoRuta; }
    public String getLogoTipo() { return logoTipo; }
    public String getLogoSha256() { return logoSha256; }

    /** Cambia el logo; los tres valores nulos lo quitan. */
    public void setLogo(String ruta, String tipo, String sha256) {
        this.logoRuta = ruta;
        this.logoTipo = tipo;
        this.logoSha256 = sha256;
    }
}
