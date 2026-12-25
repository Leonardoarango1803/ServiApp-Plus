# Design

## Context

`SimuladorCampana.escenario` suma la venta de todas las porciones y el costo solo de las que lo tienen, y el margen es la venta neta menos ese costo. Con ese método se arman el total, las promociones, los canales y cada producto. En cambio, `SimuladorPromocion.acumular` suma costo y margen solo de los productos con costo.

## Goals / Non-Goals

**Goals:** que el margen de una campaña nunca incluya ventas de productos sin costo, y que se sepa cuáles faltan.

**Non-Goals:** estimar el costo que falta.

## Decisions

### D1. El margen sale solo de los productos con costo

`margen` es la venta neta de los productos con costo menos su costo. Es la regla de la promoción, para que las dos simulaciones den lo mismo. Por eso, si falta algún costo, `margen` deja de ser igual a `ventaNeta − costo`. Si ninguno tiene costo, sigue vacío.

Ejemplo sin promoción, con 10 polos de 40.00 y costo 22.00, y 10 bolsas de 5.00 sin costo:

| | Hoy | Con el cambio |
|---|---|---|
| Venta neta | 450.00 | 450.00 |
| Costo | 220.00 | 220.00 |
| Margen | 230.00 | 180.00 |

Descartado: dejar el margen vacío si falta un costo. Un solo producto dejaría sin respuesta a toda la campaña.

### D2. `sinCosto` por producto

Es el mismo campo que ya trae la simulación de una promoción. La pantalla arma con él el aviso de cuáles faltan, y el archivo exportado lo trae en la columna "Sin costo".

Un producto con costo pero sin ventas en el período base tiene margen 0.00, no vacío. Antes salía vacío, y la comparación lo trataba como si le faltara el costo.

### D3. La comparación deja vacío el margen de los grupos

`compararCampana` ya deja vacío lo real de los grupos, y todo el margen del total, si algún producto no tiene costo. Falta vaciar el estimado de las promociones y los canales. Así se evita también mostrar el valor inflado de los escenarios guardados antes de este cambio. El margen de cada producto con costo se sigue comparando.

Descartado: comparar solo los productos con costo. Los escenarios ya guardados no tienen ese dato por canal.

### D4. Los escenarios guardados no se recalculan

Un escenario conserva lo que se calculó al guardarlo. Los de campaña con productos sin costo seguirán mostrando el margen anterior al abrirlos o exportarlos. Hay que simular otra vez. En ellos `sinCosto` llega en falso, y un margen vacío puede ser un producto sin costo o uno sin ventas en el período base. Como no se distinguen, la comparación deja vacío el margen de los grupos en los dos casos, y la columna "Sin costo" del archivo sale vacía.

## Risks / Trade-offs

- [Se lee el margen como el de toda la campaña] → `sinCosto` dice qué productos no están incluidos, y se documenta.
- [Un escenario anterior conserva el margen inflado] → Se documenta y basta con volver a simular.

## Migration Plan

Sin migración.
