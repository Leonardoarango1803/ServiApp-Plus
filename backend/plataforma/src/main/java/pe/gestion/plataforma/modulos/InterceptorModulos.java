package pe.gestion.plataforma.modulos;

import java.util.UUID;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Aplica {@link RequiereModulo}: deniega la operación si el módulo no tiene acceso efectivo. */
@Configuration(proxyBeanMethods = false)
class InterceptorModulos implements HandlerInterceptor, WebMvcConfigurer {

    private final AccesoModulos acceso;

    InterceptorModulos(AccesoModulos acceso) {
        this.acceso = acceso;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod metodo)) {
            return true;
        }
        RequiereModulo anotacion = AnnotatedElementUtils.findMergedAnnotation(metodo.getMethod(), RequiereModulo.class);
        if (anotacion == null) {
            anotacion = AnnotatedElementUtils.findMergedAnnotation(metodo.getBeanType(), RequiereModulo.class);
        }
        if (anotacion == null) {
            return true;
        }
        UUID empresa = ContextoEmpresa.actual().orElseThrow(() -> ErrorNegocio.accesoDenegado(
                "EMPRESA_NO_SELECCIONADA", "Seleccione una empresa antes de operar"));
        if (!acceso.tieneAcceso(empresa, anotacion.value())) {
            throw ErrorNegocio.accesoDenegado("MODULO_SIN_ACCESO",
                    "El módulo " + anotacion.value() + " no está disponible para la empresa")
                    .con("modulo", anotacion.value());
        }
        return true;
    }
}
