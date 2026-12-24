# Design

## Context

- **Motor de promociones.** Vive en precios (`PromocionesVentaServicio`) y se expone por `compartido.api.PromocionesVenta`. Lo usan la venta detallada, el cálculo previo, la tienda web (desde `tienda-web`) y el simulador. Elige la mejor promoción por línea y registra los usos de los cupones con bloqueo del cupón.
- **Venta.** Gana `origen` y `pedido_web_numero` con `tienda-web`. El pedido web guarda su canal.
- **Simuladores.** Leen el período base desde `VentasApi.lineasVendidas` y guardan escenarios de tipo PROMOCION o PRECIO.
- **Bandeja de pendientes.** Se alimenta de las fuentes de `FuenteVencimientos`.

## Goals / Non-Goals

**Goals:**
- Un solo motor que decide qué rige según el canal, el horario y el cupo, para el mostrador, la tienda, el simulador y la campaña.
- El cupo nunca se pasa, ni siquiera con pedidos y ventas concurrentes.

**Non-Goals:**
- Listas de precios por canal.
- Programas de puntos.
- Envíos de marketing.

## Decisions

### D1. Canal en el cálculo
`tienda-web` deja en `PromocionesVenta.calcular` un parámetro `canal` (MOSTRADOR, WHATSAPP o WEB) que hoy se ignora. Este cambio lo usa en el motor. Si `tienda-web` no lo hubiera agregado, se agrega aquí, con la firma anterior como sobrecarga con MOSTRADOR.
- La venta detallada pasa MOSTRADOR.
- `registrarDePedido` pasa el canal del pedido.
- La tienda pasa el canal del carrito.

La columna `venta.canal` tiene el valor por defecto `'MOSTRADOR'`. Las tablas `promocion_canal` y `cupon_canal` están vacías cuando rige en todos los canales. El motivo `CANAL` se suma a los de cupón no válido.

### D2. Horario y precio de oferta
`promocion` gana `hora_desde`, `hora_hasta`, `cupo`, `max_por_pedido` y el tipo `PRECIO_OFERTA` con `precio_oferta`. El filtro de vigencia agrega la hora de Lima del momento del cálculo. `PRECIO_OFERTA` se evalúa como una regla más en la elección del mayor descuento.

### D3. Cupo transaccional
La tabla `promocion_cupo_uso (promocion_id, referencia, tipo VENTA|PEDIDO, unidades, liberado)` registra cada consumo. `PromocionesVenta` se amplía con:
- `consumirCupo(referencia, lineas)`: bloquea la fila de cada promoción con cupo (`FOR UPDATE`), recalcula lo restante y asigna unidades a cada línea, partiéndola si el cupo no alcanza;
- `liberarCupo(referencia)`;
- `pasarCupoAVenta(pedidoRef, ventaId)`.

El cálculo sin guardar muestra el cupo restante sin bloquear. El registro del pedido y la venta consumen dentro de su transacción. Si al consumir el cupo resulta menor que lo calculado, el registro web responde 409 `PRECIOS_CAMBIARON` con el cálculo nuevo, que es la regla de precios cambiados que ya existe.

Una línea partida se guarda como dos líneas del mismo producto, una con la oferta y otra sin ella. Así reportes y rentabilidad no cambian.

*Alternativa descartada:* contar el cupo con las ventas al vuelo, que deja pasar el cupo con pedidos concurrentes.

### D4. Campañas en precios
Las campañas viven en el módulo de precios, que ya tiene las promociones y los cupones. Sus tablas son:
- `campana`: código, nombre, descripción, desde, hasta, estado manual (BORRADOR o CANCELADA, o nulo), banner;
- `campana_canal`;
- `campana_destacado`: producto o modelo;
- `promocion.campana_id` y `cupon.campana_id`, con índice que permite a lo sumo una campaña por promoción o cupón;
- `fecha_especial`: nombre, mes, día, año opcional, origen PLATAFORMA o EMPRESA, oculta.

Las fechas de la plataforma se siembran con una lista fija que no depende de la base de control. Las fechas móviles, como el Día de la Madre (segundo domingo de mayo), se calculan con una regla por código.

La página pública vive en tiendaweb y lee la campaña por el contrato nuevo `compartido.api.CampanasConsulta`.

### D5. Resultados y simulación
- **Resultados de campaña.** Leen `VentasApi.lineasVendidas` con el filtro de canales, que se agrega al contrato, y de campaña, a través de la promoción o el cupón de la línea. El período base tiene la misma duración, justo antes del inicio.
- **Simulador.**
  - Filtra el período base por canal.
  - Aplica el cupo como tope acumulado día a día sobre las unidades estimadas.
  - Simula una campaña con el mismo motor en modo simulación: líneas sintéticas por producto y día, con el mayor descuento por línea.
  - El escenario `CAMPANA` guarda su entrada y su resultado congelados, como los demás.

### D6. Fuentes de reporte y bandeja
- Las vistas de `VENTAS` y `VENTAS_LINEAS` se reemplazan para agregar `canal` y `campana`.
- `FuenteFechasEspeciales` (fuente `FECHA_ESPECIAL`) calcula las próximas ocurrencias dentro de la anticipación configurada (parámetro de empresa `DIAS_AVISO_FECHA_ESPECIAL`, 21 por defecto) que no tienen una campaña cuyo rango las cubra.

### D7. Nombres de las rutas
Las rutas siguen la convención de `backend/README.md`. Las campañas son `/api/v1/campanas/{campanaId}`, y cancelar una es `POST /api/v1/campanas/{campanaId}/cancelacion`. El calendario y los resultados son consultas que dicen lo que devuelven: `GET /api/v1/campanas/calendario?desde=&hasta=` y `GET /api/v1/campanas/{campanaId}/resultados`. El canal es un filtro en la consulta: `?canal=WHATSAPP`.

## Risks / Trade-offs

- **[Más reglas en el motor de promociones]** → Se prueba la matriz de canal, horario, cupo y máximo con escenarios de mostrador y de tienda. La regla del mayor descuento no cambia.
- **[Líneas partidas por el cupo]** → Son líneas normales del mismo producto. El ticket las muestra juntas con su detalle.
- **[Cupo consumido por pedidos que nunca se entregan]** → Se libera cuando el pedido vence, se cancela o expira, con los mismos plazos que las reservas.
- **[Fechas móviles mal calculadas]** → Pruebas de las reglas de varios años.

## Migration Plan

1. Migraciones aditivas de empresa: precios y ventas. Las ventas existentes quedan con canal `MOSTRADOR` y las promociones y cupones existentes sin canales, es decir, en todos.
2. Sin variables de entorno nuevas.
