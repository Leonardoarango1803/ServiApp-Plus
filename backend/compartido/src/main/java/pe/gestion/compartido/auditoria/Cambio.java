package pe.gestion.compartido.auditoria;

/**
 * Un campo que cambió en una acción auditada. Un campo secreto solo dice que cambió: nunca lleva sus valores.
 */
public record Cambio(String campo, Object antes, Object despues, boolean secreto) {

    public static Cambio de(String campo, Object antes, Object despues) {
        return new Cambio(campo, antes, despues, false);
    }

    public static Cambio secreto(String campo) {
        return new Cambio(campo, null, null, true);
    }
}
