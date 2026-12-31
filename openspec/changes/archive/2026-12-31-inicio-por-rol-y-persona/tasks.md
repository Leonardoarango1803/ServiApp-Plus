# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `OrdenRolesTest`: segundo rol, mismos roles en otro orden, quitar el principal, invitación con dos roles y migración de una empresa con personas que ya tienen varios. Verificar que falla antes de implementar. (2026-12-31: 5 pruebas. Con el código anterior fallan 4; la de los mismos roles en otro orden pasaba de casualidad, porque antes no había ningún orden.)
- [x] 1.2 Crear `InicioPersonalizadoTest`: las tres capas y su origen, originales, catálogo por permiso y módulo, módulo que se apaga y vuelve, validaciones, volver al anterior, cambio de rol con una persona personalizada, borrado del rol, dos empresas aisladas y acceso de soporte. (2026-12-31: 13 pruebas. Con el código anterior no compilan, porque el catálogo no existía. El módulo que se apaga y vuelve usa CAJA como adicional de una empresa BASICO.)

## 2. Orden de los roles

- [x] 2.1 Traer a esta copia los commits de `main` de GitHub con `proteger-usuarios-y-roles`, cuando el dueño lo pida. Sin eso no se empieza. (2026-12-31: hecho con el merge 43860ad, que trajo `main` a `main-1xt4zp`.)
- [x] 2.2 Migración de `usuario_rol.orden` (D1, D2). (2026-12-31: `V1_81`, de empresa.)
- [x] 2.3 `asignarRoles`, `asegurarRolAdministrador`, los controladores y la lista de usuarios con el orden (D1). Verificar con `OrdenRolesTest`, `ProteccionAdministradorTest` y `RolesEmpresaTest` en verde. (2026-12-31: los roles se leen como ids, para no dejar filas viejas en memoria al reemplazarlos.)

## 3. Inicio

- [x] 3.1 Migración de `inicio_rol` e `inicio_usuario` (D3). (2026-12-31: `V1_82`, de empresa.)
- [x] 3.2 Catálogo y originales (D5, D6), con una prueba que compruebe que cada permiso y módulo del catálogo existe. (2026-12-31: `cadaPermisoYModuloDelCatalogoExiste`.)
- [x] 3.3 Servicio y rutas del inicio propio, del catálogo y del inicio de un rol (D4, D7, D8). Verificar con `InicioPersonalizadoTest` en verde. (2026-12-31: el borrado y el reemplazo limpian lo cargado en memoria, para que la respuesta salga de la base.)

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md` y `PROTOTYPE/diseno/01-inicio-y-menu`: quitar de lo que falta el orden de los roles y dónde se guarda, y aclarar que los inicios de cajero, almacenero y los demás son ejemplos.
- [x] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `AutenticacionTest`, `MembresiaVigenteTest`, `InvitacionesTest`, `SoporteSinGestionTest`, `AislamientoEmpresasTest`, `RespaldosTest`, `RestauracionTest`, `TablasBaseTest`, `ExportacionDatosTest`, `PlanesModulosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-31: 20 clases y 134 pruebas en verde, junto con las de migración.)
- [x] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-31: 1374 pruebas, 0 fallos y 1 omitida. Maven terminó con error después, al empaquetar la aplicación, porque sin red faltan los plugins de empaquetado. No es una falla del código.)
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-31: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Sin hallazgos medios ni altos. Los bajos quedan en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Refs #31` (o `Closes #31` si el otro cambio del issue ya está hecho), cuando el dueño lo pida.
