package pe.gestion.catalogo.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Foto de un producto; la primera en orden es la principal. */
@Entity
@Table(name = "producto_foto")
public class ProductoFoto {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID productoId;
    private int orden;
    private String tipo;
    private int tamano;
    private int ancho;
    private int alto;
    private String ruta;
    private String sha256;

    protected ProductoFoto() {}

    public ProductoFoto(UUID productoId, int orden, String tipo, int tamano, int ancho, int alto, String ruta,
                        String sha256) {
        this.productoId = productoId;
        this.orden = orden;
        this.tipo = tipo;
        this.tamano = tamano;
        this.ancho = ancho;
        this.alto = alto;
        this.ruta = ruta;
        this.sha256 = sha256;
    }

    public UUID getId() { return id; }
    public UUID getProductoId() { return productoId; }
    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }
    public String getTipo() { return tipo; }
    public int getTamano() { return tamano; }
    public int getAncho() { return ancho; }
    public int getAlto() { return alto; }
    public String getRuta() { return ruta; }
    public String getSha256() { return sha256; }
}
