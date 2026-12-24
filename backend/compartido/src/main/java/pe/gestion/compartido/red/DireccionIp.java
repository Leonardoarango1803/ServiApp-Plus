package pe.gestion.compartido.red;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Direcciones IP literales: lectura sin consultar DNS, redes CIDR y la clave con que cuentan los límites por IP (la
 * IPv4 completa o el prefijo /64 de una IPv6).
 */
public final class DireccionIp {

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]+");

    private DireccionIp() {}

    /** La dirección si el texto es una IP literal; nunca resuelve nombres. */
    public static Optional<InetAddress> literal(String texto) {
        if (texto == null) return Optional.empty();
        String s = texto.strip();
        if (s.startsWith("[") && s.endsWith("]")) s = s.substring(1, s.length() - 1);
        int zona = s.indexOf('%');
        if (zona >= 0) s = s.substring(0, zona);
        boolean v4 = IPV4.matcher(s).matches();
        boolean v6 = !v4 && s.contains(":") && IPV6.matcher(s).matches();
        if (!v4 && !v6) return Optional.empty();
        if (v4) {
            for (String parte : s.split("\\.")) {
                if (Integer.parseInt(parte) > 255) return Optional.empty();
            }
        }
        try {
            return Optional.of(InetAddress.getByName(s));
        } catch (UnknownHostException e) {
            return Optional.empty();
        }
    }

    /**
     * Clave de un límite por IP: la IPv4 tal cual y el prefijo /64 de una IPv6 (una red /64 se asigna entera a un
     * mismo cliente). Lo que no es una IP literal se devuelve sin cambios.
     */
    public static String clave(String ip) {
        Optional<InetAddress> d = literal(ip);
        if (d.isEmpty()) return ip;
        InetAddress a = d.get();
        if (a instanceof Inet6Address) {
            byte[] b = a.getAddress();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i += 2) {
                sb.append(Integer.toHexString(((b[i] & 0xff) << 8) | (b[i + 1] & 0xff))).append(':');
            }
            return sb.append(":/64").toString();
        }
        return a.getHostAddress();
    }

    /** Red CIDR (o una sola dirección) de una lista de proxies confiables. */
    public record Red(byte[] base, int prefijo) {

        /**
         * Lee {@code ip} o {@code ip/prefijo}. Falla con un mensaje claro si no es válida o si es demasiado amplia
         * (menos de /8 en IPv4 o de /32 en IPv6), porque dejaría que cualquiera eligiera su dirección.
         */
        public static Red de(String texto) {
            String s = texto.strip();
            int barra = s.indexOf('/');
            String ip = barra < 0 ? s : s.substring(0, barra);
            InetAddress a = literal(ip).orElseThrow(() -> new IllegalArgumentException(
                    "Proxy confiable inválido: '" + s + "' no es una dirección IP o red CIDR"));
            int max = a instanceof Inet4Address ? 32 : 128;
            int prefijo;
            try {
                prefijo = barra < 0 ? max : Integer.parseInt(s.substring(barra + 1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Proxy confiable inválido: '" + s + "' tiene un prefijo inválido");
            }
            if (prefijo < 0 || prefijo > max) {
                throw new IllegalArgumentException("Proxy confiable inválido: '" + s + "' tiene un prefijo inválido");
            }
            int minimo = a instanceof Inet4Address ? 8 : 32;
            if (prefijo < minimo) {
                throw new IllegalArgumentException("Proxy confiable demasiado amplio: '" + s + "' (mínimo /" + minimo
                        + ")");
            }
            return new Red(a.getAddress(), prefijo);
        }

        public boolean contiene(InetAddress a) {
            byte[] b = a.getAddress();
            if (b.length != base.length) return false;
            int completos = prefijo / 8;
            for (int i = 0; i < completos; i++) {
                if (b[i] != base[i]) return false;
            }
            int resto = prefijo % 8;
            if (resto == 0) return true;
            int mascara = (0xff << (8 - resto)) & 0xff;
            return (b[completos] & mascara) == (base[completos] & mascara);
        }
    }
}
