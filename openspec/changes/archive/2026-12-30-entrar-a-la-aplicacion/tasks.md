# Tasks

## 1. Backend

- [x] 1.1 Prueba con dos renovaciones a la vez, y otra con renovación y cierre a la vez. Verificar que fallan con el código actual.
- [x] 1.2 Uso único atómico (D2). Verificar con 1.1 en verde.
- [x] 1.3 Cookie al entrar, elegir empresa, renovar y salir (D1). Probar sus atributos, que el token no salga en la respuesta y que sin cookie responda 401.
- [x] 1.4 Adaptar las pruebas que leen el token de la respuesta. Correr el paquete `auth`, las de operadores, invitaciones y auditoría, `RutasApiTest` y `ArquitecturaModulosTest`.

## 2. Base de la aplicación

- [x] 2.1 Crear `frontend/` con las dependencias de D5, revisión de tipos y pruebas. En desarrollo, la web y la API salen por la misma dirección.
- [x] 2.2 Generar el contrato, con nombres completos (D6), y el cliente: sesión en memoria, una sola renovación, turno entre pestañas y errores (D3, D4). Con pruebas.
- [x] 2.3 Colores, letra, paisaje y piezas compartidas de los prototipos 01 y 03, en los cuatro momentos del día.

## 3. Pantallas

- [x] 3.1 Entrada, elección de empresa y sin empresa.
- [x] 3.2 Marco: cabecera, menú por áreas, barra de celular, cambio de empresa y salir.
- [x] 3.3 Inicio sencillo, módulo sin pantalla, sin acceso y dirección que no existe.

## 4. Verificación

- [x] 4.1 Pruebas en un navegador contra el backend real: los escenarios de `aplicacion/acceso` y `aplicacion/marco`, en escritorio y celular.
- [x] 4.2 Comparar con los prototipos 01 y 03 y enviar capturas al dueño.
- [x] 4.3 Escribir `frontend/README.md`, actualizar `backend/README.md` y anotar el tiempo real en `docs/PLAN-FRONTEND.md`.
- [x] 4.4 Correr la suite completa del backend con `mvn -o verify`, una vez, al final. Debe terminar con 0 fallos. Resultado: 1161 pruebas, 0 fallos y 1 omitida; repetida tras las correcciones de 4.5: 1167 pruebas, 0 fallos y 1 omitida.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: 1 alto, 1 medio y 6 bajos corregidos; 2 medios y 1 bajo anteriores quedan anotados.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-29, con la tecnología y las dependencias de D5. Revisión, cierre y subida autorizados el 2026-12-30.
- Archivar con sincronización de specs y hacer el commit con `Closes #22`, cuando el dueño lo pida.
