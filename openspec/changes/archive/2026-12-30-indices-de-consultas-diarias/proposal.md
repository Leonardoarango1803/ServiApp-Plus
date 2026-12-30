# Propuesta: Índices para las consultas diarias

## Why

Ocho tablas que crecen con el uso diario no tienen índice en la columna por la que se consultan, así que PostgreSQL las recorre enteras. Con 100 000 ventas de prueba (300 000 líneas), buscar las líneas de una venta tomó 25 ms; con índice, 0,1 ms. Hoy no molesta porque las bases son pequeñas, y es más barato agregarlos ahora que con tiendas llenas. Lo reporta el issue #63.

## What Changes

- Se agregan ocho índices: líneas y pagos de venta, líneas de devolución, ventas por cliente, kárdex por movimiento, códigos de barras por producto, compras por recepción y sesiones por usuario.
- Una prueba falla si alguno falta o deja de servir para la consulta que lo motiva.

Ninguna ruta, respuesta ni dato cambia.

Fuera de alcance:
- las demás claves foráneas sin índice, que están en tablas pequeñas o que no se consultan por esa columna (ver D2 del diseño);
- borrar las sesiones vencidas, que hoy se guardan para siempre;
- agregar claves foráneas entre módulos.

## Capabilities

### New Capabilities

- `plataforma/consultas-con-indice`: qué consultas deben resolverse por índice y cómo se agregan a las empresas que ya existen.

### Modified Capabilities

Ninguna.

## Impact

- **Backend:** una migración de empresa por índice (cuatro en `ventas` y una en `inventario`, `catalogo` y `compras`), y una de control en `auth`. Sin código Java de producción ni dependencias nuevas.
- **Despliegue:** se aplican al arrancar, como las demás migraciones. Mientras se crea un índice no se puede escribir en su tabla.
- **Espacio:** cada índice ocupa disco y agrega un poco de trabajo a cada registro.
- **Issue:** #63.
