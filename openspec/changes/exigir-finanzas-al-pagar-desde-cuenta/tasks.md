# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Partir de `main` de GitHub, que ya incluye `limitar-compras-por-sede`. Se trae cuando el dueño lo pida; sin eso no se empieza.
- [ ] 1.2 Agregar a `ComprasDesdeCuentaTest` una prueba por escenario de las dos specs, con una persona que tiene los permisos de compras y no `FINANZAS:OPERAR`, y otra que tiene los dos. Comprobar los saldos, la deuda y que no quede una compra ni un abono guardado. Verificar que los tres rechazos fallan con el código actual y que las anulaciones ya pasan.

## 2. Corrección

- [ ] 2.1 En `SoporteCompras.validarPago`, exigir `FINANZAS:OPERAR` con origen `CUENTA`, junto a la comprobación del fondo (D1). Verificar con 1.2 en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: el permiso al pagar desde una cuenta, en compras y en finanzas, y el aviso para los roles que hoy pagan sin él.
- [ ] 3.2 Correr los paquetes `compras` y `finanzas`, `RutasApiTest` y `ArquitecturaModulosTest`. Todos en verde, en especial `ComprasPorSedeTest.pagosDesdeLaCuentaDeOtraSede`, que debe seguir probando la sede y no el permiso.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #44`, cuando el dueño lo pida.
