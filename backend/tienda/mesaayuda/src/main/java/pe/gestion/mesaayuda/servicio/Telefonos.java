package pe.gestion.mesaayuda.servicio;

/** Teléfonos en E.164: el {@code wa_id} de WhatsApp viene sin "+" y un celular peruano de 9 dígitos recibe +51. */
public final class Telefonos {

    private Telefonos() {}

    /** E.164 del teléfono, o nulo si no tiene entre 8 y 15 dígitos. */
    public static String normalizar(String telefono) {
        if (telefono == null) return null;
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.length() == 9 && digitos.startsWith("9")) {
            digitos = "51" + digitos;
        }
        if (digitos.length() < 8 || digitos.length() > 15) return null;
        return "+" + digitos;
    }
}
