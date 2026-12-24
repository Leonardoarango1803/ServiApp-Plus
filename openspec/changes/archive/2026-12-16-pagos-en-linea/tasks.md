## 1. Base

- [x] 1.1 Crear el módulo Maven `tienda/pagos` (`pe.gestion.pagos`) y registrarlo en el `pom.xml` raíz y en `app`. Verificar `ArquitecturaModulosTest`.
- [x] 1.2 Escribir la migración de control: catálogo `pasarela` con `SIMULADA`, módulo `PAGOS_EN_LINEA` con sus permisos y planes, y `cuenta_pasarela_directorio`. Agregar la gestión del catálogo para ADMIN y la regla de `MODELO_NO_DISPONIBLE`.
- [x] 1.3 Escribir la migración de empresa: `cuenta_pasarela`, `cobro`, `cobro_evento`, `reembolso`, y el medio `PAGO_EN_LINEA` no editable ni en efectivo.

## 2. Cuentas de pasarela

- [x] 2.1 Implementar el cifrado AES-GCM con `PAGOS_CLAVE_CIFRADO` y el enmascarado de credenciales en vistas, registros y errores.
- [x] 2.2 Implementar la conexión, la verificación y activación (producción después de prueba), la desactivación y la eliminación (409 `COBROS_EN_CURSO`). Probar que ninguna respuesta incluye una credencial completa.

## 3. Pasarelas

- [x] 3.1 Definir `PasarelaPago` y el registro de implementaciones por código.
- [x] 3.2 Implementar `PasarelaSimulada`: cobros en memoria, página de pago con los tres resultados, notificaciones firmadas con HMAC, consulta y reembolsos.

## 4. Cobros

- [x] 4.1 Implementar `CobrosEnLinea.crearCobro` con su vencimiento y 503 `PASARELA_NO_DISPONIBLE`, y el evento `CobroCambiado`.
- [x] 4.2 Implementar la ruta pública de notificaciones: resolver la empresa por token, verificar la firma (401), procesar después de responder y deduplicar los eventos.
- [x] 4.3 Implementar la aplicación del estado con consulta a la pasarela, la verificación de monto y moneda (`EN_REVISION`) y el retorno del cliente.
- [x] 4.4 Crear `CobrosProgramados`, que consulta los cobros sin cambios y expira los vencidos. Probar la notificación perdida.
- [x] 4.5 Implementar los reembolsos total, parcial y manual con 422 `REEMBOLSO_EXCEDIDO`, y la conciliación con totales.

## 5. Tienda y ventas

- [x] 5.1 Ofrecer en tiendaweb el pago en línea en el canal `WEB` y el tiempo para pagar. Implementar los estados `ESPERANDO_PAGO`, `PAGADO`, `EXPIRADO` y `PAGADO_SIN_STOCK`, con la reserva atada al cobro y las transiciones por `CobroCambiado`.
- [x] 5.2 Exigir reembolso al cancelar un pedido pagado. Implementar el pago `PAGO_EN_LINEA` fijo en la venta de entrega y el aviso al anular la venta.

## 6. Cierre

- [x] 6.1 Escribir una prueba de punta a punta con la pasarela simulada:
  1. conectar y verificar la cuenta;
  2. pedido por el canal `WEB` con pago aprobado por notificación;
  3. entrega con venta;
  4. un pedido expirado;
  5. un pago tardío sin stock;
  6. un reembolso parcial;
  7. una notificación falsificada;
  8. la conciliación del período.
- [x] 6.2 Documentar en `backend/README.md` los pagos en línea: módulo, pasarelas, cuentas, estados, notificaciones, reembolsos, conciliación, cómo agregar una pasarela y variables de entorno. Correr la suite completa (`mvn -o test`) sin fallos.
