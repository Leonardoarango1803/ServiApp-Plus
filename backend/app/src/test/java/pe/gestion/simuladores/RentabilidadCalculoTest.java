package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;

import pe.gestion.simuladores.calculo.Rentabilidad;
import pe.gestion.simuladores.calculo.Rentabilidad.Grupo;
import pe.gestion.simuladores.calculo.Rentabilidad.Linea;
import pe.gestion.compartido.exportacion.Csv;
import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.compartido.exportacion.Xlsx;

/** Cambio simuladores, tareas 2.1 y 2.3: cálculo de la rentabilidad y archivos exportados. */
class RentabilidadCalculoTest {

    static BigDecimal d(String v) { return new BigDecimal(v); }

    static final Grupo POLO = new Grupo(UUID.randomUUID(), "POLO", "Polo");
    static final Grupo GORRA = new Grupo(UUID.randomUUID(), "GORRA", "Gorra");

    @Test
    void poloConPromocionYCupon() {
        Rentabilidad.Resultado r = Rentabilidad.calcular(List.of(
                new Linea(POLO, d("6"), d("240"), d("36"), d("12"), d("132")),
                new Linea(POLO, d("4"), d("160"), d("24"), d("8"), d("88"))), Rentabilidad.MARGEN);
        Rentabilidad.Fila f = r.filas().get(0);
        assertThat(f.unidades()).isEqualByComparingTo("10");
        assertThat(f.ventaBruta()).isEqualByComparingTo("400.00");
        assertThat(f.ventaNeta()).isEqualByComparingTo("320.00");
        assertThat(f.costo()).isEqualByComparingTo("220.00");
        assertThat(f.margen()).isEqualByComparingTo("100.00");
        assertThat(f.margenVenta()).isEqualByComparingTo("31.25");
        assertThat(f.margenCosto()).isEqualByComparingTo("45.45");
        assertThat(f.participacion()).isEqualByComparingTo("100.00");
        assertThat(f.posicion()).isEqualTo(1);
    }

    @Test
    void agrupadoPorCategoriaYOrden() {
        Grupo polos = new Grupo(UUID.randomUUID(), null, "Polos");
        Grupo gorras = new Grupo(UUID.randomUUID(), null, "Gorras");
        Grupo sin = new Grupo(null, null, "Sin categoría");
        List<Linea> lineas = List.of(new Linea(gorras, d("2"), d("70"), d("0"), d("0"), d("20")),
                new Linea(polos, d("5"), d("200"), d("0"), d("0"), d("100")),
                new Linea(sin, d("10"), d("10"), d("0"), d("0"), d("10")));
        Rentabilidad.Resultado r = Rentabilidad.calcular(lineas, Rentabilidad.MARGEN);
        assertThat(r.filas()).extracting(Rentabilidad.Fila::nombre).containsExactly("Polos", "Gorras", "Sin categoría");
        assertThat(r.filas().get(0).participacion()).isEqualByComparingTo("66.67");
        assertThat(r.filas().get(1).participacion()).isEqualByComparingTo("33.33");
        assertThat(r.filas().get(2).margenVenta()).isEqualByComparingTo("0");
        assertThat(r.totales().margen()).isEqualByComparingTo("150.00");
        assertThat(Rentabilidad.calcular(lineas, Rentabilidad.UNIDADES).filas().get(0).nombre())
                .isEqualTo("Sin categoría");
        assertThat(Rentabilidad.calcular(lineas, Rentabilidad.MARGEN_PORCENTAJE).filas().get(0).nombre())
                .isEqualTo("Gorras");
    }

    @Test
    void porcentajesNulosSinDivisor() {
        Rentabilidad.Resultado r = Rentabilidad.calcular(List.of(
                new Linea(POLO, d("1"), d("10"), d("10"), d("0"), d("0"))), Rentabilidad.MARGEN);
        assertThat(r.filas().get(0).margenVenta()).isNull();
        assertThat(r.filas().get(0).margenCosto()).isNull();
        assertThat(r.filas().get(0).participacion()).isNull();
        Rentabilidad.Resultado vacio = Rentabilidad.calcular(List.of(), Rentabilidad.MARGEN);
        assertThat(vacio.filas()).isEmpty();
        assertThat(vacio.totales().margen()).isEqualByComparingTo("0");
    }

    static Tabla tabla() {
        return new Tabla("Rentabilidad", List.of("Código", "Nombre", "Margen"),
                List.of(List.of("POLO", "Polo, talla \"M\"", d("100.50")), Arrays.asList("GORRA", null, d("50"))),
                Arrays.asList(null, "Total", d("150.50")));
    }

    @Test
    void csvConBomComasYTotales() {
        byte[] csv = Csv.escribir(tabla());
        assertThat(Arrays.copyOf(csv, 3)).containsExactly((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        String texto = new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
        assertThat(texto.split("\r\n")).containsExactly("Código,Nombre,Margen", "POLO,\"Polo, talla \"\"M\"\"\",100.50",
                "GORRA,,50", ",Total,150.50");
    }

    @Test
    void xlsxConSusPartesYNumeros() throws Exception {
        Map<String, String> partes = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(Xlsx.escribir(tabla())))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                partes.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertThat(partes).containsKeys("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml");
        String hoja = partes.get("xl/worksheets/sheet1.xml");
        assertThat(hoja).contains("<c r=\"C2\"><v>100.50</v></c>", "<c r=\"C4\" s=\"2\"><v>150.50</v></c>",
                "Polo, talla &quot;M&quot;", "<row r=\"4\">");
        assertThat(hoja).doesNotContain("r=\"B3\"");
        assertThat(partes.get("xl/workbook.xml")).contains("name=\"Rentabilidad\"");
    }
}
