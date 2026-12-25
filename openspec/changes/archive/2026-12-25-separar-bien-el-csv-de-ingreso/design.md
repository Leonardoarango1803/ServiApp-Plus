# Design

## Context

`MovimientosServicio.ingresarCsv` hace `texto.split("[,;]", -1)` en cada línea y lee solo las tres primeras columnas. `NumerosAcotados.leer` acepta punto decimal y pone los topes comunes. Los errores se juntan con su número de línea y el ingreso es todo o nada.

## Goals / Non-Goals

**Goals:** que un archivo nunca se cargue con cantidades o costos distintos de los que la persona escribió, sin aviso.

**Non-Goals:** un lector de CSV completo, con comillas o saltos de línea dentro de una celda.

## Decisions

### D1. El separador se decide una vez, con la primera línea con texto

Si tiene un punto y coma, es punto y coma; si no, coma. Vale con cabecera y sin ella: `ACE-01;7,5` tiene punto y coma. Las demás líneas usan el mismo. Una línea escrita con el otro separador da error, porque sus columnas o números no son válidos.

Descartado: decidirlo en cada línea. Un archivo mezclado se leería a medias sin avisar.

### D2. La coma decimal solo se acepta con punto y coma

| Texto, en un archivo con punto y coma | Resultado |
|---|---|
| `7.5`, `7,5` | 7.5 |
| `0,250` | 0.250 |
| `1.234` | 1.234, salvo que otro número del archivo use coma decimal: entonces, error |
| `1,234` | Error: podría ser 1234 |
| `1.234,50`, `1,234.50` | Error |

Es ambigua una coma seguida de exactamente tres dígitos con una parte entera distinta de cero. En Perú la coma también separa miles, y cargar 1.234 en vez de 1234 repetiría el problema. El mensaje dice cómo escribirlo sin duda: `1234` o `1,2340`.

El punto tiene el mismo problema solo si el archivo ya usa la coma como decimal, porque entonces el punto separa miles. Sin otra coma decimal, `1.250` sigue valiendo, que es como lo escribe quien vende por kilo.

Descartado: tomar siempre la coma como decimal.

### D3. Las columnas de más dan error

Se esperan dos o tres columnas, y con cabecera, no más que las de la cabecera. Así, en un archivo con coma y cabecera `codigo,cantidad`, la línea `ACE-01,7,5` da error. Las columnas vacías al final se aceptan, porque Excel las agrega.

### D4. Un caso que no se puede detectar

Con coma, tres columnas o sin cabecera, `ACE-01,7,5` es un archivo correcto: cantidad 7 y costo 5. Excel no lo genera por un decimal, porque pone el valor entre comillas, y eso da error. Lo mismo pasa con `ACE-01,1,234`. Se documenta que con coma los decimales van con punto.

### D5. El cronograma tributario no cambia

`CronogramaServicio.importar` también separa por los dos signos, pero exige 13 columnas exactas y solo lee tipos, períodos y fechas `AAAA-MM-DD`, que no llevan coma ni punto y coma. No puede leer un valor distinto del escrito.

### D6. Límites que ajustó la revisión de seguridad

- El máximo de 10 000 líneas cuenta también las que tienen mal las columnas. Antes se saltaban el tope.
- La cantidad se guarda con 3 decimales y el costo con 4. Con más, la línea da error en vez de redondearse.
- La cabecera solo se reconoce en la primera línea con texto, y debe traer `codigo`, `cantidad` y `costo` en ese orden. Con otro, se cruzarían la cantidad y el costo.
- Un código inexistente se devuelve recortado a 60 caracteres.

## Risks / Trade-offs

- [Un archivo que hoy carga con columnas extra deja de cargar] → El error dice la línea y las columnas esperadas, y no se carga nada.
- [Alguien necesita tres decimales con coma, como `1,250` kilos] → El mensaje pide escribir `1,2500`.

## Migration Plan

Sin migración. Los ingresos ya registrados no se tocan. Si alguno quedó mal, se revierte desde Movimientos.
