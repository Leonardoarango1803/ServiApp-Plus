# Design

## Context

Una fuente de reportes declara sus campos y un permiso de ver. Quien tiene ese permiso recibe todos los campos. `VENTAS_LINEAS` trae `costo` y `margen`; `STOCK`, `costoPromedio` y `valorCosto`; `KARDEX`, `costoUnitario`, `importe` y `costoPromedio`.

El comparativo calcula el margen, el valor del stock y los traslados si el módulo INVENTARIO está activo, sin mirar otro permiso que `VENTAS:REPORTE`.

`VENTAS` depende de `INVENTARIO`, y los planes Básico, Prueba y Profesional traen los dos. `REPORTES` no depende de ninguno.

## Goals / Non-Goals

**Goals:**
- Que el servidor no envíe costos ni ganancia de los reportes a quien no debe verlos.
- Que la contadora los vea sin entrar a Simuladores.

**Non-Goals:**
- Quitar el costo de las consultas de inventario.
- Cambiar los permisos de compras, precios o simuladores.

## Decisions

### D1. El permiso cuelga de `INVENTARIO`
Se llama `INVENTARIO:COSTOS`. El costo nace en el inventario, y ninguna fuente con costos existe sin ese módulo. Más adelante servirá también para ocultar el costo en las pantallas de productos.
Descartado: `REPORTES:GANANCIA`, como proponían el issue y el prototipo. En el plan Básico no hay módulo REPORTES y nadie podría ver la ganancia en Sedes. Descartado: `VENTAS:GANANCIA`. Una empresa con inventario y reportes, pero sin ventas, no podría ver el valor de su stock.
Las pantallas pueden mostrarlo junto a los permisos de Reportes: la agrupación es solo visual.

### D2. No se reparte a los roles existentes
La migración de control solo agrega el permiso al módulo. El rol de administración lo toma del catálogo, como los demás. Darlo a quien ya tiene `VENTAS:REPORTE` dejaría a la encargada viendo lo mismo que hoy.

### D3. Campos marcados en la fuente
`Campo` suma una marca de costo. La ponen los módulos dueños en los siete campos del contexto. El `importe` del kárdex también, porque es cantidad por costo. Así reportes no adivina por el nombre, y una fuente nueva declara los suyos.
`COMPRAS_LINEAS` no marca nada: lo que se pagó es el dato propio de compras.

### D4. Un reporte guardado se limpia, no se rechaza
Una función sin base de datos recibe el diseño y la fuente, y devuelve otro sin:
- las columnas de campos de costo;
- las columnas calculadas cuya fórmula usa una de ellas, según las variables que ya extrae `Formula`;
- los filtros y órdenes sobre lo quitado;
- las series del gráfico quitadas, y el gráfico si no le queda ninguna.

Se aplica antes de armar la consulta. Los costos no llegan a la base, a los totales ni al archivo. Si al limpiar no quedan columnas, o el reporte agrupa por un costo, el reporte no se puede usar: sin ese grupo el resultado sería otro.
Descartado: ocultar valores en la respuesta. Un orden o un filtro por margen seguiría contando algo.

### D5. Quitar un filtro cambia lo que muestra el reporte
Un reporte "margen menor que 5" mostraría todas las ventas. `costosOcultos` permite que la pantalla lo avise, como ya hace el prototipo. En el PDF se agrega la línea "Sin costos ni ganancia". Dejar el filtro diría qué productos ganan poco.

### D6. Uso directo de un campo de costo
Guardar, previsualizar o mandar un filtro adicional con un campo de costo da 403 `COSTOS_NO_PERMITIDOS`. Con filtros adicionales se podría averiguar el costo por aproximación. El detalle de un reporte devuelve el diseño ya limpio.
Cambiar, duplicar o eliminar un reporte con costos da el mismo 403: guardar el diseño limpio borraría columnas ajenas.

### D7. Comparativo
Sin el permiso no se consultan el costo de las ventas ni el valor del stock. `margenBruto`, `valorStock` y los tres valores de los traslados salen vacíos, también en el total. Una lista nueva, `ocultos`, los nombra: `MARGEN_BRUTO`, `VALOR_STOCK` y `VALOR_TRASLADOS`. `noDisponibles` sigue siendo solo para módulos inactivos, y un indicador aparece en una sola de las dos listas.
El issue y el prototipo no quitaban el valor de los traslados. Se incluye porque, dividido entre las unidades, da el costo.

### D8. Rentabilidad con cualquiera de los dos permisos
`SIMULADORES:VER` se conserva: los simuladores ya muestran costos y márgenes, así que quitarlo aquí no protege nada y rompería a quien lo usa.

## Risks / Trade-offs

- [Quien tiene `INVENTARIO:VER` todavía recibe el costo en las consultas de productos] → este cambio cubre los reportes; el resto queda en un pendiente propio con el mismo permiso.
- [La contadora deja de ver la ganancia en Sedes hasta que le den el permiso] → se avisa en las notas de la versión.
- [Quien tiene `CAJA:VER` ve lo que salió de la caja para pagar una compra y, si fue de un solo producto, puede calcular su costo con el kárdex] → ya ocurría y ocultar el monto rompería el cuadre de caja; queda escrito en el README.
- [Una fuente nueva olvida marcar un costo] → una prueba revisa los campos de todas las fuentes con nombre de costo, margen o valor.
- [El acceso de soporte recibe todos los permisos del módulo] → sin cambios: queda auditado como hoy.

## Migration Plan

- Migración de control con el número que siga: agrega `INVENTARIO:COSTOS` al módulo `INVENTARIO`.
- Los reportes guardados no se modifican.
- Volver atrás: el código anterior ignora el permiso.
