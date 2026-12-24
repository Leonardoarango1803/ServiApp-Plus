package pe.gestion.plataforma.auditoria;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Deja en la solicitud el módulo del controlador, para el registro automático de {@link FiltroAuditoria}. */
@Configuration(proxyBeanMethods = false)
class InterceptorAuditoria implements HandlerInterceptor, WebMvcConfigurer {

    static final String ATRIBUTO_MODULO = InterceptorAuditoria.class.getName() + ".modulo";

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod metodo) {
            RequiereModulo anotacion = AnnotatedElementUtils.findMergedAnnotation(metodo.getMethod(),
                    RequiereModulo.class);
            if (anotacion == null) {
                anotacion = AnnotatedElementUtils.findMergedAnnotation(metodo.getBeanType(), RequiereModulo.class);
            }
            if (anotacion != null) {
                request.setAttribute(ATRIBUTO_MODULO, anotacion.value());
            }
        }
        return true;
    }
}
