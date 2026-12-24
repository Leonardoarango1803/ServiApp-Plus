package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.envios.ResumenesServicio;
import pe.gestion.soporte.CanalesDePrueba.CorreoDePrueba;

/** Avisos por sede (grupo 6): bandeja y resumen limitados a las sedes del usuario; lo de la empresa, para todas. */
class AvisosSedeTest extends PruebaNotificaciones {

    @Autowired
    CorreoDePrueba correo;
    @Autowired
    ResumenesServicio resumenes;

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
    }

    private String usuario(String nombre, String sedeId) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos)), 201)
                .path("id").asText();
        String correoUsuario = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correoUsuario, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedeId),
                "sedePorDefectoId", sedeId)), 200);
        return correoUsuario;
    }

    private Set<String> contrapartes(String token) {
        Set<String> r = new HashSet<>();
        exigir(get_(AVISOS, token), 200).path("avisos").forEach(a -> r.add(a.path("contraparte").asText()
                + "|" + a.path("titulo").asText()));
        return r;
    }

    private static String texto(Part p) throws Exception {
        Object contenido = p.getContent();
        if (contenido instanceof String t) return p.isMimeType("text/html") ? null : t;
        if (contenido instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart b = mp.getBodyPart(i);
                String t = texto(b);
                if (t != null) return t;
            }
        }
        return null;
    }

    @Test
    void bandejaYResumenPorSede() throws Exception {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String centro = null;
        for (JsonNode s : exigir(get_("/api/v1/sedes?todas=true", e.token()), 200)) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        String miraflores = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "MIRAFLORES",
                "nombre", "Miraflores")), 201).path("id").asText();

        // Deudas vencidas en cada sede y un gasto fijo de toda la empresa.
        for (Object[] d : new Object[][] {{"Proveedor Centro", centro}, {"Proveedor Miraflores", miraflores}}) {
            String p = proveedor((String) d[0]);
            exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId", p,
                    "sedeId", d[1], "nota", "Saldo anterior", "monto", 100, "emision", dias(-20), "vencimiento", dias(-1))), 201);
        }
        String gasto = gastoOk("nombre", "Contador", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(0), "forma", "RECIBO", "estimado", 100).path("id").asText();
        exigir(recibo(obligacionId(gasto, mes(0)), "monto", 300, "vencimiento", dias(1)), 200);

        // El dueño ve todo; el encargado de MIRAFLORES, solo lo suyo y nada de toda la empresa.
        Set<String> dueno = contrapartes(e.token());
        assertThat(dueno).anyMatch(x -> x.startsWith("Proveedor Centro"))
                .anyMatch(x -> x.startsWith("Proveedor Miraflores")).anyMatch(x -> x.contains("Contador"));
        String encargado = usuario("Encargado", miraflores);
        Set<String> suyos = contrapartes(tokenEmpresa(encargado, CLAVE, e.id()));
        assertThat(suyos).hasSize(1).allMatch(x -> x.startsWith("Proveedor Miraflores"));

        // El resumen diario del supervisor de CENTRO trae solo lo de CENTRO.
        String supervisor = usuario("Supervisor", centro);
        exigir(put_(AVISOS + "/preferencias", tokenEmpresa(supervisor, CLAVE, e.id()), Map.of("correo", true)), 200);
        resumenes.procesar(LocalDateTime.of(Fechas.hoy(), LocalTime.parse("07:00")), List.of(e.id()));
        List<MimeMessage> suyosCorreo;
        synchronized (correo.enviados) {
            suyosCorreo = correo.enviados.stream().filter(m -> {
                try {
                    return m.getRecipients(Message.RecipientType.TO)[0].toString().equals(supervisor);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).toList();
        }
        assertThat(suyosCorreo).singleElement().satisfies(m -> {
            String cuerpo = texto(m);
            assertThat(cuerpo).contains("Proveedor Centro").doesNotContain("Proveedor Miraflores", "Contador");
        });
    }
}
