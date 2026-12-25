# Design

## Context

`producto.precio` y `producto.costo` no admiten vacío y empiezan en 0. `ProductosServicio.aplicar` convierte en 0 lo que no se envía, tanto al crear como al editar. Lo mismo pasa con los modelos, y sus variantes copian el precio y el costo al generarse.

Muchos módulos leen el precio del catálogo: ventas, tienda web, precios, simuladores y reportes. En una sede puede regir un precio propio en vez del precio base.

Quién creó cada producto ya se guarda (`creado_por`), pero ninguna respuesta lo muestra.

## Goals / Non-Goals

**Goals:** que se pueda registrar y guardar mercadería nueva sin esperar el precio, sin que se venda por error, y que quien administra vea qué falta.

**Non-Goals:** cambiar cómo se calcula el precio sugerido o quién ve los costos.

## Decisions

### D1. Una marca, no un precio vacío

`producto` y el modelo llevan la columna `sin_precio`. Mientras está activa, el precio guardado es 0. Hacia afuera, la ficha responde `precio` vacío, `sinPrecio` verdadero y sin margen ni aviso de margen negativo.

Descartado: permitir que `precio` quede vacío en la base. Todos los módulos que lo leen tendrían que revisarlo, y uno olvidado fallaría.

La marca se quita al fijar cualquier precio, incluido 0, que sigue sirviendo para algo que se regala. No vuelve a ponerse: un producto con precio no puede quedar sin él.

### D2. Sin precio vigente no se vende

`VentasServicio.calcular` rechaza la línea si el producto no tiene precio base ni precio propio en la sede. Con precio propio en la sede sí se vende ahí. El cálculo previo responde igual, para que se sepa antes de cobrar.

Se rechaza aunque la solicitud traiga `precioUnitario`: si no, bastaría con escribirlo. Tampoco lo permite `VENTAS:DESCONTAR`.

Falta de costo no impide vender. Un producto con precio y sin costo se vende como hoy, y el costo llega con su primera compra.

El stock no cambia: un producto sin precio se compra, ingresa, se cuenta y se traslada.

### D3. En la tienda web aparece solo cuando tiene precio

Se puede publicar antes. `Vitrina` lo deja fuera mientras no tenga precio base, igual que a un producto desactivado, y en un carrito sale como `NO_DISPONIBLE`. De un modelo se muestran solo las variantes con precio.

La vitrina no depende de la sede de entrega, así que un producto con precio solo en una sede no aparece. Se corrige poniéndole precio base.

### D4. Un permiso en Inventario

`INVENTARIO:PRECIOS` permite poner costo y precio en la ficha del producto, en la del modelo y en el precio propio de una variante. Se pide además de `INVENTARIO:EDITAR`.

Sin él, una solicitud que trae costo o precio responde 403, aunque el valor sea el mismo que ya tiene. Así no hay forma de averiguar un costo probando valores.

Descartado: usar `PRECIOS:CAMBIAR`. El módulo Precios es opcional, y sin él nadie podría poner precios. Ese permiso sigue sirviendo en la pantalla Precios, donde también se completa un producto.

El rol Administrador lo recibe solo. No se agrega a otros roles, como en los permisos anteriores.

### D5. Lo que no se envía no cambia

Al editar, un costo o un precio ausente conserva el valor actual. Sin esto, el almacenero borraría el precio al corregir un nombre. Al crear, un precio ausente deja el producto sin precio, y un costo ausente, en 0.

### D6. Modelos y variantes

- Un modelo sin precio genera variantes sin precio.
- Al poner precio al modelo, lo toman todas las que no tienen precio propio, como hoy.
- Al poner costo al modelo, lo toman las variantes con costo 0. Las que ya tienen costo no cambian.
- Una variante puede tener precio propio aunque el modelo no lo tenga. Quitárselo responde 422 `MODELO_SIN_PRECIO`, porque quedaría otra vez sin precio.

### D7. Lista de pendientes

`GET /api/v1/productos?sinPrecio=true`, con `INVENTARIO:VER`, usa la búsqueda y las páginas que ya existen. Cada producto lleva `creadoPor`, con el nombre, y `creadoEn`. El nombre sale de `UsuariosEmpresa`, que solo da usuarios activos: si la persona ya no lo está, llega sin nombre. Los inactivos se excluyen con el filtro de estado.

### D8. Precios y simuladores

- Un cambio por porcentaje omite los productos sin precio con motivo `SIN_PRECIO`. Con el precio sugerido sí se completan, si tienen costo.
- Un precio programado se aplica en su fecha. Hasta entonces, el producto sigue sin precio.
- "Margen bajo" no los incluye: su lista es la de pendientes.
- En simuladores y reportes siguen contando con precio 0, como hoy.

### D9. El primer costo conocido vale para todo el stock

Si el costo promedio es 0 y entra mercadería con costo, el promedio pasa a ser ese costo, aunque ya hubiera unidades. Hoy 10 unidades sin costo y 5 a 20.00 dan 6.67, y el precio sugerido sale demasiado bajo.

El sistema ya trata el costo 0 como "falta el costo" en el precio sugerido. Los movimientos anteriores del kárdex no se corrigen.

### D10. Productos que hoy tienen precio 0

No se sabe si alguien les puso 0 o los dejó vacíos. Se separan por su historia:

| Producto con precio 0 | Queda |
|---|---|
| Nunca se vendió | Sin precio |
| Ya se vendió alguna vez | Con precio 0, y se sigue vendiendo |

Un modelo en 0 queda sin precio solo si ninguna de sus variantes se vendió.

Descartado: dejar todos sin precio. Una empresa que vende con el precio escrito a mano dejaría de vender el día de la actualización. Descartado también dejarlos todos en 0, porque los olvidados se seguirían vendiendo a S/ 0.00.

## Risks / Trade-offs

- [Quien hoy pone precios con `INVENTARIO:EDITAR` deja de poder hacerlo] → El administrador da el permiso al rol. Rige en la siguiente solicitud.
- [Un producto sin precio llega al mostrador y no se puede cobrar] → Es lo que se decidió. La lista de pendientes lo muestra con quién lo creó.
- [Un producto que ya se vendió en 0 por olvido se sigue vendiendo así] → Se encuentra buscando precio 0 en el reporte de stock, y se corrige poniéndole precio.
- [La primera mercadería entró gratis y la segunda con costo: el promedio sube al de la segunda] → Es poco común y deja un precio sugerido más alto, no más bajo.
- [El cambio `limitar-combinaciones-variantes` toca los mismos archivos de modelos] → Se programa después de que ese cambio esté guardado.

## Migration Plan

Una migración en la base de control agrega el permiso al módulo INVENTARIO. Otra en cada empresa agrega las dos columnas y aplica D10 con las líneas de venta registradas. Los números se toman al programar. Ningún precio ni costo guardado cambia.
