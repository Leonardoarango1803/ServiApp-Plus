# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ClaveTemporalTest` en `app/src/test/java/pe/gestion/auth`, con un caso por escenario de `autenticacion`. Incluir enlace, vencimiento, bloqueo compartido, límite por IP y dos solicitudes a la vez. Verificar que fallan antes de implementar.
- [x] 1.2 Crear `AccesoAdministradorTest` en `app/src/test/java/pe/gestion/plataforma`, con los escenarios de `aprovisionamiento-empresas`, `administracion-empresas` y `operadores`. Incluir las dos entregas, el correo sin configurar y el envío fallido. Comprobar que la clave y el enlace no aparecen en la ficha, el historial, la auditoría ni el log. Verificar que fallan.

## 2. Cuentas e inicio de sesión

- [x] 2.1 Migración de control `auth/src/main/resources/db/control/V1_30__clave_temporal.sql` con las dos columnas y la tabla de enlaces (D3). Antes, confirmar que 30 sigue libre (la 29 la usaron los índices). Verificar que las cuentas existentes siguen entrando.
- [x] 2.2 Generador de la clave (D4) y plazo configurable en `PropiedadesSeguridad`, con 72 horas por defecto.
- [x] 2.3 Inicio de sesión sin tokens para una clave temporal (D1) y `POST /api/v1/auth/clave-inicial` (D2), con la cuenta bloqueada durante el cambio.
- [x] 2.4 Enlaces de un solo uso y `POST /api/v1/auth/contrasena` (D9), con su correo y la propiedad `app.auth.contrasena.url-enlace`.
- [x] 2.5 Registro público, invitaciones y operador inicial según D7. Verificar con `ClaveTemporalTest` en verde.

## 3. Plataforma

- [x] 3.1 Registro de empresas desde la plataforma sin clave en la solicitud, con la entrega elegida, las reglas de D5 y el orden de D10.
- [x] 3.2 Operadores con las dos entregas y su estado de acceso en la lista.
- [x] 3.3 Rutas para generar otro acceso (D6), solo ADMIN y con `Cache-Control: no-store`, y tipo `ACCESO` en `HistorialEmpresas`.
- [x] 3.4 Estado del acceso en la ficha (D8). Verificar con `AccesoAdministradorTest` en verde.
- [x] 3.5 Adaptar `PruebaIntegracion` para que cree la contraseña después de registrar una empresa o un operador, y las pruebas que lo hacen por su cuenta.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md` con el flujo, las rutas, los códigos de error y el plazo configurable.
- [x] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `BloqueoRegistroTest`, `RutasApiTest`, `ArquitecturaModulosTest` y las de invitaciones, operadores, registro y auditoría. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1211 pruebas y 1 omitida. Falló una, que contaba las tablas de `auth`: se actualizó el número (ahora son 5) y se repitió esa clase, en verde.
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. La hizo un revisor independiente, sin esa skill: 0 altos; 1 medio abierto y anotado en el diseño; 3 bajos corregidos y 1 documentado.

## Workflow follow-up

- El dueño pidió programarlo el 2026-12-30. Revisión, cierre y subida autorizados el mismo día.
- El código y las pruebas se escribieron juntos: las rutas no existían, así que no se corrió antes una versión que fallara.
- Implementar después de cerrar `marca-de-empresa`, porque los dos cambios tocan `HistorialEmpresas` y las rutas de la plataforma.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
