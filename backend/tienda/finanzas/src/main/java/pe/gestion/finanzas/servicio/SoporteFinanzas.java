package pe.gestion.finanzas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.BloqueoTransaccional;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;

/** Validaciones y utilidades comunes de cuentas y préstamos. */
final class SoporteFinanzas {

    static final String CAJA = "CAJA";
    static final String FONDO = "FONDO";
    static final String CUENTA = "CUENTA";
    static final String EXTERNO = "EXTERNO";

    static final String VER = "FINANZAS:VER";
    static final String OPERAR = "FINANZAS:OPERAR";
    static final String GESTIONAR = "FINANZAS:GESTIONAR";

    private SoporteFinanzas() {}

    static BigDecimal dinero(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal cero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : dinero(v);
    }

    static BigDecimal positivo(BigDecimal v, String campo) {
        if (v == null || v.signum() <= 0) {
            throw ErrorNegocio.validacion(campo, "El monto debe ser mayor que cero");
        }
        if (v.scale() > 2 && v.stripTrailingZeros().scale() > 2) {
            throw ErrorNegocio.validacion(campo, "El monto admite como máximo dos decimales");
        }
        return dinero(v);
    }

    static BigDecimal noNegativo(BigDecimal v, String campo) {
        if (v == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (v.signum() < 0) {
            throw ErrorNegocio.validacion(campo, "El monto no puede ser negativo");
        }
        return dinero(v);
    }

    static String texto(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    static String obligatorio(String v, String campo, String mensaje) {
        String t = texto(v);
        if (t == null) {
            throw ErrorNegocio.validacion(campo, mensaje);
        }
        return t;
    }

    static String largo(String v, int max, String campo) {
        if (v != null && v.length() > max) {
            throw ErrorNegocio.validacion(campo, "Admite como máximo " + max + " caracteres");
        }
        return v;
    }

    /** Fecha de la operación: hoy si no se indica; nunca futura. */
    static LocalDate fecha(LocalDate f, String campo) {
        LocalDate hoy = Fechas.hoy();
        LocalDate r = f == null ? hoy : f;
        if (r.isAfter(hoy)) {
            throw ErrorNegocio.validacion(campo, "La fecha no puede ser futura");
        }
        return r;
    }

    static void exigirPermiso(String permiso, String mensaje) {
        if (!UsuarioActual.permisos().contains(permiso)) {
            throw ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO", mensaje);
        }
    }

    /** 403 si el registro es de una sede sin acceso para el usuario; sin sede, es de toda la empresa. */
    static void exigirSede(SedeConsulta sedes, UUID sede) {
        if (sede != null) {
            sedes.resolver(sede);
        }
    }

    /** Lo que no tiene sede vale para toda la empresa: lo configura quien tiene acceso a todas. */
    static void exigirSedeOTodas(SedeConsulta sedes, UUID sede) {
        if (sede == null && !sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Solo quien tiene acceso a todas las sedes configura lo que es de toda la empresa");
        }
        exigirSede(sedes, sede);
    }

    /**
     * Turno de la empresa para gastos fijos y alquileres, hasta el fin de la transacción. Se pide antes de leer nada:
     * un recibo se reparte entre contratos y cobrar un contrato cambia lo repartido, así que las operaciones se cruzan.
     */
    static void tomarTurno(EntityManager em) {
        BloqueoTransaccional.tomar(em, "FINANZAS:GASTOS_Y_ALQUILERES");
    }

    static String clave(String clave) {
        String c = texto(clave);
        if (c != null && c.length() > 100) {
            throw ErrorNegocio.validacion("Idempotency-Key", "La clave de idempotencia admite hasta 100 caracteres");
        }
        return c;
    }
}
