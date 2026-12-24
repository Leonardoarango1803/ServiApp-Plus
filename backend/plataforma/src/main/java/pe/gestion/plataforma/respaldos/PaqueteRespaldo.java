package pe.gestion.plataforma.respaldos;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.respaldo.TablasBase;

/**
 * Formato del respaldo: un ZIP con {@code manifiesto.json} (versión de migraciones, tablas con sus columnas en orden de
 * carga y secuencias), {@code datos/<tabla>.csv}, {@code archivos/<ruta>} y al final {@code conteos.json} (filas por
 * tabla y archivos con su tamaño). Se escribe y se lee por flujo, sin cargarlo en memoria.
 */
@Component
public class PaqueteRespaldo {

    public static final int FORMATO = 1;
    static final String MANIFIESTO = "manifiesto.json";
    static final String CONTEOS = "conteos.json";
    static final String DATOS = "datos/";
    static final String ARCHIVOS = "archivos/";

    public record TablaInfo(String nombre, List<String> columnas) {}

    public record Manifiesto(int formato, UUID empresaId, String ruc, String version, OffsetDateTime fecha,
                             List<TablaInfo> tablas, List<TablasBase.Secuencia> secuencias) {}

    public record Conteos(Map<String, Long> filas, Map<String, Long> archivos) {}

    public record Resultado(String version, Map<String, Long> filas, int archivos, long tamanoArchivos) {}

    /** Lo que se hace con cada parte del respaldo al leerlo, en el orden en que viene. */
    public interface Lector {
        void manifiesto(Manifiesto m) throws IOException, SQLException;

        void tabla(TablaInfo tabla, InputStream csv) throws IOException, SQLException;

        void archivo(String ruta, InputStream contenido) throws IOException;

        void conteos(Conteos c) throws IOException, SQLException;
    }

    private final AdministradorBasesDatos bd;
    private final AlmacenArchivos archivos;
    private final ObjectMapper mapper;

    PaqueteRespaldo(AdministradorBasesDatos bd, AlmacenArchivos archivos, ObjectMapper mapper) {
        this.bd = bd;
        this.archivos = archivos;
        this.mapper = mapper;
    }

    /** Versión de migraciones de la base: la última aplicada con éxito. */
    static String versionEsquema(Connection c) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT version FROM " + TablasBase.HISTORIAL_MIGRACIONES
                     + " WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    /** Escribe el respaldo de la empresa en el destino; no lo cierra. */
    public Resultado escribir(UUID empresaId, String ruc, String nombreBd, OutputStream destino)
            throws IOException, SQLException {
        ZipOutputStream zip = new ZipOutputStream(sinCierre(destino));
        Map<String, Long> filas = new LinkedHashMap<>();
        String version;
        try (Connection c = bd.conectar(nombreBd)) {
            TablasBase.abrirFoto(c);
            try {
                Map<String, TablasBase.Tabla> tablas = new LinkedHashMap<>();
                TablasBase.tablas(c).forEach(t -> tablas.put(t.nombre(), t));
                List<String> orden = TablasBase.ordenCarga(c, tablas.keySet());
                version = versionEsquema(c);
                List<TablaInfo> info = orden.stream().map(n -> new TablaInfo(n, tablas.get(n).columnas())).toList();
                Manifiesto m = new Manifiesto(FORMATO, empresaId, ruc, version, OffsetDateTime.now(), info,
                        TablasBase.secuencias(c));
                zip.putNextEntry(new ZipEntry(MANIFIESTO));
                zip.write(mapper.writeValueAsBytes(m));
                zip.closeEntry();
                for (TablaInfo t : info) {
                    zip.putNextEntry(new ZipEntry(DATOS + t.nombre() + ".csv"));
                    filas.put(t.nombre(), TablasBase.exportar(c, t.nombre(), t.columnas(), sinCierre(zip)));
                    zip.closeEntry();
                }
            } finally {
                c.rollback();
            }
        }
        Map<String, Long> listaArchivos = new LinkedHashMap<>();
        long total = 0;
        for (String ruta : archivos.listar(empresaId)) {
            byte[] contenido = archivos.abrir(ruta).orElse(null);
            if (contenido == null) continue; // borrado mientras se respaldaba
            zip.putNextEntry(new ZipEntry(ARCHIVOS + ruta));
            zip.write(contenido);
            zip.closeEntry();
            listaArchivos.put(ruta, (long) contenido.length);
            total += contenido.length;
        }
        zip.putNextEntry(new ZipEntry(CONTEOS));
        zip.write(mapper.writeValueAsBytes(new Conteos(filas, listaArchivos)));
        zip.closeEntry();
        zip.finish();
        return new Resultado(version, filas, listaArchivos.size(), total);
    }

    /** Recorre el respaldo en claro y entrega cada parte al lector. */
    public void leer(InputStream claro, Lector lector) throws IOException, SQLException {
        ZipInputStream zip = new ZipInputStream(claro);
        Manifiesto manifiesto = null;
        Map<String, TablaInfo> tablas = new LinkedHashMap<>();
        boolean conteos = false;
        ZipEntry e;
        while ((e = zip.getNextEntry()) != null) {
            String nombre = e.getName();
            if (MANIFIESTO.equals(nombre)) {
                manifiesto = mapper.readValue(zip.readAllBytes(), Manifiesto.class);
                if (manifiesto.formato() != FORMATO) {
                    throw new IOException("Formato de respaldo no soportado: " + manifiesto.formato());
                }
                manifiesto.tablas().forEach(t -> tablas.put(t.nombre(), t));
                lector.manifiesto(manifiesto);
            } else if (manifiesto == null) {
                throw new IOException("El respaldo no empieza con su manifiesto");
            } else if (nombre.startsWith(DATOS) && nombre.endsWith(".csv")) {
                String tabla = nombre.substring(DATOS.length(), nombre.length() - 4);
                TablaInfo t = tablas.get(tabla);
                if (t == null) throw new IOException("Tabla fuera del manifiesto: " + tabla);
                lector.tabla(t, sinCierre(zip));
            } else if (nombre.startsWith(ARCHIVOS)) {
                lector.archivo(nombre.substring(ARCHIVOS.length()), sinCierre(zip));
            } else if (CONTEOS.equals(nombre)) {
                lector.conteos(mapper.readValue(zip.readAllBytes(), Conteos.class));
                conteos = true;
            }
        }
        if (!conteos) throw new IOException("El respaldo está incompleto: falta su resumen");
    }

    /** Lee solo el manifiesto (primera entrada). */
    public Manifiesto manifiesto(InputStream claro) throws IOException {
        ZipInputStream zip = new ZipInputStream(claro);
        ZipEntry e = zip.getNextEntry();
        if (e == null || !MANIFIESTO.equals(e.getName())) throw new IOException("El respaldo no tiene manifiesto");
        return mapper.readValue(zip.readAllBytes(), Manifiesto.class);
    }

    static List<String> nombres(List<TablaInfo> tablas) {
        List<String> n = new ArrayList<>();
        tablas.forEach(t -> n.add(t.nombre()));
        return n;
    }

    static OutputStream sinCierre(OutputStream out) {
        return new FilterOutputStream(out) {
            @Override
            public void write(byte[] b, int desde, int largo) throws IOException {
                out.write(b, desde, largo);
            }

            @Override
            public void close() throws IOException {
                out.flush();
            }
        };
    }

    static InputStream sinCierre(InputStream in) {
        return new FilterInputStream(in) {
            @Override
            public void close() {
                // la entrada del ZIP la cierra quien recorre el paquete
            }
        };
    }
}
