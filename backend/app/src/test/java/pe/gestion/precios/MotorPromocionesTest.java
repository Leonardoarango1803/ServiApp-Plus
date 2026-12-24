package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.precios.promociones.MotorCupones;
import pe.gestion.precios.promociones.MotorPromociones;
import pe.gestion.precios.promociones.MotorPromociones.Entrada;
import pe.gestion.precios.promociones.MotorPromociones.Escala;
import pe.gestion.precios.promociones.MotorPromociones.Regla;
import pe.gestion.precios.promociones.MotorPromociones.Salida;

/** Cambio precios-y-promociones, tarea 3.1: reglas de promociones y cupones con fechas fijas. */
class MotorPromocionesTest {

    static final UUID CENTRO = UUID.randomUUID();
    static final UUID NORTE = UUID.randomUUID();
    static final UUID ROPA = UUID.randomUUID();
    static final UUID POLOS = UUID.randomUUID();
    static final UUID FERRETERIA = UUID.randomUUID();
    static final UUID LIMPIEZA = UUID.randomUUID();
    static final Map<UUID, UUID> PADRES = Map.of(POLOS, ROPA);
    static final LocalDate MARTES = LocalDate.parse("2027-07-27");
    static final LocalDate MIERCOLES = LocalDate.parse("2027-07-28");
    static final OffsetDateTime AYER = OffsetDateTime.now().minusDays(1);

    static BigDecimal d(String v) { return new BigDecimal(v); }

    static Regla porcentaje(String nombre, String pct, Set<UUID> productos, Set<UUID> categorias, String desde,
                            String hasta) {
        return new Regla(UUID.randomUUID(), nombre, "DESCUENTO", d(pct), null, null, null, LocalDate.parse(desde),
                LocalDate.parse(hasta), null, "ACTIVA", productos, categorias, Set.of(), List.of(), AYER);
    }

    static Regla nxm(UUID producto, int lleva, int paga) {
        return new Regla(UUID.randomUUID(), lleva + "x" + paga, "NXM", null, null, lleva, paga,
                LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"), null, "ACTIVA", Set.of(producto),
                Set.of(), Set.of(), List.of(), AYER);
    }

    static Entrada linea(UUID producto, UUID categoria, String cantidad, String precio) {
        return new Entrada(producto, categoria, d(cantidad), d(precio), null, null, null);
    }

    static Salida una(Entrada l, List<Regla> reglas, UUID sede, LocalDate fecha) {
        return MotorPromociones.resolver(List.of(l), reglas, sede, fecha, PADRES).get(0);
    }

    @Test
    void fiestasPatriasEnPolosConVigencia() {
        Regla fiestas = porcentaje("Fiestas Patrias", "15", Set.of(), Set.of(ROPA), "2027-07-25", "2027-07-29");
        UUID polo = UUID.randomUUID();
        Salida dentro = una(linea(polo, POLOS, "2", "40"), List.of(fiestas), CENTRO, MARTES);
        assertThat(dentro.descuento()).isEqualByComparingTo("12.00");
        assertThat(dentro.origen()).isEqualTo("PROMOCION");
        assertThat(dentro.promocion().nombre()).isEqualTo("Fiestas Patrias");

        Salida fuera = una(linea(polo, POLOS, "2", "40"), List.of(fiestas), CENTRO, LocalDate.parse("2027-07-30"));
        assertThat(fuera.descuento()).isEqualByComparingTo("0");
        assertThat(fuera.origen()).isEqualTo("NINGUNO");
    }

    @Test
    void soloLosMartesYSoloEnSusSedes() {
        Regla martes = new Regla(UUID.randomUUID(), "Martes ferretero", "DESCUENTO", d("10"), null, null, null,
                LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"),
                MotorPromociones.mascara(Set.of(DayOfWeek.TUESDAY)), "ACTIVA", Set.of(), Set.of(FERRETERIA),
                Set.of(CENTRO), List.of(), AYER);
        UUID martillo = UUID.randomUUID();
        assertThat(una(linea(martillo, FERRETERIA, "1", "25"), List.of(martes), CENTRO, MARTES).descuento())
                .isEqualByComparingTo("2.50");
        assertThat(una(linea(martillo, FERRETERIA, "1", "25"), List.of(martes), CENTRO, MIERCOLES).origen())
                .isEqualTo("NINGUNO");
        assertThat(una(linea(martillo, FERRETERIA, "1", "25"), List.of(martes), NORTE, MARTES).origen())
                .isEqualTo("NINGUNO");
        assertThat(MotorPromociones.dias(MotorPromociones.mascara(Set.of(DayOfWeek.TUESDAY))))
                .containsExactly(DayOfWeek.TUESDAY);
    }

    @Test
    void montoPorUnidadSinPasarElImporte() {
        UUID aceite = UUID.randomUUID();
        Regla dos = new Regla(UUID.randomUUID(), "Aceite", "DESCUENTO", null, d("2.00"), null, null,
                LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"), null, "ACTIVA", Set.of(aceite),
                Set.of(), Set.of(), List.of(), AYER);
        assertThat(una(linea(aceite, null, "3", "12.50"), List.of(dos), CENTRO, MARTES).descuento())
                .isEqualByComparingTo("6.00");
        assertThat(MotorPromociones.descuento(new Regla(dos.id(), "x", "DESCUENTO", null, d("15"), null, null,
                dos.desde(), dos.hasta(), null, "ACTIVA", Set.of(aceite), Set.of(), Set.of(), List.of(), AYER),
                d("3"), d("12.50"))).isEqualByComparingTo("37.50");
    }

    @Test
    void tresPorDosEnJabon() {
        UUID jabon = UUID.randomUUID();
        Regla tresPorDos = nxm(jabon, 3, 2);
        Salida siete = una(linea(jabon, LIMPIEZA, "7", "4.50"), List.of(tresPorDos), CENTRO, MARTES);
        assertThat(siete.descuento()).isEqualByComparingTo("9.00");
        assertThat(una(linea(jabon, LIMPIEZA, "2", "4.50"), List.of(tresPorDos), CENTRO, MARTES).origen())
                .isEqualTo("NINGUNO");
    }

    @Test
    void gaseosaPorDocena() {
        UUID gaseosa = UUID.randomUUID();
        Regla docena = new Regla(UUID.randomUUID(), "Por mayor", "PRECIO_CANTIDAD", null, null, null, null,
                LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"), null, "ACTIVA", Set.of(gaseosa),
                Set.of(), Set.of(), List.of(new Escala(d("6"), d("3.00")), new Escala(d("12"), d("2.80"))), AYER);
        assertThat(una(linea(gaseosa, null, "12", "3.50"), List.of(docena), CENTRO, MARTES).descuento())
                .isEqualByComparingTo("8.40");
        assertThat(una(linea(gaseosa, null, "8", "3.50"), List.of(docena), CENTRO, MARTES).descuento())
                .isEqualByComparingTo("4.00");
        assertThat(una(linea(gaseosa, null, "5", "3.50"), List.of(docena), CENTRO, MARTES).origen())
                .isEqualTo("NINGUNO");
    }

    @Test
    void ganaElMayorDescuentoYElEmpateLoDecideElFin() {
        UUID jabon = UUID.randomUUID();
        Regla tresPorDos = nxm(jabon, 3, 2);
        Regla diez = porcentaje("Limpieza 10", "10", Set.of(), Set.of(LIMPIEZA), "2027-01-01", "2027-12-31");
        Salida tres = una(linea(jabon, LIMPIEZA, "3", "4.50"), List.of(diez, tresPorDos), CENTRO, MARTES);
        assertThat(tres.promocion()).isEqualTo(tresPorDos);
        assertThat(tres.descuento()).isEqualByComparingTo("4.50");
        Salida dos = una(linea(jabon, LIMPIEZA, "2", "4.50"), List.of(tresPorDos, diez), CENTRO, MARTES);
        assertThat(dos.promocion()).isEqualTo(diez);
        assertThat(dos.descuento()).isEqualByComparingTo("0.90");

        Regla terminaAntes = porcentaje("Termina antes", "10", Set.of(jabon), Set.of(), "2027-01-01", "2027-08-31");
        assertThat(una(linea(jabon, LIMPIEZA, "2", "4.50"), List.of(diez, terminaAntes), CENTRO, MARTES).promocion())
                .isEqualTo(terminaAntes);
    }

    @Test
    void lineasSinPromocion() {
        UUID polo = UUID.randomUUID();
        Regla fiestas = porcentaje("Fiestas Patrias", "15", Set.of(), Set.of(POLOS), "2027-07-25", "2027-07-29");
        Salida manual = una(new Entrada(polo, POLOS, d("2"), d("40"), null, d("1.00"), null), List.of(fiestas),
                CENTRO, MARTES);
        assertThat(manual.origen()).isEqualTo("MANUAL");
        assertThat(manual.descuento()).isEqualByComparingTo("1.00");
        Salida otroPrecio = una(new Entrada(polo, POLOS, d("2"), d("40"), d("35"), null, null), List.of(fiestas),
                CENTRO, MARTES);
        assertThat(otroPrecio.origen()).isEqualTo("NINGUNO");
        Salida mismoPrecio = una(new Entrada(polo, POLOS, d("2"), d("40"), d("40.00"), null, null), List.of(fiestas),
                CENTRO, MARTES);
        assertThat(mismoPrecio.origen()).isEqualTo("PROMOCION");
        Regla pausada = new Regla(fiestas.id(), "Pausada", "DESCUENTO", d("15"), null, null, null, fiestas.desde(),
                fiestas.hasta(), null, "PAUSADA", Set.of(), Set.of(POLOS), Set.of(), List.of(), AYER);
        assertThat(una(linea(polo, POLOS, "2", "40"), List.of(pausada), CENTRO, MARTES).origen()).isEqualTo("NINGUNO");
    }

    @Test
    void descuentoDePersonalContraPromocion() {
        UUID prenda = UUID.randomUUID();
        Regla quince = porcentaje("Prendas 15", "15", Set.of(prenda), Set.of(), "2027-01-01", "2027-12-31");
        Salida personal = una(new Entrada(prenda, null, d("1"), d("50"), null, null, d("10.00")), List.of(quince),
                CENTRO, MARTES);
        assertThat(personal.origen()).isEqualTo("PERSONAL");
        assertThat(personal.descuento()).isEqualByComparingTo("10.00");

        UUID jabon = UUID.randomUUID();
        Salida promo = una(new Entrada(jabon, null, d("3"), d("4.50"), null, null, d("2.70")),
                List.of(nxm(jabon, 3, 2)), CENTRO, MARTES);
        assertThat(promo.origen()).isEqualTo("PROMOCION");
        assertThat(promo.descuento()).isEqualByComparingTo("4.50");
    }

    // ---------- Cupones ----------

    static MotorCupones.Regla cupon(String tipo, String valor, String tope, String minimo, Integer limite,
                                    boolean acumulable) {
        return new MotorCupones.Regla(UUID.randomUUID(), "X", tipo, d(valor), tope == null ? null : d(tope),
                minimo == null ? null : d(minimo), limite, acumulable, LocalDate.parse("2027-01-01"),
                LocalDate.parse("2027-12-31"), true);
    }

    static List<MotorCupones.Linea> venta(String... netos) {
        return java.util.Arrays.stream(netos).map(n -> new MotorCupones.Linea(d(n), false)).toList();
    }

    @Test
    void cuponDeBienvenidaConTopeYMinimo() {
        MotorCupones.Regla bienvenido = cupon("PORCENTAJE", "10", "20", "50", 100, true);
        assertThat(MotorCupones.aplicar(bienvenido, 0, MARTES, venta("80")).descuento()).isEqualByComparingTo("8.00");
        assertThat(MotorCupones.aplicar(bienvenido, 0, MARTES, venta("300")).descuento()).isEqualByComparingTo("20.00");
        MotorCupones.Resultado minimo = MotorCupones.aplicar(bienvenido, 0, MARTES, venta("40"));
        assertThat(minimo.valido()).isFalse();
        assertThat(minimo.motivo()).isEqualTo("MONTO_MINIMO");
        assertThat(minimo.falta()).isEqualByComparingTo("10.00");
        assertThat(MotorCupones.aplicar(bienvenido, 100, MARTES, venta("80")).motivo()).isEqualTo("AGOTADO");
        assertThat(MotorCupones.aplicar(bienvenido, 99, MARTES, venta("80")).valido()).isTrue();
    }

    @Test
    void cuponNoAcumulable() {
        MotorCupones.Regla solo5 = cupon("MONTO", "5", null, null, null, false);
        List<MotorCupones.Linea> mixta = List.of(new MotorCupones.Linea(d("30"), true), new MotorCupones.Linea(d("20"), false));
        assertThat(MotorCupones.aplicar(solo5, 0, MARTES, mixta).descuento()).isEqualByComparingTo("5.00");
        MotorCupones.Resultado todo = MotorCupones.aplicar(solo5, 0, MARTES,
                List.of(new MotorCupones.Linea(d("30"), true)));
        assertThat(todo.motivo()).isEqualTo("SIN_LINEAS_APLICABLES");
        MotorCupones.Regla treinta = cupon("MONTO", "30", null, null, null, false);
        assertThat(MotorCupones.aplicar(treinta, 0, MARTES, mixta).descuento()).isEqualByComparingTo("20.00");
    }

    @Test
    void cuponInactivoNoVigenteYVencido() {
        MotorCupones.Regla c = cupon("MONTO", "5", null, null, null, true);
        MotorCupones.Regla inactivo = new MotorCupones.Regla(c.id(), "X", "MONTO", d("5"), null, null, null, true,
                c.desde(), c.hasta(), false);
        assertThat(MotorCupones.aplicar(inactivo, 0, MARTES, venta("80")).motivo()).isEqualTo("INACTIVO");
        assertThat(MotorCupones.aplicar(c, 0, LocalDate.parse("2026-12-31"), venta("80")).motivo()).isEqualTo("NO_VIGENTE");
        assertThat(MotorCupones.aplicar(c, 0, LocalDate.parse("2028-01-01"), venta("80")).motivo()).isEqualTo("VENCIDO");
    }
}
