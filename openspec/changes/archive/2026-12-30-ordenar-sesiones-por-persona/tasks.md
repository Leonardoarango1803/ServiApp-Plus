# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub.
- [x] 1.2 Prueba de entrar con la contraseña anterior mientras se acepta una invitación con otra, con un intento fallido previo y reteniendo la fila para fijar el orden. Verificar que falla con el código actual.
- [x] 1.3 Prueba de renovar y de elegir empresa mientras se cambia la contraseña, se desactiva a un operador, se cambia su rol y se quita el acceso a una empresa, en los dos órdenes. Verificar que fallan las que deben. Resultado: 8 de las 11 primeras fallaban; las otras 3 cuidan lo que ya funcionaba. Se amplió tras la revisión de 3.4.
- [x] 1.4 Prueba de dos personas distintas que no se esperan.

## 2. Corrección

- [x] 2.1 Lectura de la cuenta con bloqueo en `UsuarioRepositorio` y turno en entrar, elegir empresa y renovar (D1, D2).
- [x] 2.2 Un solo método para cerrar las sesiones de una persona, usado por todas las operaciones de `CuentasApi` (D1, D4), con su prueba de arquitectura.
- [x] 2.3 Reinicio del contador en una sentencia y `@DynamicUpdate` en `Usuario` (D3). También en el registro público con una cuenta existente. Verificar con las pruebas del grupo 1 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: el orden cuenta y después familia.
- [x] 3.2 Correr los paquetes `auth` y `plataforma`, `AuditoriaTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1182 pruebas, 0 fallos y 1 omitida.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado y marcar los dos hallazgos como corregidos en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: sin hallazgos altos ni medios y 5 bajos; 4 corregidos con pruebas y 1, anterior al cambio, anotado en el registro.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-30, sin cambios. Revisión, cierre y subida autorizados el mismo día.
- Archivar con sincronización de specs y hacer el commit con `Closes #64`, cuando el dueño lo pida.
