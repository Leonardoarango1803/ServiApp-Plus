## Why

La caja ya funciona, pero los productos, los precios y el stock solo se pueden cargar llamando al backend a mano. Sin estas pantallas ninguna tienda puede empezar a vender. Este cambio construye lo mínimo para abrir: crear productos, ponerles precio, ingresar mercadería, llevarla a la tienda y corregir lo que no cuadra.

El prototipo de Productos y almacén tiene catorce pantallas. Se divide en tres cambios, como Ventas y caja, y este es el primero.

## What Changes

**Productos**
- Buscar por nombre, código o lector, filtrar por categoría, y ver los que faltan reponer y los que esperan precio.
- Crear un producto, o uno con tallas, colores u otra característica, quitando las combinaciones que no se venden.
- Ver la ficha: fotos, datos, dónde está, precio y movimientos.
- Editar la ficha, los códigos de barras y las fotos, y dejar de vender un producto.
- Poner costo y precio, si la persona tiene el permiso. El almacenero crea sin ellos.
- Crear categorías y opciones nuevas en el momento de usarlas.

**Mercadería**
- Ingresar varios productos en una sola operación, buscándolos o con el lector.
- Ingresar las tallas y colores de un producto en una tabla.
- Pasar mercadería del almacén a la tienda, dentro de la misma sede.
- Contar: se escribe lo que se ve, después aparece la diferencia, y se pide el motivo.
- Revertir un movimiento equivocado, con permiso.

### Necesita antes una ruta del backend
La lista de productos no trae el stock ni la foto. Pedirlos uno por uno serían hasta 40 solicitudes por pantalla. La lista de Vender sí los trae, pero exige el permiso de vender, que el almacenero no tiene. Se pide a la sesión de backend una ruta que entregue los productos con su stock en la sede, su foto y sus variantes agrupadas. Va en su propio cambio, `listar-productos-con-stock`.

Todo lo demás usa rutas que ya existen.

### Queda para el segundo cambio
- Precios: lo que gana menos que la meta, subir al sugerido, cambiar varios a la vez, programar y precio por sede;
- traslados entre sedes y pedidos;
- bajas por daño o vencimiento;
- cargar desde un archivo o pegando de Excel;
- ordenar, renombrar y dejar de ofrecer categorías y opciones;
- cajas y paquetes.

### Queda para el tercero
- el plano del almacén, sus estantes y sus almacenes;
- etiquetas, cuando se sepa qué impresora usa la tienda;
- pérdidas por fechas, que esperan una ruta del backend;
- leer códigos con la cámara.

## Capabilities

### New Capabilities
- `aplicacion/productos`: buscar, crear, editar y poner precio a los productos desde la aplicación.
- `aplicacion/existencias`: ingresar, mover, contar y corregir mercadería desde la aplicación.

### Modified Capabilities
Ninguna.

## Impact

- `frontend/`: carpeta nueva `modulos/productos`, y piezas de Ventas que pasan a `base/` para usarlas en los dos módulos. Sin dependencias nuevas.
- Backend: la ruta `listar-productos-con-stock`, que programa la otra sesión. Sin migraciones previstas.
- Documentación: `frontend/README.md`, `docs/PLAN-FRONTEND.md` y el `DISENO.md` del prototipo.
- Issues relacionados, que no se resuelven aquí: #75, #80, #84, #85 y #86.
