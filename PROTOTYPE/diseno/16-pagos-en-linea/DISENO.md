# Pagos en línea

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Vender > Pagos en línea. El botón "Prototipo" no es parte del producto: cambia el rol, la pasarela (cobrando, solo de prueba o sin conectar) y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

En las tiendas antiguas, el dinero viajaba por tubos de aire en unas cápsulas de latón. Aquí cada pago es una cápsula que sale del cliente, pasa por la pasarela y llega a tu cuenta.

El lugar de la cápsula dice en qué va el pago: en el primer tubo todavía no paga y corre su tiempo, detenida en la pasarela hay algo que revisar, y en el segundo ya va a tu cuenta. En celular el tubo es vertical.

Debajo está la resta completa: cobrado, menos comisión, menos devuelto, igual a lo que te queda.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Cobros | Ver el tubo, lo que te queda en el período, lo que falta resolver y la lista de cobros. Elegir fechas y descargar la lista |
| Un cobro | Ver dónde está, sus montos y qué pasó, y devolver todo o una parte |
| Tu pasarela | Conectar la cuenta de prueba y la real, revisarla, apagarla, cambiar sus claves o desconectarla |
| Pagar | Lo que ve el cliente en la pasarela, con botones para probar otros finales |
| Volver de pagar | Lo que ve el cliente al regresar: confirmando, pagado, rechazado o vencido |

Las dos últimas se abren con "Probar un pago".

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| El negocio conecta su propia cuenta y el dinero le llega a él | "Tu pasarela" y "Tu cuenta". ServiApp Plus no aparece en el camino del dinero |
| Las claves se guardan cifradas y solo se ven sus últimos 4 caracteres | Se escriben una vez. Para cambiarlas se escriben completas |
| Para cobrar de verdad, antes hay que probar | La tarjeta de cobros reales lo pide y no muestra su botón hasta entonces |
| Una cuenta con cobros sin terminar no se elimina | Dice cuántos son y sugiere apagarla |
| Con la cuenta real y la de prueba encendidas, cobra la real | El título de "Tu pasarela" dice con cuál cobra tu página |
| Los pagos de prueba se distinguen | Van en una lista aparte y el cliente ve un aviso amarillo |
| El cliente tiene de 10 a 60 minutos, 30 por defecto | Cada cápsula lleva su cuenta regresiva |
| Un pago rechazado se puede reintentar | El cliente ve cuánto tiempo le queda y el botón para intentar otra vez |
| Un monto distinto queda en revisión y el pedido no se da por pagado | Está en "Por resolver", con los dos montos |
| Un pago tardío sin stock espera a la tienda | Está en "Por resolver": entregar después o devolver |
| Se devuelve todo o una parte, con motivo y sin pasar de lo cobrado | Un solo diálogo, que dice el máximo |
| Si la pasarela no puede devolver, se anota la devolución hecha por fuera | Pide el número de la operación |
| Cancelar un pedido pagado devuelve el dinero | Al devolver todo, viene marcado "Cancelar también el pedido" |

## Quién ve qué

| Permiso | Rol de ejemplo | Qué puede hacer |
|---|---|---|
| `PAGOS_EN_LINEA:VER` | Quien solo puede ver | Cobros, totales y el detalle de cada uno |
| `PAGOS_EN_LINEA:REEMBOLSAR` | Encargado de pagos | Además, devolver dinero |
| `PAGOS_EN_LINEA:CONFIGURAR` | Administrador | Además, la pasarela |

Ofrecer el pago en línea y los minutos para pagar son datos de la tienda web, así que también piden `TIENDA_WEB:CONFIGURAR`. Cancelar el pedido al devolver pide `TIENDA_WEB:PEDIDOS`.

El módulo necesita Tienda web y viene en los planes de prueba y Profesional.

## Reglas

- "Te queda" es lo cobrado menos la comisión y lo devuelto. Si se devuelve todo, la comisión queda en contra.
- Solo suman los pagos confirmados. Los que esperan, vencen o están en revisión no cuentan.
- La tienda no decide si un pago llegó: siempre se comprueba con la pasarela, y "Qué pasó" dice cómo se supo.
- La dirección de avisos se pega en la cuenta de la pasarela. Cada cuenta tiene la suya.
- Las fechas libres llegan hasta hoy y abarcan 366 días como máximo, igual que en Reportes.
- La descarga trae lo mismo que se ve: esas fechas, ese estado y ese tipo de cobro. Sus sumas coinciden con la resta de arriba. Basta el permiso de ver.
- Sin animación, si la persona pidió menos movimiento.

"Pasarela de ejemplo", con sus claves y direcciones, es inventada. La comisión del ejemplo es de 4 %.

## Falta en el backend

- **Una pasarela real:** el catálogo solo tiene la simulada, que no cobra de verdad. Hay que elegir con cuál empezar.
- **Cerrar un cobro en revisión:** nada lo saca de ese estado. No se puede aceptar ni devolver, el pedido sigue esperando el pago y la cuenta ya no se puede eliminar. Por eso el prototipo solo lo explica. Además, vencido el plazo, cada revisión automática vuelve a anotar el mismo aviso en el historial del pedido.

- **Descargar los cobros:** el backend no genera este archivo.

## En la tienda web

La bolsa del cliente y los pedidos que esperan pago o ya están pagados están en [Tienda web](../13-tienda-web/DISENO.md). Los pedidos 119 a 127 son los mismos en los dos, y cada cobro de hoy lleva a su pedido.

## Fuera de alcance

- **El catálogo de pasarelas:** lo maneja el equipo de ServiApp Plus. Está en [Gestión de empresas](../02-gestion-de-empresas/DISENO.md).
- **Comisión de ServiApp Plus por cobro, suscripciones y cobro con tarjeta en el mostrador:** la propuesta original los dejó fuera.
