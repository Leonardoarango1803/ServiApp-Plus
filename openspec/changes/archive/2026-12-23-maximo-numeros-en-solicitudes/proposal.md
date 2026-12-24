# Proposal

## Why

`acotar-numeros-en-solicitudes` limitó cuántos dígitos y decimales trae un número, pero no cuánto vale. Un `1E+20` cabe en ese límite y llega al servicio. Si el servicio no tiene un máximo propio, la base rechaza el valor porque no cabe en la columna y la API responde 409 `CONFLICTO`, cuando debería ser 400 `VALIDACION` con el nombre del campo. Solo facturación tiene máximos (`MAXIMO_*`). Es el issue #3.

## What Changes

- **Tope común de valor.** Todo decimal que entra al sistema MUST tener un valor absoluto menor que 10 000 000 000 (diez mil millones). Si no, se responde 400 `VALIDACION` con el campo.
  - Se aplica en el mismo lugar que el límite de dígitos:
    - cuerpos JSON en cualquier nivel;
    - parámetros de consulta y de ruta;
    - parámetros `DECIMAL`;
    - CSV de ingreso masivo;
    - filtros de reportes.
  - Por qué ese valor: es el mayor que cabe en todas las columnas de dinero y cantidad (`NUMERIC(14,2)`, `(14,3)`, `(14,4)`, `(12,2)` y `(16,6)`). Ningún monto de una pyme se le acerca.
- **Máximos propios en los campos chicos.** Revisamos una por una las columnas más angostas que el tope común. Casi todas ya tienen un máximo en su servicio: posición, medidas y giro de almacenes y ubicaciones, comisión de tarjeta, horas extra, porcentaje de promociones y de márgenes, y la tasa de IGV de facturación. Faltan dos, que se agregan:
  - el `porcentaje` de un cambio de precios en lote, hasta 1000;
  - la `tasa` de un préstamo, hasta 1000.
- **Red de seguridad para el desborde.** Si igual un valor no cabe en su columna, la API responde 400 `VALIDACION` en vez de 409 `CONFLICTO`, con un mensaje general sin campo. Puede pasar con un total calculado, como una cantidad por un costo muy grandes. Las demás violaciones de integridad siguen respondiendo 409.
- **Contrato de la API.** Es **BREAKING** solo para clientes que envían valores de 10 000 000 000 o más. Hoy esos valores ya fallan en la base, salvo en los cálculos que no se guardan, como los simuladores.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `plataforma/rutas-api`: nuevos requisitos "Valor máximo de los decimales en las solicitudes" y "Número que no cabe en su columna".
- `tienda/precios`: nuevo requisito "Porcentaje máximo de un cambio de precios en lote".
- `tienda/prestamos`: nuevo requisito "Tasa máxima de un préstamo".

## Impact

- **`compartido`**:
  - `NumerosAcotados.admite`, `leer` y el mensaje de `NumeroFueraDeLimite` suman el tope de valor;
  - `ManejadorErrores` reconoce el desborde numérico de PostgreSQL (SQLState `22003`) dentro de una `DataIntegrityViolationException`.
- **`tienda/precios`**: `LotesServicio`.
- **`tienda/finanzas`**: `PrestamosServicio`.
- **Pruebas**: `NumerosAcotadosTest` y pruebas nuevas de lote, préstamo y desborde.
- **Documentación**: `backend/README.md`, sección de números en las solicitudes.
