package pe.gestion.compartido.api;

import java.util.Map;

/**
 * Cuenta recursos de la empresa actual para el uso frente a los límites y el checklist de implementación. Cada
 * módulo cuenta lo suyo; la plataforma los junta dentro del contexto de la empresa.
 */
public interface ContadorRecursos {

    String USUARIOS = "USUARIOS";
    String ALMACENES = "ALMACENES";
    String PRODUCTOS = "PRODUCTOS";
    String SEDES = "SEDES";
    String CAJAS = "CAJAS";
    String VENTAS = "VENTAS";

    Map<String, Long> contar();
}
