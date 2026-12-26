# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `GastosYAlquileresSimultaneosTest`, con la ayuda `aLaVez`, con los seis casos de la propuesta.
- [x] 1.2 Agregar el reporte del día que coincide con la desactivación de su cuenta.
- [x] 1.3 Agregar una prueba que revise que todos los métodos públicos con transacción de los dos servicios piden el turno (D1).
- [x] 1.4 Verificar que fallan con el código actual. Si alguna no falla, revisar la prueba y avisar al dueño. Resultado: fallan las 8.

## 2. Corrección

- [x] 2.1 Pedir el turno al empezar cada método de `GastosFijosServicio` y `AlquileresServicio` (D1).
- [x] 2.2 Revisar la cuenta después de bloquearla en `CuentasAutomaticasServicio` (D2). Verificar con las pruebas anteriores en verde.
- [x] 2.3 Correr la clase nueva diez veces seguidas sin fallos.

## 3. Documentación y verificación

- [x] 3.1 Escribir en `backend/README.md` el comportamiento, el turno dentro del orden de bloqueos y las consultas (D3). Probar las consultas con datos correctos y descuadrados.
- [x] 3.2 Correr las pruebas de `finanzas`, `ventas`, `caja` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1117 pruebas en 211 clases, 0 fallos y 1 omitida.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: queda un riesgo medio-bajo, aceptado por el dueño y registrado en #54.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-26, sin cambios.
- Archivar con sincronización de specs y hacer el commit con `Closes #53`, cuando el dueño lo pida.
- Quitar de #46 los dos casos de alquileres y dejarlo abierto con el resto.
