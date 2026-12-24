package pe.gestion.compartido.respaldo;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Function;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Cifrado por flujo con AES-256-GCM en segmentos de 64 KiB, para archivos grandes sin cargarlos en memoria.
 *
 * <p>Cabecera en claro: {@code GRSP}, versión, largo e id de la clave y un prefijo aleatorio de 7 bytes. Cada segmento
 * lleva una marca de último, su largo y el texto cifrado con su etiqueta; su IV es el prefijo, el número de segmento y
 * la marca, y la cabecera va como dato autenticado. Así se detecta cualquier byte alterado, segmentos reordenados o un
 * archivo truncado.
 */
public final class CifradoFlujo {

    private static final byte[] MAGIA = "GRSP".getBytes(StandardCharsets.US_ASCII);
    private static final int VERSION = 1;
    private static final int SEGMENTO = 64 * 1024;
    private static final int ETIQUETA = 16;
    private static final int PREFIJO = 7;
    private static final SecureRandom AZAR = new SecureRandom();

    private CifradoFlujo() {}

    /**
     * El contenido no es un respaldo íntegro: formato desconocido, truncado, alterado o con datos de más. Otros
     * {@link IOException} (lectura del disco, clave que no se tiene) no dicen nada del archivo en sí.
     */
    public static final class Danado extends IOException {
        public Danado(String mensaje) {
            super(mensaje);
        }

        public Danado(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    /** Id corto y estable de una clave: los primeros 8 bytes de su SHA-256, en hexadecimal. */
    public static String idDe(SecretKey clave) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(clave.getEncoded());
            return HexFormat.of().formatHex(h, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] iv(byte[] prefijo, int segmento, boolean ultimo) {
        return ByteBuffer.allocate(12).put(prefijo).putInt(segmento).put((byte) (ultimo ? 1 : 0)).array();
    }

    /** Envuelve el destino: lo que se escriba sale cifrado. Cerrar el flujo escribe el último segmento y cierra el destino. */
    public static OutputStream cifrar(OutputStream destino, SecretKey clave) throws IOException {
        String id = idDe(clave);
        byte[] idBytes = id.getBytes(StandardCharsets.US_ASCII);
        byte[] prefijo = new byte[PREFIJO];
        AZAR.nextBytes(prefijo);
        ByteArrayOutputStream cab = new ByteArrayOutputStream();
        cab.write(MAGIA);
        cab.write(VERSION);
        cab.write(idBytes.length);
        cab.write(idBytes);
        cab.write(prefijo);
        byte[] cabecera = cab.toByteArray();
        destino.write(cabecera);
        return new Cifrador(destino, clave, cabecera, prefijo);
    }

    private static final class Cifrador extends FilterOutputStream {
        private final SecretKey clave;
        private final byte[] cabecera;
        private final byte[] prefijo;
        private final byte[] buffer = new byte[SEGMENTO];
        private int lleno;
        private int segmento;
        private boolean cerrado;

        Cifrador(OutputStream destino, SecretKey clave, byte[] cabecera, byte[] prefijo) {
            super(destino);
            this.clave = clave;
            this.cabecera = cabecera;
            this.prefijo = prefijo;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int desde, int largo) throws IOException {
            while (largo > 0) {
                if (lleno == SEGMENTO) {
                    emitir(false); // hay más datos: el segmento lleno no es el último
                }
                int n = Math.min(largo, SEGMENTO - lleno);
                System.arraycopy(b, desde, buffer, lleno, n);
                lleno += n;
                desde += n;
                largo -= n;
            }
        }

        private void emitir(boolean ultimo) throws IOException {
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(128, iv(prefijo, segmento, ultimo)));
                c.updateAAD(cabecera);
                byte[] cifrado = c.doFinal(buffer, 0, lleno);
                out.write(ultimo ? 1 : 0);
                out.write(ByteBuffer.allocate(4).putInt(cifrado.length).array());
                out.write(cifrado);
            } catch (GeneralSecurityException e) {
                throw new IOException("No se pudo cifrar", e);
            }
            segmento++;
            lleno = 0;
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            if (cerrado) return;
            cerrado = true;
            try {
                emitir(true);
            } finally {
                out.close();
            }
        }
    }

    /** Lee la cabecera y devuelve el id de la clave con que se cifró. */
    public static String idClave(InputStream origen) throws IOException {
        DataInputStream in = new DataInputStream(origen);
        byte[] magia = new byte[MAGIA.length];
        in.readFully(magia);
        if (!Arrays.equals(magia, MAGIA) || in.readUnsignedByte() != VERSION) {
            throw new IOException("El archivo no es un respaldo cifrado reconocido");
        }
        byte[] id = new byte[in.readUnsignedByte()];
        in.readFully(id);
        return new String(id, StandardCharsets.US_ASCII);
    }

    /**
     * Envuelve un archivo cifrado: devuelve el contenido en claro. La clave se elige por el id de la cabecera; si no se
     * conoce, o si el contenido fue alterado o truncado, la lectura falla con {@link IOException}.
     */
    public static InputStream descifrar(InputStream origen, Function<String, Optional<SecretKey>> claves)
            throws IOException {
        try {
            return descifrarCabecera(new DataInputStream(origen), claves);
        } catch (EOFException e) {
            throw new Danado("El respaldo está incompleto");
        }
    }

    private static InputStream descifrarCabecera(DataInputStream in, Function<String, Optional<SecretKey>> claves)
            throws IOException {
        ByteArrayOutputStream cab = new ByteArrayOutputStream();
        byte[] magia = new byte[MAGIA.length];
        in.readFully(magia);
        int version = in.readUnsignedByte();
        if (!Arrays.equals(magia, MAGIA) || version != VERSION) {
            throw new Danado("El archivo no es un respaldo cifrado reconocido");
        }
        int largoId = in.readUnsignedByte();
        byte[] id = new byte[largoId];
        in.readFully(id);
        byte[] prefijo = new byte[PREFIJO];
        in.readFully(prefijo);
        cab.write(magia);
        cab.write(version);
        cab.write(largoId);
        cab.write(id);
        cab.write(prefijo);
        String idClave = new String(id, StandardCharsets.US_ASCII);
        SecretKey clave = claves.apply(idClave)
                .orElseThrow(() -> new IOException("No se tiene la clave " + idClave + " con que se cifró el respaldo"));
        return new Descifrador(in, clave, cab.toByteArray(), prefijo);
    }

    private static final class Descifrador extends InputStream {
        private final DataInputStream in;
        private final SecretKey clave;
        private final byte[] cabecera;
        private final byte[] prefijo;
        private byte[] actual = new byte[0];
        private int pos;
        private int segmento;
        private boolean terminado;

        Descifrador(DataInputStream in, SecretKey clave, byte[] cabecera, byte[] prefijo) {
            this.in = in;
            this.clave = clave;
            this.cabecera = cabecera;
            this.prefijo = prefijo;
        }

        private boolean siguiente() throws IOException {
            while (pos >= actual.length) {
                if (terminado) return false;
                int marca;
                try {
                    marca = in.readUnsignedByte();
                } catch (EOFException e) {
                    throw new Danado("El respaldo está incompleto");
                }
                if (marca > 1) throw new Danado("El respaldo está dañado");
                int largo = in.readInt();
                if (largo < ETIQUETA || largo > SEGMENTO + ETIQUETA) throw new Danado("El respaldo está dañado");
                byte[] cifrado = new byte[largo];
                try {
                    in.readFully(cifrado);
                } catch (EOFException e) {
                    throw new Danado("El respaldo está incompleto");
                }
                boolean ultimo = marca == 1;
                try {
                    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                    c.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(128, iv(prefijo, segmento, ultimo)));
                    c.updateAAD(cabecera);
                    actual = c.doFinal(cifrado);
                } catch (GeneralSecurityException e) {
                    throw new Danado("El respaldo fue alterado o la clave no corresponde", e);
                }
                pos = 0;
                segmento++;
                if (ultimo) {
                    terminado = true;
                    if (in.read() != -1) throw new Danado("El respaldo tiene datos después de su fin");
                }
            }
            return true;
        }

        @Override
        public int read() throws IOException {
            if (!siguiente()) return -1;
            return actual[pos++] & 0xff;
        }

        @Override
        public int read(byte[] b, int desde, int largo) throws IOException {
            if (largo == 0) return 0;
            if (!siguiente()) return -1;
            int n = Math.min(largo, actual.length - pos);
            System.arraycopy(actual, pos, b, desde, n);
            pos += n;
            return n;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}
