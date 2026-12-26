# Proposal

## Why

La revisión de seguridad de ventas encontró operaciones que leen un registro sin esperar a quien lo está cambiando (issue #50). Si coinciden, la segunda borra lo que hizo la primera. Se ve al leer el código y todavía no se ha reproducido:

- editar un cliente mientras se le cobra puede devolverle la deuda ya pagada;
- anular un consumo del personal mientras se confirma la planilla puede dejarlo anulado y descontado a la vez;
- dos aportes al reporte del mismo día pueden perder uno.

Al preparar la corrección apareció otro caso igual: anular un periodo de planilla mientras se confirma otro que descuenta el mismo cargo.

## What Changes

- Editar un cliente ya no toca una deuda que otra persona está cambiando.
- Un consumo queda anulado o descontado, nunca las dos cosas. Quien llega segundo espera y recibe la respuesta de siempre.
- Anular un periodo devuelve a cada cargo lo que descontó, aunque otro periodo lo esté usando.
- El reporte del día conserva todos los aportes: consumos, cierres de caja y correcciones.
- Dos consumos a la vez en un día sin reporte se registran los dos. Hoy el segundo puede recibir un 409.
- Vender, devolver y anular usan cliente, caja y productos en el mismo orden. Una operación espera a la otra y las dos terminan.

No cambian rutas, permisos, montos ni códigos de error.

Fuera de alcance:
- revisar si hay datos ya guardados con este problema;
- repetir sola una operación que la base cancele por un choque;
- los choques de finanzas (#45 y #46), inventario (#39 y #40) y pagos de planilla (#35 a #37), que tienen su propio issue.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/cuentas-por-cobrar`: el saldo del cliente con operaciones a la vez.
- `tienda/ventas`: aportes simultáneos al reporte diario, y ventas, devoluciones y anulaciones a la vez.
- `tienda/planilla`: cargos que se anulan, se descuentan o se devuelven a la vez.

## Impact

- Módulo `ventas`: `ClientesServicio`, `VentasServicio.anular`, `DevolucionesServicio.devolver`, `ReportesDiariosServicio` y `RepositoriosVentas`.
- Módulo `personal`: `CargosServicio.anularCargo`, `PlanillaServicio.anular` y `RepositoriosPersonal`.
- Sin migraciones, rutas, permisos ni dependencias nuevas.
- `corregir-planilla-simultanea`, `permisos-ventas-y-aviso-deuda` y `cambiar-productos-con-plazo` tocan algunas de estas clases. No se contradicen, pero no conviene programarlos a la vez.
- Documentación: `backend/README.md` y `docs/seguridad/REGISTRO-AUDITORIA.md`.
