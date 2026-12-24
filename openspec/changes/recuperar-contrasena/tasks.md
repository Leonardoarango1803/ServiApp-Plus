# Tasks

## 1. Pruebas primero

- [ ] 1.1 Crear `RecuperacionContrasenaTest` en `app/src/test/java/pe/gestion/auth`, con un caso por escenario de los tres deltas. Incluir la misma respuesta con y sin cuenta, y que el enlace no aparezca en respuestas, historial, auditoría ni log. Verificar que fallan antes de implementar.

## 2. Cuentas

- [ ] 2.1 Origen del enlace en `auth.enlace_contrasena`, con una migración de control nueva. Antes, confirmar qué número sigue libre.
- [ ] 2.2 `POST /api/v1/auth/recuperacion` (D2), con el envío después de responder y el máximo por cuenta (D5).
- [ ] 2.3 Efectos del cambio y aviso por correo (D4).

## 3. Plataforma

- [ ] 3.1 Rutas para ADMIN (D3) y tipo `RECUPERACION` en `HistorialEmpresas`. Verificar con `RecuperacionContrasenaTest` en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar `backend/README.md` con las rutas, los códigos de error y las propiedades.
- [ ] 4.2 Correr las pruebas del área: la de 1.1, las de `clave-temporal`, `AutenticacionTest`, `InvitacionesTest`, `OperadoresTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Implementar después de `clave-temporal`.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
