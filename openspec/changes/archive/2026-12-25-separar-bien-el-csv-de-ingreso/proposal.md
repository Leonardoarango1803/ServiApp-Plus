# Proposal

## Why

El ingreso por archivo separa las columnas por coma y por punto y coma a la vez. En `ACE-01;7,5`, como lo guarda un Excel con decimales con coma, lee cantidad 7 y costo 5. No avisa, así que el stock y el costo promedio quedan mal (issue #23).

## What Changes

- Cada archivo usa un solo separador: punto y coma si aparece en su primera línea, y coma si no.
- En un archivo con punto y coma, los decimales pueden llevar punto o coma: `7,5` es 7.5.
- Un número que podría ser de miles, como `1,234`, da error y pide escribirlo sin separador de miles.
- `1.234` también da error si otro número del archivo usa coma decimal.
- **BREAKING**: una cabecera con otro orden o nombre da error, y también una cantidad con más de 3 decimales o un costo con más de 4.
- **BREAKING**: una línea con datos en más columnas que las esperadas da error. Antes se ignoraban sin avisar.

Fuera de alcance:
- comillas y tabulaciones en el archivo;
- crear productos desde un archivo;
- el cronograma tributario, que separa igual pero no tiene este problema (ver design, D5);
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/movimientos-inventario`: separador, decimales y columnas del archivo de ingreso.

## Impact

- Módulo `inventario`: `MovimientosServicio.ingresarCsv`.
- La ruta, los permisos y el formato de los errores (422 con `linea`, `campo` y `mensaje`) no cambian. Sin migraciones ni dependencias nuevas.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/05-productos-y-almacen/DISENO.md`.
- No corrige ingresos ya registrados.
