# Tasks

## 1. Base

- [x] 1.1 `GestorSesion`: crear la contraseña con la clave temporal y entrar, con el turno entre pestañas (D3). Pruebas en `sesion.test.ts`.
- [x] 1.2 Leer el token del enlace, con `#` y sin él, y quitarlo de la dirección antes de cualquier llamada (D2). Validar la contraseña (D5). Con pruebas.
- [x] 1.3 La hoja líquida se desliza de un lado al otro (D7).

## 2. Pantallas

- [x] 2.1 "Olvidé mi contraseña" y "Revisa tu correo", en `/recuperar` (D6).
- [x] 2.2 "Crea tu contraseña" y "Este enlace ya no sirve", en `/contrasena` (D1, D2, D4).
- [x] 2.3 En la entrada: botón para recuperar, clave temporal vigente y vencida, y la sugerencia tras cinco fallos (D3).
- [x] 2.4 Aviso de tienda en preparación, con el botón para revisar otra vez (D8).

## 3. Verificación

- [x] 3.1 Pruebas en un navegador contra el backend real, en escritorio y celular: un caso por escenario del delta. Los enlaces se leen del correo que recibe la prueba. Incluir el uso solo con teclado.
- [x] 3.2 Correr toda la suite del frontend: tipos, unidades y navegador. Debe terminar con 0 fallos. Resultado: 50 de unidad y 67 de navegador, 0 fallos; 3 omitidas porque solo aplican a un tamaño de pantalla.
- [x] 3.3 Comparar con el prototipo 03 y enviar capturas al dueño.
- [x] 3.4 Actualizar `backend/README.md` (cómo configurar `CONTRASENA_URL_ENLACE`), `frontend/README.md`, el `DISENO.md` 03 y el tiempo real en `docs/PLAN-FRONTEND.md`.
- [x] 3.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: 1 medio y 7 bajos corregidos, y 1 bajo del backend, anterior, anotado.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-31. Revisión, cierre y subida autorizados el mismo día.
- El backend no cambia. Si al programar hiciera falta tocarlo, avisar antes y correr también su suite completa.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
