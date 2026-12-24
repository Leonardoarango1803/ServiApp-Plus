package pe.gestion.facturacion.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Código de establecimiento SUNAT de una sede (cuatro dígitos; 0000 es el domicilio fiscal). */
@Entity(name = "SedeFacturacion")
@Table(name = "sede_facturacion")
public class SedeFacturacion {

    @Id
    public UUID sedeId;
    public String codigoEstablecimiento;
    public OffsetDateTime modificadoEn = OffsetDateTime.now();
}
