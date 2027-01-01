# Design

## Context

- `GET /ventas/{id}` pide `VENTAS:VER` y responde 404 si la venta es de otra sede. El resumen pide `VENTAS:REPORTE`, porque con el total del día el cajero podría calcular cuánto debe haber en el cajón antes de contar (#25).
- Una sede numera sus ventas con un correlativo propio. Hay un índice por sede y fecha, y otro único por sede y número.
- Una venta toma el precio de la sede o, sin él, el precio base, y saca el stock del almacén de tipo tienda de la sede si no se indica otro. Si no alcanza, la respuesta dice dónde hay.
- `GET /productos` pide `INVENTARIO:VER`, no agrupa por modelo y no trae el precio de la sede ni el stock.
- Ventas puede usar catálogo, inventario y almacenes directamente. Los precios de sede y los comprobantes llegan por interfaces de `compartido`, que pueden no estar disponibles.

## Goals / Non-Goals

**Goals:**
- Que las pantallas Vender y Ventas tengan todos sus datos con los permisos del cajero.
- Que el cajero no reciba más de lo que necesita.

**Non-Goals:**
- Reemplazar el resumen de ventas ni los reportes.
- Cambiar cómo se calcula o se registra una venta.

## Decisions

### D1. La lista no suma
La respuesta trae las ventas de la página y cuántas hay, sin importes acumulados. El total vendido sigue en el resumen, con su permiso.
Quien vea todas las ventas del día puede sumarlas a mano. El diseño ya lo acepta: el cajero necesita encontrar cualquier venta de su sede.

### D2. Solo hoy, salvo con el permiso del resumen
Sin `VENTAS:REPORTE`, pedir una fecha distinta de hoy responde 403 `ACCESO_DENEGADO`. Así nadie reconstruye lo vendido en un mes página por página.
Con el permiso se pide un rango de hasta 92 días, un trimestre. "Hoy" es el día en Perú, como en el resto del sistema.
Descartado: mostrar al cajero solo lo que él cobró. En una tienda cualquiera atiende el reclamo de un cliente.

### D3. Buscar por número devuelve una venta
`GET /ventas/busqueda?numero=` acepta `1396` o `B001-84`, sin importar mayúsculas ni espacios, y responde con la misma fila de la lista. Busca en una sola sede y en cualquier fecha. Si no existe, o es de una sede sin acceso, responde 404.
Los números son correlativos y alguien podría recorrerlos uno por uno. Ya es posible con las ventas de hoy, y cada consulta trae una sola venta. No se agrega un límite propio.
Un comprobante se busca solo si el módulo de facturación está activo. Las notas de crédito llevan a la venta que corrigen.

### D4. Búsqueda para vender en el módulo de ventas
`GET /ventas/productos` vive en ventas porque junta datos de catálogo, precios y stock con las reglas de una venta: la misma sede, el mismo almacén y el mismo precio. Pide `VENTAS:CREAR`.
Descartado: abrir `GET /productos` a quien vende. Trae datos de administración y no conoce la sede.

### D5. Un modelo es una sola tarjeta
La página se cuenta por tarjetas: un producto suelto o un modelo. La agrupación se hace en la base de datos, para que las páginas no partan un modelo en dos.
Cada tarjeta de modelo trae el precio más bajo, el stock sumado y cuántas variantes tiene y cuántas coinciden. Si coinciden algunas, pero no todas, y son 6 o menos, vienen listadas para agregarlas con un toque. Para abrir la tabla de tallas se pide la misma ruta con `modeloId`, que trae todas las variantes activas sin paginar.

### D6. Una letra suelta es una talla
En esta búsqueda, una palabra de una sola letra o un solo dígito debe coincidir con una palabra completa del nombre: "m" encuentra "Polo básico M" y no "Camisa". Las demás palabras buscan como hoy, en cualquier parte.
Un texto igual a un código o a un código de barras trae solo ese producto, con `exacto: true`, para que el lector lo agregue sin más toques.

### D7. Cuánto queda y dónde hay
`stock` es lo que la venta puede sacar de su almacén, que siempre es la tienda de la sede: el stock sin ubicación. Lo que está en un estante no lo descuenta la venta, así que sale en `otrosLugares` con su ubicación. Si contara como disponible, el cobro se rechazaría. No descuenta lo apartado por pedidos web, igual que al vender.
El stock de un modelo suma solo las variantes que tienen. Una sede sin almacén de tienda activo no puede buscar: responde `SIN_ALMACEN_TIENDA`.
Cuando es 0 o menos, `otrosLugares` dice dónde hay: por nombre de almacén en la misma sede y solo el total en las demás. Es la misma información que ya da una venta rechazada por falta de stock. Se consulta una vez por página, no por producto.

### D8. Productos sin precio y precios programados
Un producto sin precio en la sede sale con `sinPrecio: true` y sin precio, para que se sepa por qué no se vende. Los inactivos no salen.
La búsqueda no aplica los precios programados, porque es una consulta. Si uno se atrasa, el cálculo de la venta muestra el correcto antes de cobrar.

### D9. Categorías y fotos
`GET /categorias` y las dos consultas de fotos aceptan también `VENTAS:CREAR`. Son datos que la tienda web ya publica. Crearlas y editarlas no cambia.

## Risks / Trade-offs

- [Una empresa da `VENTAS:VER` a quien usaba los reportes y no puede listar otras fechas] → los reportes y el resumen no cambian, y la lista es nueva. Nadie pierde nada.
- [Un cajero que ya tiene `INVENTARIO:VER` lo conserva] → se explica en el README que puede quitarse. El prototipo de Ajustes se lo quita al rol de ejemplo.
- [Buscar en cualquier parte del nombre no usa índice] → es como la búsqueda de hoy. Se mide con 10 000 productos antes de cerrar el cambio.
- [Agrupar por modelo es una consulta nueva] → se prueba que la suma de las páginas da todas las tarjetas, sin repetir ni saltar.
- [En modo solo total del día no hay ventas que listar] → la lista responde vacía y la búsqueda de productos se niega como la venta.

## Migration Plan

- Sin migraciones. Las rutas se agregan y nada existente cambia de forma.
- Volver atrás: se despliega la versión anterior, y las pantallas nuevas dejan de funcionar.
