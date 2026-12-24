package pe.gestion.notificaciones.envios;

/** Destinos enmascarados para registros y consultas: no se muestran completos fuera de su dueño. */
public final class Enmascarado {

    private Enmascarado() {}

    /** {@code rosa@dominio.pe} → {@code ro***@dominio.pe}. */
    public static String correo(String correo) {
        if (correo == null || correo.isBlank()) return null;
        int arroba = correo.indexOf('@');
        if (arroba <= 0) return "***";
        String usuario = correo.substring(0, arroba);
        return usuario.substring(0, Math.min(2, usuario.length())) + "***" + correo.substring(arroba);
    }

    /** {@code +51987654321} → {@code +51 98*****21}. */
    public static String telefono(String telefono) {
        if (telefono == null || telefono.isBlank()) return null;
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.startsWith("51") && digitos.length() == 11) digitos = digitos.substring(2);
        if (digitos.length() < 5) return "***";
        return "+51 " + digitos.substring(0, 2) + "*".repeat(digitos.length() - 4) + digitos.substring(digitos.length() - 2);
    }
}
