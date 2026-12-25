# Tasks

## 1. Pruebas primero

- [ ] 1.1 Crear `ProteccionAdministradorTest` en `app/src/test/java/pe/gestion/auth`, con un caso por escenario de "Última persona administradora", "Asignación del rol Administrador", "Roles que permiten editar roles", "Reactivación de personas con control" y "Vínculo con usuario del sistema" y "Acceso pendiente tras el cese" de `tienda/personal`. El caso simultáneo usa dos hilos, como `LimitesConcurrentesTest`. Verificar que fallan antes de implementar.
- [ ] 1.2 Crear `RolesEmpresaTest` en el mismo paquete, con los escenarios de borrado, al menos un rol y consulta. Incluir el registro de auditoría. Verificar que fallan.

## 2. Usuarios y roles

- [ ] 2.1 Comprobación de la última persona administradora en `auth`, con el bloqueo de D3, y su uso al cambiar roles y al desactivar.
- [ ] 2.2 Regla de D4 al invitar, cambiar roles, desactivar y reactivar, antes de crear la cuenta, activar la membresía o enviar el correo. Incluye los roles con `CONFIGURACION:ROLES`.
- [ ] 2.3 Regla de D8 en `PersonalServicio`: permiso para cambiar `usuarioId` al crear y editar, y acceso o invitación que quita el cese, con la comprobación de D2 antes de cambiar al empleado. Campo `accesoPendiente` y auditoría `USUARIOS.USUARIO_DESACTIVADO`. Verificar con `ProteccionAdministradorTest` en verde.
- [ ] 2.4 `DELETE /api/v1/roles/{id}` según D5, con auditoría `ROLES.ROL_ELIMINADO`.
- [ ] 2.5 Al menos un rol (D6) y lista de roles con cualquiera de los dos permisos (D7). Adaptar las pruebas que envían `roles: []`. Verificar con `RolesEmpresaTest` en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md` con la ruta, los tres códigos de error, el cambio de `roles: []` y la advertencia sobre `CONFIGURACION:ROLES`. Incluir `accesoPendiente` y el permiso para vincular. Actualizar "Falta en el backend" de `PROTOTYPE/diseno/12-ajustes/DISENO.md` y la nota de la baja en `PROTOTYPE/diseno/09-personal-y-planilla/DISENO.md`.
- [ ] 3.2 Correr las pruebas del área: las de 1.1 y 1.2, `AutenticacionTest`, `MembresiaVigenteTest`, `InvitacionesTest`, `PermisosReservadosTest`, `SoporteSinGestionTest`, `AuditoriaUsuariosTest`, `PersonalTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, con dos ajustes: quién reactiva a una persona administradora y quién da un rol que permite editar roles. Falta programarlo.
- El mismo día el dueño pidió sumar la parte de personal del issue #17 (D8), la revisó y la aprobó: sin permiso para gestionar usuarios, el cese se guarda y el acceso queda pendiente.
- El issue #17 no se cierra con este cambio: queda el token del chat web. El commit usa `Refs`, no `Closes`.
- `clave-temporal` y `recuperar-contrasena` también cambian `plataforma/autenticacion`. Este cambio solo agrega requisitos, así que no choca con sus specs, y puede ir antes.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
