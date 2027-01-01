# Reportes

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Reportes. El botón "Prototipo" no es parte del producto: cambia el rol, el plan, la forma de registrar ventas y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

La ganancia se ve como un billete de S/ 100 cortado en dos: la parte que paga la mercadería y la parte que te queda. Las sedes son locales, y cada uno crece según lo que vende. Cada reporte guardado es una hoja con su propio gráfico en miniatura.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Ventas | Ver cuánto se vendió, compararlo con el período anterior, y saber cómo pagaron, qué día se vende más y qué salió más |
| Ganancia | Ver cuánto queda de cada S/ 100 y qué producto o categoría deja más |
| Sedes | Comparar ventas, ganancia, venta promedio, mercadería, diferencias de caja y traslados |
| Tus reportes | Buscar y abrir los reportes que armó la empresa. Quien administra y la encargada de sede también abren el [resumen del mes del personal](../09-personal-y-planilla/index.html) |
| Reporte | Ver el gráfico y la tabla con totales, y cambiar las fechas |
| Descargar | Elegir Excel, CSV o PDF viendo cómo queda cada uno. El PDF se recorre hoja por hoja y se puede acercar |
| Armar un reporte | Elegir los datos, juntar filas, y poner columnas, cálculos, filtros, orden y gráfico, viendo cómo queda |

En celular, el menú de abajo cambia a estas pantallas, y "Diseño" y "Cómo queda" se ven por separado.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| Los datos salen de ventas, inventario, compras, caja, gastos y cobranzas | Las 13 fuentes del backend, en cinco grupos y con una explicación de cada una |
| Se configuran columnas, filtros, orden, grupos con subtotales, cálculos y gráfico | Todo en una pantalla, con el resultado al lado |
| Se descarga en Excel, CSV y PDF | Los tres formatos en cada reporte. La ganancia solo en Excel y CSV, como en el backend |
| La rentabilidad es el margen bruto | Se llama "Ganancia" y avisa que falta descontar sueldos, alquiler y gastos fijos |
| La venta puede ser por producto o solo el total del día | Con el total del día se ven las ventas y los pagos. La ganancia explica por qué no se puede calcular |
| Ver y diseñar reportes son permisos distintos | Quien solo ve puede abrir y descargar, sin crear ni editar |
| Cada quien ve solo los datos de sus sedes | La encargada de Sede Norte ve solo Norte y no ve los reportes de compras ni de gastos fijos |
| La contadora revisa toda la empresa | Ve Ventas, Ganancia, Sedes y los reportes de ventas de todas las sedes, y los descarga. No arma reportes |
| Los costos y la ganancia los ven quien administra y la contadora (25 de diciembre de 2026) | La encargada de sede no los ve en Sedes, en los reportes guardados ni en lo que descarga. En los traslados ve las unidades, sin su valor. El reporte le avisa que faltan esas columnas |
| Los reportes son de toda la empresa | Lo dice la pantalla. No hay reportes privados |

## Qué ve cada empresa

Las cuatro pantallas no dependen del mismo módulo. Se muestra solo lo que la persona puede abrir:

| Pantalla | Módulo | Permiso | Plan Básico |
|---|---|---|---|
| Ventas y Sedes | `VENTAS` | `VENTAS:REPORTE` | Sí, sin diferencias de caja ni lo que más salió |
| Ganancia | `SIMULADORES` | `INVENTARIO:COSTOS` o `SIMULADORES:VER` | No |
| Tus reportes | `REPORTES` | `REPORTES:VER`, y `REPORTES:DISENAR` para armarlos | No |

El menú Reportes aparece si la persona puede abrir al menos una. Los planes de prueba y Profesional traen los tres módulos.

"Lo que más salió" usa la misma consulta que Ganancia, por eso no está en el plan Básico ni la ve la encargada de sede.

## Reglas

- Un reporte tiene de 1 a 30 columnas, hasta 20 filtros, 3 órdenes, 2 niveles para juntar y 3 columnas en el gráfico. La torta dibuja una.
- Los filtros se cumplen todos a la vez.
- "Este mes" y "Esta semana" se calculan cada vez que se abre el reporte. La semana va de lunes a domingo.
- "Ver otras fechas" no cambia el reporte guardado.
- Al juntar filas, los números se suman o promedian, y las columnas de texto se quitan con un aviso.
- Un cálculo usa las columnas con números del reporte. Dividir entre cero deja la celda vacía.
- El gráfico necesita filas juntas y dibuja hasta 50 grupos. La torta muestra cinco y suma el resto en "Otros".
- Dos reportes no pueden llamarse igual, aunque cambien las mayúsculas.
- La descripción es opcional, de hasta 500 letras, y se escribe debajo del nombre. Sin ella se ve la de los datos que usa.
- El PDF lleva el nombre, los filtros con sus fechas y cuándo se generó. Va vertical hasta 6 columnas y horizontal con más. El encabezado se repite en cada hoja y lo que no entra se corta con "…".
- El archivo se llama como el reporte, con la fecha de hoy.
- Con más de 5,000 grupos el reporte no se muestra. Con más de 50,000 filas se ve en pantalla, pero no se descarga en ningún formato. El aviso dice cuántos salen, cuántos caben y qué cambiar.
- A los 30 segundos el cálculo se detiene. Antes, la pantalla avisa que está tardando y deja salir. Los avisos salen también mientras se arma el reporte.
- Un mes en curso se compara con los mismos días del mes anterior.
- La ganancia usa el costo que tenía el producto el día de la venta.
- Lo vendido sin costo, como un producto que ingresó sin costo, no suma en la ganancia. Su venta se muestra aparte, como "Venta sin costo", y una fila sin ningún costo queda sin ganancia y al final al ordenar por ganancia. Lo mismo en los reportes personalizados y en Sedes: en las líneas vendidas, una línea sin costo queda sin costo ni ganancia y su venta va al campo "Venta sin costo"; en Sedes, cada sede y el total muestran su "Venta sin costo", y una sede que solo vendió sin costo queda sin ganancia. El porcentaje de ganancia de un reporte se calcula sobre la venta con costo: ganancia / (venta neta − venta sin costo). La ganancia de Sedes no incluye el envío de los pedidos web.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Fechas del PDF:** hoy salen como 2026-12-24. El diseño usa 24/12/2026.
- **Textos del PDF:** los filtros dicen "mes actual" y un grupo sin dato dice "(vacío)". El diseño usa las palabras de la pantalla: "este mes" y "sin dato".

Lo demás ya existe. El servidor quita los costos y la ganancia de Sedes, de los reportes y de las descargas a quien no tiene "Ver costos y ganancia". El total por hora, por día, medio de pago y canal, la ganancia y la comparación de sedes ya existen. El período anterior se obtiene con una segunda consulta.

## Fuera de alcance

El envío programado y los reportes privados, desde la propuesta original. Tampoco se indica en el PDF que el reporte se limita a las sedes de la persona.

El prototipo descarga solo el CSV. De Excel y PDF muestra cómo quedan. En el control "Prototipo", "Al pedirlo" enseña los avisos de tamaño y demora; ahí los 30 segundos pasan en 4.
