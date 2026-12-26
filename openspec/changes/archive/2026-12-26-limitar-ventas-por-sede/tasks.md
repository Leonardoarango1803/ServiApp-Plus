# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `VentasDeOtraSedeTest`, `PreciosPorSedeTest` y `SimuladoresPorSedeTest` con dos sedes y un usuario limitado a una. Cubrir cada fila de la tabla del design y cada escenario de las specs, y comprobar que no se guardó nada. Verificar que fallan antes de implementar.

## 2. Ventas y cobros

- [x] 2.1 Revisar la sede al anular un consumo del personal, corregir un reporte diario y repetir la clave de una venta (D1, D2).
- [x] 2.2 Revisar la sede en `CuentasCobrarServicio`: consultar, anular y repetir un cobro (D1, D2, D3).
- [x] 2.3 Limitar los documentos de un cobro a las sedes de la persona (D3).
- [x] 2.4 Filtrar el estado de cuenta y el saldo del cliente (D3).
- [x] 2.5 Exigir acceso a todas las sedes para el modo de ventas de la empresa (D5).

## 3. Precios, simuladores y mesa de ayuda

- [x] 3.1 Revisar la sede al cancelar un cambio de precio programado (D1).
- [x] 3.2 Revisar la sede en `PromocionesServicio` y en las promociones de una campaña (D5, D6).
- [x] 3.3 Filtrar por sede `lineasVendidas` y el resumen del cliente (D4).
- [x] 3.4 Guardar las sedes de un escenario, con su migración, y usarlas al leerlo y compararlo (D4).

## 4. Documentación y verificación

- [x] 4.1 Documentar la regla en `backend/README.md`.
- [ ] 4.2 Contrastar la tabla del design con los 12 hallazgos del informe privado, que tiene el dueño. **Queda pendiente:** el dueño aceptó archivar sin esta comparación, anotada en el registro.
- [x] 4.3 Correr las pruebas de `ventas`, `precios`, `simuladores`, `mesaayuda`, `caja` y `plataforma`, `RutasApiTest` y `ArquitecturaModulosTest`.
- [x] 4.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1080 pruebas en 206 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: dos pasadas; la última, sin defectos de este cambio.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #16, cuando el dueño lo pida.
