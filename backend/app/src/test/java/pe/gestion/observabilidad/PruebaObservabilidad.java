package pe.gestion.observabilidad;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.plataforma.empresas.EstadoEmpresas;
import pe.gestion.plataforma.observabilidad.IndicadorControl;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Base de las pruebas de observabilidad: el mismo PostgreSQL embebido de {@link PruebaIntegracion}, pero con servidor
 * real en un puerto al azar y el de gestión en otro, las métricas en Prometheus (las pruebas las desactivan por
 * defecto), 127.0.0.1 como proxy confiable, el indicador de la base de control
 * espiado (para simular que cae) y un controlador de pruebas que responde bien o falla con un error inesperado. Todas
 * las pruebas de este paquete comparten este contexto.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "app.red.proxies-confiables=127.0.0.1"})
@AutoConfigureObservability(tracing = false)
@Import(PruebaObservabilidad.ConfiguracionPruebas.class)
abstract class PruebaObservabilidad extends PruebaIntegracion {

    static final String RUTA_OK = "/api/v1/pruebas-observabilidad/ok";
    static final String RUTA_FALLO = "/api/v1/pruebas-observabilidad/fallo";

    /**
     * Rutas de prueba con empresa: una responde 200 y la otra lanza un error inesperado (500). Van dentro de una
     * configuración de prueba (que las registra al importarse) para que el escaneo de componentes no las tome en los
     * demás contextos.
     */
    @TestConfiguration
    static class ConfiguracionPruebas {

        @RestController
        static class ControladorPruebas {

            @GetMapping(RUTA_OK)
            Map<String, Object> ok() {
                return Map.of("ok", true);
            }

            @GetMapping(RUTA_FALLO)
            Map<String, Object> fallo() {
                throw new IllegalStateException("Falla de prueba de observabilidad");
            }
        }
    }

    @LocalServerPort
    protected int puertoApi;

    @LocalManagementPort
    protected int puertoGestion;

    @MockitoSpyBean
    protected IndicadorControl indicadorControl;

    @Autowired
    protected FuentesDatosEmpresa fuentes;

    @Autowired
    protected EstadoEmpresas estadoEmpresas;

    private final HttpClient http = HttpClient.newHttpClient();

    /** GET real por HTTP a 127.0.0.1 en el puerto indicado. */
    protected HttpResponse<String> http(int puerto, String ruta) {
        try {
            HttpRequest r = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta)).GET().build();
            return http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected String metricas() {
        HttpResponse<String> r = http(puertoGestion, "/actuator/prometheus");
        if (r.statusCode() != 200) throw new IllegalStateException("Métricas: " + r.statusCode());
        return r.body();
    }

    /**
     * Valor de la serie de Prometheus con ese nombre y que tiene todas esas etiquetas; 0 si no existe (los contadores
     * aún no creados valen 0).
     */
    protected static double valor(String metricas, String nombre, Map<String, String> etiquetas) {
        for (String linea : metricas.split("\n")) {
            if (linea.startsWith("#") || !(linea.startsWith(nombre + "{") || linea.startsWith(nombre + " "))) continue;
            boolean todas = etiquetas.entrySet().stream()
                    .allMatch(e -> linea.contains(e.getKey() + "=\"" + e.getValue() + "\""));
            if (todas) return Double.parseDouble(linea.substring(linea.lastIndexOf(' ') + 1));
        }
        return 0;
    }

    protected static boolean tieneSerie(String metricas, String nombre, Map<String, String> etiquetas) {
        for (String linea : metricas.split("\n")) {
            if (linea.startsWith("#") || !linea.startsWith(nombre + "{")) continue;
            if (etiquetas.entrySet().stream().allMatch(e -> linea.contains(e.getKey() + "=\"" + e.getValue() + "\""))) {
                return true;
            }
        }
        return false;
    }

    /** Solicitud por MockMvc con su respuesta completa (cabeceras incluidas). */
    protected MvcResult mvc(MockHttpServletRequestBuilder peticion, String token) {
        try {
            if (token != null) peticion.header("Authorization", "Bearer " + token);
            return mvc.perform(peticion).andReturn();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected MvcResult fallo(String token) {
        return mvc(get(RUTA_FALLO), token);
    }

    /** Usuario (sujeto) de un token de acceso. */
    protected static UUID usuarioDe(String token) {
        String carga = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"sub\"\\s*:\\s*\"([^\"]+)\"").matcher(carga);
        if (!m.find()) throw new IllegalStateException("Token sin sujeto");
        return UUID.fromString(m.group(1));
    }

    /** Crea un operador de plataforma con ese rol y devuelve su token. */
    protected String tokenOperador(String rol) {
        String correo = rol.toLowerCase() + UUID.randomUUID().toString().substring(0, 8) + "@plataforma.test";
        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", correo,
                "nombre", "Operador " + rol, "rol", rol, "clave", CLAVE));
        if (r.estado() != 201) throw new IllegalStateException("No se creó el operador: " + r.cuerpo());
        return login(correo, CLAVE).texto("tokenAcceso");
    }

    /** Deja la base de la empresa sin responder (su nombre apunta a una base que no existe) y devuelve el nombre real. */
    protected String romperBase(UUID empresaId) {
        String base = baseDe(empresaId);
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = 'emp_no_existe_" + empresaId.toString().substring(0, 8)
                + "' WHERE id = '" + empresaId + "'");
        estadoEmpresas.invalidar(empresaId);
        fuentes.cerrar(empresaId);
        return base;
    }

    protected void repararBase(UUID empresaId, String base) {
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = '" + base + "' WHERE id = '" + empresaId + "'");
        estadoEmpresas.invalidar(empresaId);
        fuentes.cerrar(empresaId);
    }
}
