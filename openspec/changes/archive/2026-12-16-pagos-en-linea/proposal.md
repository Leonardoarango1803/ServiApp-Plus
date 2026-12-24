# Proposal

## Why

Vender en la página sin cobrar en línea obliga a pagar contra entrega, y eso trae pedidos que nadie recoge y pagos que no se pueden comprobar. Los negocios necesitan cobrar en el momento de la compra con tarjeta, Yape u otros medios, en su propia cuenta de una pasarela. La plataforma tiene que quedar lista para conectar varias pasarelas y, en el futuro, una pasarela propia.

## What Changes

- **Nuevo módulo contratable `PAGOS_EN_LINEA`.** Depende de `TIENDA_WEB` y entra en los planes PRUEBA y PRO.
- **Interfaz de pasarelas de pago.** Cada pasarela implementa:
  - crear un cobro con checkout alojado por la pasarela, para que la plataforma nunca toque datos de tarjeta;
  - consultar un cobro;
  - verificar las notificaciones firmadas;
  - reembolsar.

  La plataforma mantiene el catálogo de pasarelas que ofrece. Este cambio implementa la pasarela `SIMULADA`, para desarrollo, pruebas y demostraciones. Las pasarelas reales, como Mercado Pago, Culqi o Izipay, se agregan después sin cambiar la tienda.
- **Cuenta de pasarela del negocio.** El modelo de cobro es la cuenta propia: el dinero llega al negocio y la pasarela le cobra su comisión.
  - La empresa conecta su cuenta con credenciales cifradas que nunca se devuelven, en modo prueba o producción.
  - La conexión se verifica antes de activarla.
  - Se eligen los medios habilitados.
  - El modelo `PLATAFORMA`, donde la plataforma cobra y liquida al negocio, queda reservado para una pasarela propia futura.
- **Pago en línea en la tienda web.** En el canal `WEB`, el cliente puede pagar en línea:
  1. El pedido queda `ESPERANDO_PAGO`, con una reserva de stock por el tiempo para pagar (de 10 a 60 minutos).
  2. El cliente paga en la página de la pasarela y vuelve a la tienda.
  3. Al aprobarse el pago, el pedido queda `PAGADO`.
  4. Si no paga a tiempo, el pedido expira y libera la reserva.
- **Estados del pago confirmados con la pasarela.** La plataforma no confía en el contenido de la notificación ni en el retorno del cliente. El monto y la moneda se verifican. Las notificaciones repetidas no tienen efecto. Un proceso consulta los pagos sin respuesta.
- **Pago aprobado tarde.** Si llega después de expirado el pedido y ya no hay stock, el pedido queda pagado sin stock, para que la tienda entregue más tarde o reembolse.
- **Reembolsos.** Al cancelar un pedido pagado, se reembolsa total o parcialmente por la pasarela, o se registra un reembolso manual.
- **Venta con el pago en línea** al entregar, con el medio `PAGO_EN_LINEA` y la referencia del cobro.
- **Conciliación.** Listado de pagos con su estado, la comisión informada por la pasarela, el neto y los totales por período.

## Capabilities

### New Capabilities
- `plataforma/pasarelas-pago`: catálogo de pasarelas de la plataforma, modelos de cobro y pasarela simulada.
- `tienda/cuentas-pasarela`: conexión de la cuenta del negocio en una pasarela, con credenciales cifradas, verificación, modo y medios.
- `tienda/pagos-en-linea`: cobro de un pedido, estados del pago, notificaciones, consulta, expiración, reembolsos y conciliación.

### Modified Capabilities
- `tienda/pedidos-web`: se agregan los estados `ESPERANDO_PAGO` y `PAGADO`, el pago tardío y la cancelación con reembolso.
- `tienda/ventas`: se agrega el pago en línea como medio de la venta de un pedido.

## Impact

- **Código nuevo:** módulo Maven `tienda/pagos` (`pe.gestion.pagos`), con la interfaz `PasarelaPago`, la pasarela simulada, las cuentas, los cobros, las notificaciones y la conciliación.
- **Plataforma:**
  - catálogo `pasarela` en la base de control;
  - directorio de notificaciones para resolver la empresa desde la ruta pública de la pasarela.
- **Tiendaweb:** canal `WEB` con pago en línea y los estados nuevos.
- **Ventas:** el medio `PAGO_EN_LINEA` con la referencia del cobro.
- **Base de datos:**
  - control: módulo `PAGOS_EN_LINEA`, tablas `pasarela` y `cuenta_pasarela_directorio`;
  - empresa: tablas `cuenta_pasarela`, `cobro`, `cobro_evento` y `reembolso`, y el medio de pago semilla `PAGO_EN_LINEA`.
- **Configuración:** variable de entorno `PAGOS_CLAVE_CIFRADO` (AES-GCM con `javax.crypto`, sin dependencias nuevas).
- **Depende de:** `tienda-web`.
- **Fuera de alcance:**
  - pasarelas reales;
  - la pasarela propia de la plataforma con liquidaciones y comisión de plataforma;
  - suscripciones y cobros recurrentes;
  - pagos en el mostrador con POS.
