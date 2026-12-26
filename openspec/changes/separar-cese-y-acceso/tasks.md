# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Crear `CeseYAccesoTest` en `app/src/test/java/pe/gestion/personal`, con un caso por escenario de "Permiso para vincular un usuario" y "Acceso pendiente tras el cese", y el de auditoría. Verificar que fallan antes de implementar.
- [ ] 1.2 Agregar el caso del cese de la única administradora hecho por quien no puede quitarle el acceso: el cese se guarda y ella conserva su acceso.

## 2. Corrección

- [ ] 2.1 En `AdministradoresApi`, el método que toma el turno y responde si quien hace la solicitud puede quitar el acceso a una persona (D1 y D2).
- [ ] 2.2 En `PersonalServicio.cesar`, comprobar la última administradora y quitar el acceso solo cuando ese método lo permite. Registrar la auditoría de D5.
- [ ] 2.3 En `crearEmpleado` y `editarEmpleado`, exigir `CONFIGURACION:USUARIOS` si cambia el vínculo, después de la sede y antes de guardar (D3).
- [ ] 2.4 `accesoPendiente` en la respuesta del cese y en la ficha (D4). Verificar con `CeseYAccesoTest` en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: el permiso para vincular, el cese sin acceso, `accesoPendiente` y el 403 al editar sin enviar el vínculo. Quitar "Falta programar" del diseño de Personal (`PROTOTYPE/diseno/09-personal-y-planilla/DISENO.md`) y revisar el de Ajustes.
- [ ] 3.2 Correr las pruebas del área: `CeseYAccesoTest`, `PersonalTest`, `PersonalPorSedeTest`, `ProteccionAdministradorTest`, `InvitacionesTest`, `AuditoriaUsuariosTest`, `RutasApiTest` y `ArquitecturaModulosTest`.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- La regla ya se aprobó el 2026-12-25 en `proteger-usuarios-y-roles`. Es nuevo aquí: qué pasa con una invitación pendiente, con quien tiene otra ficha activa y con la única administradora cuando su acceso no se toca.
- Archivar con sincronización de specs y hacer el commit con `Refs: #17`, cuando el dueño lo pida. El issue se cierra cuando también esté en `main` la parte del chat web.
