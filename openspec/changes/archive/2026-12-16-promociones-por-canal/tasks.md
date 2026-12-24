## 1. Canal y reglas de promociones

- [x] 1.1 Escribir las migraciones de empresa:
  - ventas: `venta.canal`, con el canal del pedido en `registrarDePedido`;
  - precios: `promocion_canal`, `cupon_canal`, horario, cupo, máximo por pedido, tipo `PRECIO_OFERTA` y `promocion_cupo_uso`.
- [x] 1.2 Agregar el canal a `PromocionesVenta.calcular`, con la sobrecarga MOSTRADOR, y a la venta, el cálculo previo, el pedido web y el resumen de ventas por canal. Agregar el motivo de cupón `CANAL`.
- [x] 1.3 Implementar `PRECIO_OFERTA`, el horario y el máximo por pedido en el motor y en la gestión de promociones, con sus validaciones.
- [x] 1.4 Implementar `consumirCupo`, `liberarCupo` y `pasarCupoAVenta` con bloqueo y líneas partidas. Conectarlos a la venta (y su anulación) y al pedido web (registro, cancelación, vencimiento y expiración), con 409 `PRECIOS_CAMBIARON` si el cupo cambió. Probar dos pedidos concurrentes por las últimas unidades del cupo.

## 2. Campañas

- [x] 2.1 Escribir la migración de campañas y fechas especiales con la semilla de fechas de Perú y las reglas de las fechas móviles.
- [x] 2.2 Implementar las campañas: alta, edición, vinculación con 409 `PROMOCION_EN_OTRA_CAMPANA`, estados derivados y cancelación que pausa promociones y cupones.
- [x] 2.3 Implementar el calendario con fechas propias y ocultas, y la fuente `FECHA_ESPECIAL` con `DIAS_AVISO_FECHA_ESPECIAL`.
- [x] 2.4 Implementar los resultados de una campaña por canal contra el período base. Agregar el filtro de canales a `VentasApi.lineasVendidas`.

## 3. Tienda web

- [x] 3.1 Mostrar los precios por canal y las ofertas relámpago (hora de fin y cupo restante opcional) en el catálogo público. Agregar la página pública de campaña con `CampanasConsulta`.

## 4. Simuladores y reportes

- [x] 4.1 Agregar al simulador el canal en el período base, en el aumento aprendido y en el resultado, el tope por cupo con el día de agotamiento, la simulación de campaña y el escenario `CAMPANA` con su comparación con lo real.
- [x] 4.2 Reemplazar las vistas de `VENTAS` y `VENTAS_LINEAS` con `canal` y `campana`, y registrarlos en el catálogo de campos.

## 5. Cierre

- [x] 5.1 Escribir una prueba de punta a punta:
  1. Campaña "Día de la Madre" con una oferta relámpago de 29.90 solo por WhatsApp (12:00 a 14:00, cupo 5, máximo 2) y un cupón solo web.
  2. Simulación de la campaña y escenario guardado.
  3. Pedidos por los dos canales y una venta de mostrador.
  4. Cupo agotado con línea partida, y un pedido cancelado que libera cupo.
  5. Resultados por canal y comparación con el escenario.
  6. Aviso de una fecha especial sin campaña.
- [x] 5.2 Documentar en `backend/README.md` los canales, las ofertas relámpago, las campañas y la simulación por canal. Correr la suite completa (`mvn -o test`) sin fallos.
