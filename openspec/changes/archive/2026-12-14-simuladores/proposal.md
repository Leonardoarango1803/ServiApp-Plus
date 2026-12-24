# Proposal

## Why

Con precios y promociones, la tienda ya cambia precios y lanza campañas, pero lo hace a ciegas. No sabe qué productos le dejan más margen después de descuentos y cupones. Tampoco sabe cuánto más tendría que vender para que un 3x2 o un 15 % no le haga perder, ni qué pasa con su margen si sube un precio. El dueño hoy saca esas cuentas en una hoja de cálculo y nunca compara lo que esperaba con lo que vendió.

## What Changes

- **Rentabilidad por producto y categoría** en un rango de fechas y sede:
  - unidades;
  - venta bruta, descuentos de línea, cupón prorrateado y venta neta;
  - costo de lo vendido tomado del kárdex;
  - margen, margen sobre la venta y sobre el costo, y ranking.

  Usa solo ventas detalladas no anuladas y no incluye gastos fijos.
- **Simulador de promociones.**
  - Recibe una promoción como las de PRECIOS (descuento, NxM o precio por cantidad, con alcance, vigencia, días y sedes) y un período base de ventas.
  - Estima unidades, descuento, venta neta y margen con y sin la promoción.
  - Calcula el aumento de ventas mínimo para no perder margen.
  - La forma de estimar el aumento de ventas depende de la configuración de la empresa:
    - `MANUAL`: el usuario lo indica;
    - `HISTORIAL`: se aprende de las promociones pasadas de esos productos o de sus categorías, y si no hay historial se usa el aumento que indicó el usuario.
- **Simulador de cambio de precio.** Para un precio nuevo o un porcentaje, por producto o categoría, muestra:
  - el margen unitario actual y el nuevo;
  - el margen del período base con la variación de unidades esperada;
  - las unidades necesarias para ganar lo mismo;
  - el valor del stock actual a cada precio.
- **Escenarios guardados.**
  - Una simulación se puede guardar con un nombre.
  - Desde un escenario de promoción se puede crear la promoción real.
  - Cuando el período ya empezó, el escenario se compara con lo realmente vendido: estimado, real y desviación.
- **Exportación** a Excel (`.xlsx`) y CSV de la rentabilidad, de un escenario y de su comparación.

## Capabilities

### New Capabilities
- `tienda/rentabilidad`: margen bruto de lo vendido por producto y categoría, con prorrateo del cupón, costo del kárdex, ranking y exportación.
- `tienda/simuladores`: simulación de promociones y de cambios de precio sobre un período base, con estimación del aumento de ventas manual o aprendida del historial según la empresa.
- `tienda/escenarios-simulacion`: escenarios guardados, creación de la promoción desde un escenario, comparación de lo estimado con lo real y exportación.

### Modified Capabilities

(ninguna)

## Impact

- **Módulo Maven nuevo `tienda/simuladores`.** Usa las APIs públicas de catálogo, inventario, ventas y precios. Módulo de plataforma `SIMULADORES`, que depende de `PRECIOS`, con permisos `SIMULADORES:VER` y `SIMULADORES:SIMULAR`. Viene en los planes PRUEBA y PRO.
- **APIs públicas nuevas.**
  - `VentasApi`: líneas vendidas por rango, con cupón prorrateado y movimiento de stock.
  - `InventarioApi`: costo de salida por movimiento y stock total por producto.
  - `PreciosApi` (nueva, en `pe.gestion.precios`): promociones, validación y descuento de una promoción simulada, costo base y creación de una promoción.
- **Base de datos.**
  - Migración de control con el módulo, los permisos y los parámetros `ESTIMACION_PROMOCIONES` (`MANUAL`) y `PERIODO_BASE_DIAS` (28).
  - Migración de empresa con la tabla `escenario_simulacion`.
- **API.** `/api/v1/simuladores/…` (rentabilidad, promoción, precio, escenarios y exportación).
- **Dependencias.** Ninguna nueva: el `.xlsx` se escribe con `java.util.zip` y XML mínimo.
- **Documentación y pruebas.** Sección en `backend/README.md`, pruebas unitarias de los cálculos, de integración y una prueba de extremo a extremo.
