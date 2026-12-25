# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ProteccionAdministradorTest` en `app/src/test/java/pe/gestion/auth`, con un caso por escenario de "Última persona administradora", "Asignación del rol Administrador" y el cese de `tienda/personal`. El caso simultáneo usa dos hilos, como `LimitesConcurrentesTest`. Verificar que fallan antes de implementar.
- [x] 1.2 Crear `RolesEmpresaTest` en el mismo paquete, con los escenarios de borrado, al menos un rol y consulta. Incluir el registro de auditoría. Verificar que fallan.

## 2. Usuarios y roles

- [x] 2.1 Comprobación de la última persona administradora en `auth`, con el bloqueo de D3, y su uso al cambiar roles y al desactivar.
- [x] 2.2 Regla de D4 al invitar, cancelar una invitación, cambiar roles, desactivar y reactivar, antes de crear la cuenta o enviar el correo.
- [x] 2.3 Uso de la comprobación en `PersonalServicio.cesar`, antes de cambiar al empleado. Verificar con `ProteccionAdministradorTest` en verde.
- [x] 2.4 `DELETE /api/v1/roles/{id}` según D5, con auditoría `ROLES.ROL_ELIMINADO`.
- [x] 2.5 Al menos un rol (D6) y lista de roles con cualquiera de los dos permisos (D7). Adaptar las pruebas que envían `roles: []`. Verificar con `RolesEmpresaTest` en verde.
- [x] 2.6 Leer los permisos fuera de la transacción de control al elegir empresa y renovar la sesión (D3). `ConexionesSesionTest` falla sin el cambio y pasa con él.
- [x] 2.7 Guardar la auditoría del ingreso después de soltar la conexión de control, y leer la membresía con el bloqueo tomado al cancelar una invitación y al cambiar roles (D3). `AuditoriaIngresoTest`.
- [x] 2.8 El cese cancela la invitación pendiente y solo una persona administradora da o devuelve un rol con `CONFIGURACION:ROLES` (D4). Verificar con `ProteccionAdministradorTest` en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md` con la ruta, los tres códigos de error, el cambio de `roles: []` y la advertencia sobre `CONFIGURACION:ROLES`. Actualizar "Falta en el backend" de `PROTOTYPE/diseno/12-ajustes/DISENO.md`.
- [x] 3.2 Correr las pruebas del área: las de 1.1 y 1.2, `AutenticacionTest`, `MembresiaVigenteTest`, `InvitacionesTest`, `PermisosReservadosTest`, `SoporteSinGestionTest`, `AuditoriaUsuariosTest`, `PersonalTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 996 pruebas, 1 omitida, con `LC_ALL=C.utf8` y repartidas en tres copias del árbol. Falló solo una, nueva, por un error de la propia prueba (superaba las personas del plan). Se corrigió la prueba y su clase pasó completa (25), sin tocar el código.
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. La skill no estaba instalada en ese entorno: la hicieron dos revisores independientes que leyeron el diff. Resultado anotado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- `clave-temporal` y `recuperar-contrasena` también cambian `plataforma/autenticacion`. Este cambio solo agrega requisitos, así que no choca con sus specs, y puede ir antes.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
