# Proposal

## Why

La tienda paga cada mes luz, agua, internet, teléfono y el alquiler del local, y algunas subarriendan parte del local (un stand, un ambiente) a terceros. Hoy esos pagos se anotan uno por uno como egresos de caja o de cuenta, sin saber qué vence, qué ya se pagó, cuánto se estimaba ni cuánto debe cada inquilino. Con caja, fondo, cuentas de dinero y préstamos ya implementados, el siguiente paso de la hoja de ruta es programar estas obligaciones y cobrar los alquileres.

## What Changes

- **Gastos fijos programados:**
  - Cada gasto se configura con su categoría de egreso de caja, su frecuencia (mensual, bimestral, trimestral, semestral o anual) y su día de vencimiento. Datos opcionales: sede, proveedor o empresa de servicio, número de suministro o contrato, y fecha de inicio y fin.
  - Cada gasto elige su forma de monto:
    - `FIJO`: el mismo monto cada período, como la vigilancia o el alquiler tratado como gasto.
    - `RECIBO`: un monto estimado que se reemplaza por el monto real al registrar el recibo, como la luz o el agua. Se paga después de registrar el recibo.
  - El sistema genera la obligación de cada período. Una obligación se paga en una o varias partes desde caja, fondo, cuenta o por fuera (`EXTERNO`), se puede omitir con motivo (por ejemplo, un mes sin consumo) y su pago se puede anular con reversión.
- **Contratos de alquiler** en dos direcciones:
  - `COBRADO`: la tienda alquila o subarrienda un espacio a un inquilino. El contrato puede indicar a qué contrato `PAGADO` del local pertenece el espacio.
  - `PAGADO`: la tienda alquila su local a un arrendador.
  
  El alquiler que se paga puede llevarse como contrato `PAGADO` (con garantía) o como un gasto fijo más, a elección de la empresa.
  
  Cada contrato lleva lo siguiente, y cada parte es opcional:
  - Renta mensual con día de pago, fecha de inicio y fin opcional, y cuotas mensuales generadas.
  - **Garantía:** se recibe o entrega al inicio y al terminar se liquida devolviéndola, con descuentos por deuda o daños.
  - **Servicios repartidos:** el inquilino reembolsa una parte de un gasto fijo del local, como monto fijo o como porcentaje del recibo real. En un contrato `PAGADO`, el arrendador cobra cargos que se ingresan por período.
  - **Mora por atraso:** monto único o por día, con días de gracia, calculada a la fecha del cobro y condonable con nota.
  - **Ajuste de renta:** cambia la renta desde un mes, guardando la anterior en el historial.
  
  Los cobros y pagos se aplican a la cuota más antigua (mora, cargos y renta), entran o salen por caja, fondo, cuenta o externo, aceptan clave de idempotencia y se anulan con reversión. El contrato se finaliza con la liquidación de la garantía.
- **Consultas:**
  - vencimientos de gastos y alquileres de los próximos días y vencidos;
  - deuda de cada inquilino;
  - resumen del mes: gastos fijos por categoría, estimado contra real, alquileres cobrados y pagados, y neto del local subarrendado.
- **Caja:**
  - Nueva naturaleza `OTRO_INGRESO`, solo de ingreso, para lo que no es venta ni financiero.
  - Categorías nuevas de alquiler, garantía, mora y reembolso de servicios, con las reglas de efectivo de la sesión.

## Capabilities

### New Capabilities
- `tienda/gastos-fijos`: configuración de gastos recurrentes con monto fijo o por recibo, obligaciones por período, recibos, pagos desde caja, fondo, cuenta o externo, omisión, anulación, vencimientos y resumen estimado contra real.
- `tienda/alquileres`: contratos de alquiler cobrados (incluido el subarriendo) y pagados, cuotas mensuales, garantía, servicios repartidos, mora, ajuste de renta, cobros y pagos con su origen de dinero, finalización y consultas de deuda y neto del local.

### Modified Capabilities
- `tienda/caja`: el requisito "Categorías de movimientos con naturaleza" admite la naturaleza de ingreso `OTRO_INGRESO`. Se agregan los movimientos de gastos fijos y alquileres en la caja.

## Impact

- **Código:** nuevos paquetes de gastos fijos y alquileres en `tienda/finanzas`, con el módulo y los permisos `FINANZAS` existentes. Reutiliza el registro de dinero de los préstamos (caja, fondo, cuenta o externo, con reversión).
- **Caja:** nuevo valor `OTRO_INGRESO` en la naturaleza de caja.
- **Migraciones:**
  - de control: las categorías nuevas y la lista de servicios;
  - de empresa: las tablas de gastos, obligaciones, contratos, cuotas, cobros y garantías, y las categorías nuevas para las empresas existentes.
- **API:** `/api/v1/gastos-fijos` y `/api/v1/alquileres`.
- **Pruebas:** escenarios de los dos specs nuevos y una prueba de extremo a extremo de un trimestre con subarriendo.
- **Fuera de alcance:**
  - recordatorios activos por WhatsApp o correo (cambio de notificaciones);
  - impuesto a la renta de primera categoría del arrendador y comprobantes de arrendamiento (cambio tributario);
  - gastos diarios no programados, que siguen como egresos de caja o de cuenta.
