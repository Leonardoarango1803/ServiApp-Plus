package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.servicio.CatalogoFuentes;

/** Cambio reportes-personalizados, tarea 1.2: verificación de las fuentes al arrancar. */
class CatalogoFuentesTest {

    record Fuente(String codigo, String vista, String campoFecha, List<Campo> campos) implements FuenteReporte {
        public String nombre() { return codigo; }
        public String grupo() { return "Prueba"; }
        public String modulo() { return "VENTAS"; }
        public String permiso() { return "VENTAS:VER"; }
    }

    static final Campo FECHA = new Campo("fecha", "Fecha", FuenteReporte.FECHA, "fecha");
    static final Campo MONTO = new Campo("monto", "Monto", FuenteReporte.DINERO, "monto");

    @Test
    void fuentesBienDeclaradas() {
        assertThat(CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "fecha", List.of(FECHA, MONTO)),
                new Fuente("B", "rpt_b", "fecha", List.of(FECHA))))).containsKeys("A", "B");
    }

    @Test
    void fuentesMalDeclaradas() {
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "fecha", List.of(FECHA)),
                new Fuente("A", "rpt_b", "fecha", List.of(FECHA))))).hasMessageContaining("repetida");
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "fecha",
                List.of(FECHA, new Campo("x", "X", FuenteReporte.TEXTO, "x; drop table venta"))))))
                .hasMessageContaining("Columna no válida");
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt a", "fecha", List.of(FECHA)))))
                .hasMessageContaining("Vista no válida");
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "monto",
                List.of(FECHA, MONTO))))).hasMessageContaining("fecha principal");
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "fecha",
                List.of(FECHA, FECHA))))).hasMessageContaining("repetido");
        assertThatThrownBy(() -> CatalogoFuentes.verificar(List.of(new Fuente("A", "rpt_a", "fecha",
                List.of(FECHA, new Campo("m", "M", "MONEDA", "m")))))).hasMessageContaining("Tipo");
    }
}
