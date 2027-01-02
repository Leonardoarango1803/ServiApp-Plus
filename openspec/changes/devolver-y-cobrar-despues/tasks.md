# Tasks

## 1. Antes

- [x] 1.1 Acordar con la sesión de backend las cuatro cosas de D2, en el cambio `rutas-para-devolver-y-cobrar`. Los grupos 3 y 5 no las esperan, salvo el número de venta.
- [ ] 1.2 Regenerar el contrato cuando estén en `main`.

## 2. Devolver

- [ ] 2.1 Elegir líneas y cantidades, con el cálculo del backend (D4).
- [ ] 2.2 Registro único: doble toque, corte y recarga (D3). Probar cortando la respuesta.
- [ ] 2.3 Mostrar lo devuelto en la venta.

## 3. Por cobrar

- [x] 3.1 Dirección, pestaña y lista de la sede (D1, D5).
- [x] 3.2 Cliente: ventas pendientes y movimientos.
- [x] 3.3 Registrar un cobro, con la sede que se ve y sin repetirlo (D3, D5). Incluye a quien cobra sin ver las cuentas.
- [x] 3.4 Anular un cobro, y llegar a él desde una venta que no se puede anular (D6).

## 4. Equipo

- [ ] 4.1 Elegir a alguien del equipo, con su descuento (D7).
- [ ] 4.2 "A su sueldo", entero o en parte, y el aviso posterior.

## 5. Rebaja y cupón

- [x] 5.1 Rebajar una línea (D8), con pruebas de la cantidad y la promoción.
- [x] 5.2 Cupón y sus motivos (D9).
- [x] 5.3 Abrir una venta guardada antes de este cambio.

## 6. Verificación

- [ ] 6.1 Pruebas en un navegador contra el backend real, en escritorio y celular: los escenarios de las dos specs, y un recorrido que vende a cuenta, devuelve una parte, cobra el resto y cuadra la caja.
- [ ] 6.2 Revisar a 360 px, con teclado, en los cuatro momentos del día y con menos movimiento.
- [ ] 6.3 Comparar con el prototipo y enviar capturas al dueño.
- [ ] 6.4 Actualizar `frontend/README.md`, el `DISENO.md` del prototipo y `docs/PLAN-FRONTEND.md`, con el tiempo real.
- [ ] 6.5 Correr `tsc`, Vitest y todas las pruebas de navegador, una vez, al final.
- [ ] 6.6 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Avance

- Devolver y Equipo están escritos con las formas acordadas, pero se probaron contra un intermediario temporal. Se marcan cuando pasen contra las rutas reales.
- `src/api/esquema.d.ts` tiene a mano las rutas acordadas: se reemplaza al regenerarlo (1.2), antes del commit.
- Boleta, factura y cupones se ofrecen según `GET /ventas/configuracion`. El menú filtra por permisos, así que un cajero no sabía si la empresa los tiene.

## Workflow follow-up

- Aprobada por el dueño el 1 de enero de 2027, con las pantallas y el cambio del backend. Alguien puede cobrarse a sí mismo: se avisa y no se bloquea.
- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
