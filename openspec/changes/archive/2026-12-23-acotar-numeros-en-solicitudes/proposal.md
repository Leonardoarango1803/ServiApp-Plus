# Proposal

## Why

Un número como `1E+999999999` en un cuerpo JSON se convierte en un `BigDecimal` con escala negativa enorme. Las validaciones del tipo `x.stripTrailingZeros().scale() > 2` lo dejan pasar. Después, un `setScale(2, ...)` o cualquier cuenta arma un entero de unos mil millones de dígitos, y eso cuesta minutos de CPU y cientos de MB de memoria en la única JVM que atiende a todas las empresas. `1E-999999999` tiene el problema inverso. El límite de Jackson (`StreamReadConstraints`, 1000 caracteres) mide el largo del texto, no el exponente.

La revisión del cambio `facturacion-electronica-sunat` lo encontró en la emisión manual y lo corrigió solo ahí. El mismo riesgo existe desde antes en ventas, compras, caja, finanzas, precios, catálogo, personal, pagos, simuladores, tienda web, inventario, reportes, parámetros y en las rutas de plataforma que reciben montos. Además, cualquier usuario de cualquier empresa puede provocarlo. Por eso conviene cerrarlo con una sola barrera común, en lugar de parches en cada servicio.

## What Changes

- **Límite común para los números decimales:** todo número que el sistema lee como decimal admite como máximo 30 dígitos significativos y una escala entre −30 y 30. Eso permite valores hasta 10³⁰ y hasta 30 decimales, muy por encima de lo que guarda cualquier columna (`NUMERIC(16,6)` es la mayor). El texto del número admite como máximo 100 caracteres.
- **Cuerpos JSON:** el lector JSON de la aplicación rechaza el número apenas lo lee, antes de que llegue al controlador o al servicio. Vale igual si viene como número (`1E+999999999`) o como texto (`"1E+999999999"`), y en cualquier nivel del cuerpo, listas incluidas.
- **Respuesta:** 400 `VALIDACION` con `errores: [{campo, mensaje}]`, donde `campo` es la ruta del valor (por ejemplo `lineas[0].precio`). Es el mismo formato de las demás validaciones y el que ya devuelve la emisión manual de comprobantes. La respuesta no incluye el número recibido ni detalles del intérprete.
- **Parámetros de la URL:** un parámetro de consulta o de ruta de tipo decimal pasa por el mismo límite. Hoy ninguna ruta los tiene, así que esto solo cubre las rutas que se agreguen después.
- **Textos que el sistema convierte en número:** los mismos límites rigen al convertir texto en decimal en tres casos:
  - el valor de un parámetro de tipo `DECIMAL`, al guardarlo y al leerlo;
  - las columnas `cantidad` y `costo` del archivo de ingreso masivo de inventario;
  - los valores de los filtros `ENTERO`, `DECIMAL` y `DINERO` de los reportes personalizados.
- Las validaciones de negocio de cada servicio (montos positivos, decimales permitidos, máximos de facturación) no cambian. El límite común solo evita que un número absurdo llegue hasta ellas.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `plataforma/rutas-api`: nuevo requisito de números acotados en los cuerpos y parámetros de todas las rutas.
- `plataforma/parametros`: el valor de un parámetro `DECIMAL` respeta el límite común.
- `tienda/movimientos-inventario`: el ingreso masivo por archivo rechaza los números fuera del límite.
- `tienda/reportes-personalizados`: los filtros numéricos rechazan los números fuera del límite.

## Impact

- **compartido:**
  - paquete nuevo `numeros`, con el límite (`NumerosAcotados`), el deserializador de `BigDecimal` para Jackson y el conversor para los parámetros de Spring MVC;
  - un `Module` de Jackson que Spring Boot registra en el `ObjectMapper` de la aplicación;
  - `ManejadorErrores.malformado` responde `VALIDACION` cuando la causa es un número fuera del límite;
  - `Parametros.decimal` lee con el límite.
- **plataforma:** `TiposDato.validar` (parámetros `DECIMAL`).
- **tienda:**
  - `MovimientosServicio` (ingreso masivo por archivo);
  - `reportes/consulta/Valores` (filtros).
- **Servicios sin cambios:** `SoporteFinanzas`, `PromocionesServicio`, ventas, compras, catálogo y los demás quedan protegidos por la barrera común. Sus validaciones siguen igual. Las de facturación (`MAXIMO_CANTIDAD`, `MAXIMO_PRECIO`, `MAXIMO_IMPORTE`) también se quedan.
- **API:** un número fuera del límite responde 400 `VALIDACION` en cualquier ruta. Antes respondía 200, 409 o 500 según el servicio, o dejaba el servidor ocupado. Ningún cliente legítimo envía esos valores.
- **Pruebas:**
  - una prueba unitaria del límite;
  - una prueba de integración con una ruta por módulo afectado, que comprueba el 400 y que la respuesta llega en menos de un segundo.
- Sin dependencias Maven nuevas ni migraciones.
