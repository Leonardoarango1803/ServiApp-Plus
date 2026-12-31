# Design

## Context

`VentasServicio.calcular` arma las líneas tanto para la venta como para el cálculo previo. Acepta `descuento` y `precioUnitario` de cualquiera con `VENTAS:CREAR`. La entrega de un pedido web no pasa por ahí: usa los precios ya guardados en el pedido.

Anular un cobro usa `RegistroCaja`, que busca primero la caja abierta de quien opera. Si no tiene una y la sede no obliga a usar caja, no registra nada, y la caja que cobró queda con un faltante.

La deuda de una persona son sus cargos pendientes, que lleva el módulo Personal. Lo que gana está en sus condiciones de pago.

## Goals / Non-Goals

**Goals:** que bajar un precio y anular un cobro queden en manos de quien la empresa decida, y que nadie se endeude con su sueldo sin saberlo.

**Non-Goals:** cambiar cómo se calculan las promociones o la planilla.

## Decisions

### D1. Un precio menor es un descuento

El permiso se pide si una línea trae `descuento` mayor que cero o un `precioUnitario` menor al vigente en la sede. Si solo cubriera el descuento, se daría por el precio.

Un precio igual o mayor no lo pide, ni un descuento de 0. Si alguien sube el precio y descuenta la diferencia, hay un descuento y sí lo pide.

Se revisa en `calcular`, que usan las dos rutas, para que la pantalla lo sepa antes de cobrar. Responde 403 `ACCESO_DENEGADO` con el campo de la línea, y no se registra nada.

Descartado: dejar pasar el cálculo previo y rechazar solo la venta. El cajero se enteraría con el cliente delante.

### D2. El permiso no se reparte solo

El rol Administrador recibe siempre todos los permisos de los módulos contratados. A los demás roles no se les agrega, como en los permisos anteriores.

Descartado: dárselo a los roles que ya tienen `VENTAS:ANULAR`. Se parece a lo que muestra el diseño, pero cambiaría roles que la empresa armó a su manera.

### D3. Anular un cobro es del mismo permiso que anular una venta

Quien puede anular ventas dirige la sede, y con `VENTAS:ANULAR` basta. No hace falta tener también `VENTAS:COBRAR`.

### D4. El efectivo sale de donde entró

El movimiento de caja del cobro guarda su referencia. Al anular, si esa sesión sigue abierta, el egreso va ahí, sin importar quién anula ni qué caja indique. Si ya cerró, se resuelve como hoy: la caja propia, la indicada o la única abierta de la sede.

`RegistroCaja` recibe para esto la referencia de la operación original. Los demás usos no cambian.

### D5. El próximo pago es una estimación

| Cómo cobra | Con qué se compara |
|---|---|
| Sueldo fijo | Su sueldo vigente del periodo |
| Por día | Los ingresos de su último periodo regular confirmado |

La deuda es la suma de sus cargos pendientes, más lo que se le va a cargar. Hay aviso si la supera. No se descuentan faltas ni pagos a cuenta del periodo en curso, porque aún puede cambiar.

No hay aviso si no se puede estimar: sin el módulo PLANILLA, sin periodos confirmados para quien cobra por día, sin sueldo o con pago al término.

Personal responde solo sí o no, y ventas no recibe montos.

### D6. Dónde aparece el aviso

- En el cálculo previo, si trae un pago con el medio de planilla. Se compara hasta el total de la venta.
- En la respuesta de la venta y en la del consumo anotado en modo de total del día.

El campo es `superaProximoPago`. Solo viene cuando es verdadero, así que no distingue "no supera" de "no se pudo estimar".

Descartado: una ruta que reciba a la persona y un monto. Serviría para averiguar su sueldo probando montos, sin armar una venta.

## Risks / Trade-offs

- [Con el cálculo previo todavía se puede averiguar un sueldo, mirando cuándo aparece el aviso. La revisión de seguridad mostró que puede llegar al monto exacto, no solo a uno aproximado] → Se reduce, no se elimina. La única forma de cerrarlo es avisar recién al confirmar, cuando la compra ya está cargada.
- [Una empresa cuyos vendedores dan descuentos deja de poder hacerlo al actualizar] → El administrador da el permiso al rol. Rige en la siguiente solicitud.
- [El precio sube entre el cálculo y la venta, y la pantalla envía el anterior] → Responde 403. La pantalla envía el precio solo si alguien lo cambió.
- [Quien cobra por día y trabajó poco el último periodo recibe el aviso antes] → Solo avisa, y se corrige con el siguiente periodo.

## Migration Plan

Una migración en la base de control agrega `VENTAS:DESCONTAR` al módulo VENTAS, con el número libre siguiente al programar. No cambia ventas ni cobros registrados.
