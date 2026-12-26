# Tasks

## 1. Pruebas primero

- [ ] 1.1 Crear `OrdenRolesTest`: segundo rol, mismos roles en otro orden, quitar el principal, invitación con dos roles y migración de una empresa con personas que ya tienen varios. Verificar que falla antes de implementar.
- [ ] 1.2 Crear `InicioPersonalizadoTest`: las tres capas y su origen, originales, catálogo por permiso y módulo, módulo que se apaga y vuelve, validaciones, volver al anterior, cambio de rol con una persona personalizada, borrado del rol, dos empresas aisladas y acceso de soporte.

## 2. Orden de los roles

- [ ] 2.1 Traer a esta copia los commits de `main` de GitHub con `proteger-usuarios-y-roles`, cuando el dueño lo pida. Sin eso no se empieza.
- [ ] 2.2 Migración de `usuario_rol.orden` (D1, D2).
- [ ] 2.3 `asignarRoles`, `asegurarRolAdministrador`, los controladores y la lista de usuarios con el orden (D1). Verificar con `OrdenRolesTest`, `ProteccionAdministradorTest` y `RolesEmpresaTest` en verde.

## 3. Inicio

- [ ] 3.1 Migración de `inicio_rol` e `inicio_usuario` (D3).
- [ ] 3.2 Catálogo y originales (D5, D6), con una prueba que compruebe que cada permiso y módulo del catálogo existe.
- [ ] 3.3 Servicio y rutas del inicio propio, del catálogo y del inicio de un rol (D4, D7, D8). Verificar con `InicioPersonalizadoTest` en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar `backend/README.md` y `PROTOTYPE/diseno/01-inicio-y-menu`: quitar de lo que falta el orden de los roles y dónde se guarda, y aclarar que los inicios de cajero, almacenero y los demás son ejemplos.
- [ ] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `AutenticacionTest`, `MembresiaVigenteTest`, `InvitacionesTest`, `SoporteSinGestionTest`, `AislamientoEmpresasTest`, `RespaldosTest`, `RestauracionTest`, `TablasBaseTest`, `ExportacionDatosTest`, `PlanesModulosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Refs #31` (o `Closes #31` si el otro cambio del issue ya está hecho), cuando el dueño lo pida.
