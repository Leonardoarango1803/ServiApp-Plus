# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Crear `VentasPreciosPorSedeTest`, con una empresa PRO de dos sedes, "NORTE" y "CENTRO", un usuario con todos los permisos salvo el acceso a todas las sedes, asignado solo a "NORTE", y en cada sede ventas detalladas, una venta al crédito del mismo cliente, un cobro, un consumo del personal y un reporte diario. Agregar las pruebas de "Lectura de cobros y ventas de clientes de otra sede" y de "Resultados de campaña y simuladores por sede", y comprobar que lo de "NORTE" sigue como hoy.
- [ ] 1.2 Agregar las pruebas de "Cambios en ventas, cobros y precios de otra sede", de "Configuración de ventas y promociones de toda la empresa" y de "Repetición de una venta o un cobro de otra sede". Correr la clase y verificar que fallan antes de implementar.

## 2. Ventas y cobros

- [ ] 2.1 En `ConsumosPersonalServicio.anular`, `CuentasCobrarServicio.anularCobro` y `ReportesDiariosServicio.corregir`: 403 si la sede del registro no es del usuario, antes de cualquier cambio.
- [ ] 2.2 En `CuentasCobrarServicio`: `consultarCobro` con 404, `estadoCuenta` filtrado por las sedes del usuario y 409 en la repetición de `cobrar`. En `VentasServicio.registrar`: 409 en la repetición de una venta no visible.
- [ ] 2.3 En `ModoVentas.establecer`: sin sede, exigir acceso a todas las sedes. En `VentasApiServicio.resumenCliente`: solo las ventas de las sedes del usuario.

## 3. Precios, promociones y simuladores

- [ ] 3.1 En `PreciosServicio.cancelar`: 403 si el cambio es de una sede del que el usuario no tiene acceso.
- [ ] 3.2 En `PromocionesServicio`: `exigirSedes` en `crear`, `actualizar`, `pausar` y `reanudar`, con las sedes nuevas y las guardadas.
- [ ] 3.3 Filtrar las líneas vendidas por las sedes del usuario en `ResultadosCampanaServicio`, `SimulacionServicio` y `HistorialVentas`. Verificar con las pruebas de 1.1 y 1.2 en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar `backend/README.md`: la regla de sedes en cobros, consumos, reportes diarios, precios programados, promociones, campañas y simuladores, y que el modo de ventas y las promociones de toda la empresa los configura quien tiene acceso a todas las sedes; agregar el cambio a la lista de cambios cubiertos.
- [ ] 4.2 Correr las pruebas del área sin otro Maven en el árbol: `VentasPreciosPorSedeTest`, las clases de `pe.gestion.ventas`, `pe.gestion.precios`, `pe.gestion.simuladores` y `pe.gestion.mesaayuda`, `SedeEnConsultasTest`, `SedeEnOperacionesTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md` y marcar en la corrida 2 los hallazgos de ventas, precios, simuladores y mesa de ayuda como corregidos.
- [ ] 4.4 Correr la suite completa antes de las 22:30 y anotar el resultado.
