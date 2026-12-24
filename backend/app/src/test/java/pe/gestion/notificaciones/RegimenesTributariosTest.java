package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.compartido.api.RegimenesTributarios;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/** Cambio facturacion-electronica-sunat, tarea 1.5: régimen vigente de la empresa por período, para la facturación. */
class RegimenesTributariosTest extends PruebaNotificaciones {

    @Autowired
    RegimenesTributarios regimenes;

    @Test
    void resuelveElRegimenVigenteEnCadaPeriodo() {
        EmpresaPrueba b = empresaRuc10();
        assertThat(ContextoEmpresa.ejecutarComo(b.id(), () -> regimenes.vigente(periodo(0).atDay(1)))).isEmpty();

        exigir(perfil(b.token(), "NRUS", periodo(-6), null, false), 200);
        exigir(perfil(b.token(), "RMT", periodo(-3), null, null), 200);

        assertThat(ContextoEmpresa.ejecutarComo(b.id(), () -> regimenes.vigente(periodo(-7).atDay(15)))).isEmpty();
        assertThat(ContextoEmpresa.ejecutarComo(b.id(), () -> regimenes.vigente(periodo(-4).atEndOfMonth())))
                .contains("NRUS");
        assertThat(ContextoEmpresa.ejecutarComo(b.id(), () -> regimenes.vigente(periodo(0).atDay(1))))
                .contains("RMT");
    }
}
