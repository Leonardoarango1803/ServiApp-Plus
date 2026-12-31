# Tasks

## 1. Backend

- [x] 1.1 Pruebas de los escenarios de `plataforma/autenticacion` en `InvitacionesTest` y en las de los correos. Verificar que fallan con el código actual.
- [x] 1.2 Ruta para ver una invitación (D1), pública y dentro del límite por IP.
- [x] 1.3 Hora de Lima en los tres correos (D4).
- [x] 1.4 Correr las pruebas de `auth`, `RutasApiTest` y `ArquitecturaModulosTest`.

## 2. Aplicación web

- [x] 2.1 Regenerar el contrato y reutilizar para `/invitacion` lo que toma el token del enlace (D2). Con pruebas.
- [x] 2.2 Página de la invitación: con cuenta, sin cuenta, la que ya no sirve y el corte (D2).
- [x] 2.3 "Ya eres parte de …" y la salida con otra sesión abierta (D3).
- [x] 2.4 Fotocheck (D5).

## 3. Verificación

- [x] 3.1 Pruebas en un navegador contra el backend real, en escritorio y celular, con los escenarios de `aplicacion/acceso` y el uso solo con teclado.
- [x] 3.2 Suite completa del frontend, con 0 fallos.
- [x] 3.3 Suite completa del backend con `mvn -o verify`, una vez, al final. Debe terminar con 0 fallos.
- [x] 3.4 Comparar con el prototipo 03 y enviar capturas al dueño.
- [x] 3.5 Actualizar los dos README, el `DISENO.md` 03 y el tiempo real en `docs/PLAN-FRONTEND.md`.
- [x] 3.6 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Programar cuando el dueño apruebe la propuesta.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
