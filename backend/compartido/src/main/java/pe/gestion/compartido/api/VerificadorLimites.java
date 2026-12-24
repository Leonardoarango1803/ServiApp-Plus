package pe.gestion.compartido.api;

import java.util.function.LongSupplier;

/** Verifica los límites cuantitativos del plan de la empresa actual. */
public interface VerificadorLimites {

    String USUARIOS = "USUARIOS";
    String ALMACENES = "ALMACENES";
    String PRODUCTOS = "PRODUCTOS";
    String SEDES = "SEDES";

    /**
     * Lanza un error LIMITE_PLAN si crear un recurso más superaría el límite. La cantidad se cuenta con {@code contar}
     * recién después de tomar el bloqueo del recurso, para que dos creaciones simultáneas no cuenten lo mismo.
     * <p>
     * Los recursos de la base de la empresa ({@link #SEDES}, {@link #ALMACENES}, {@link #PRODUCTOS}) se verifican
     * dentro de la transacción de la empresa que crea el recurso: el bloqueo dura hasta su fin. {@link #USUARIOS} se
     * cuenta en la base de control: quien llama ya tomó ahí su bloqueo y {@code contar} solo devuelve lo contado.
     *
     * @param contar cuenta los recursos existentes antes de crear el nuevo
     */
    void verificar(String recurso, LongSupplier contar);
}
