# Propuesta: caja y fondo de guardado

## Why

El núcleo ya registra ventas, pero la tienda no puede saber cuánto efectivo debería haber al cerrar el turno ni adónde va el dinero que separa de las ventas. Hoy lo lleva en un cuaderno:

- Cada día: fondo anterior, ventas anotadas, ventas "sin guía", gastos, lo guardado y lo que queda para el día siguiente.
- En "gastos" se mezclan pagos al personal, adelantos, intereses de un préstamo y dinero que solo se aparta. Así el gasto real queda inflado.
- Lo guardado se acumula varios días hasta que alguien lo deposita, se paga con él mercadería comprada a crédito o se lo lleva el dueño. A veces se separa a diario para cumplir una meta (por ejemplo, 100 por día hasta juntar 500). Comprobar que "no queda nada" es una resta al pie de la página.

Este cambio resuelve las dos preguntas diarias del efectivo: "¿cuadró la caja?" y "¿cuánto hay guardado y adónde fue?". Funciona también para tiendas que no registran cada venta.

## What Changes

- **Caja (módulo nuevo `CAJA`, depende de `VENTAS`)**
  - Cajas por sede.
  - Sesiones con fondo inicial: al abrir se propone el monto que quedó en el último cierre y se registra la diferencia si el fondo declarado no coincide.
  - Modo de caja por sede (`MODO_CAJA`):
    - `POR_USUARIO`: cada cajero opera su propia sesión.
    - `COMPARTIDA`: varios vendedores usan una caja abierta.
  - Movimientos automáticos de efectivo por ventas y anulaciones.
  - Movimientos manuales con categorías configurables por la empresa. Cada categoría tiene una naturaleza fija que los reportes respetan:
    - Egresos: gasto, gasto financiero (intereses), pago a personal, adelanto a personal, compra de mercadería, financiamiento (pago de capital), traslado y retiro del dueño.
    - Ingresos que no son venta: financiamiento y traslado.
    - Solo gasto, gasto financiero y pago a personal cuentan como gasto del negocio.
  - Cierre con arqueo:
    - Se declara el efectivo contado (opcionalmente por denominación), los totales de Yape, tarjeta y demás medios, y observaciones.
    - Un faltante que supera `TOLERANCIA_CAJA` exige justificación.
  - Cuadre según el modo de ventas:
    - En `REPORTE_DIARIO`, el cierre calcula las ventas en efectivo (contado + egresos − fondo − ingresos que no son venta) y alimenta el reporte diario.
    - En `DETALLADO` o `AMBOS`, un sobrante puede clasificarse como "venta sin registro" ("sin guía").
  - Guardado al cierre (repartido opcionalmente entre apartados) y monto que queda, que se propone como fondo de la siguiente apertura.
  - Parámetro `CAJA_OBLIGATORIA` (por sede): si está activo, no se registran operaciones en efectivo sin una sesión determinable.
- **Fondo de guardado (dentro del módulo `CAJA`)**
  - Un fondo por sede con saldo general y apartados. Recibe lo que se separa durante el día y lo que se guarda al cierre.
  - Salidas con categoría y naturaleza: depósito al banco (con responsable, banco y número de operación), pago de mercadería (con proveedor opcional), gastos y retiro del dueño.
  - Apartados con meta de ahorro: monto, fecha objetivo, avance y aporte sugerido por día.
  - Traspasos entre el saldo general y los apartados.
  - Consulta de saldos y resumen de salidas por naturaleza.
- **Adelantos al personal**
  - Un egreso de caja de naturaleza adelanto exige el empleado y crea su adelanto con saldo por descontar.
  - Consulta de adelantos pendientes por empleado, y aviso al cesar a un empleado con adelantos pendientes.
- **Cambios en ventas**
  - Al anular una venta en efectivo se registra la devolución en la caja.
  - El reporte diario acepta los montos de los cierres de caja.
  - El resumen de ventas muestra aparte las ventas sin registro.

## Capabilities

### New Capabilities

- `tienda/caja`: cajas por sede, sesiones con fondo heredado, modo de caja, movimientos por naturaleza, cierre con arqueo, cuadre según el modo de ventas y guardado al cierre.
- `tienda/fondo-guardado`: saldo de lo guardado por sede, apartados con meta, salidas por naturaleza y traspasos.

### Modified Capabilities

- `tienda/ventas`:
  - "Anulación de ventas" devuelve el efectivo en la caja.
  - "Reporte diario de ventas" acepta los montos que aportan los cierres de caja.
  - "Resumen de ventas" incluye las ventas sin registro por separado.
- `tienda/personal`: nuevos requisitos de adelantos al personal y del aviso al cesar con adelantos pendientes.

## Impact

- **Código:**
  - Nuevo módulo Maven `tienda/caja` (caja y fondo de guardado).
  - Cambios en `tienda/ventas` (aportes de cierre, ventas sin registro, egreso por anulación) y en `tienda/personal` (adelantos).
  - Nuevos contratos en `compartido`:
    - `RegistroCaja`, para que ventas registre movimientos sin depender del módulo de caja.
    - `AdelantosPersonal`, para validar empleados y registrar adelantos.
    - `ValidadorLista`, para que el módulo dueño de una lista valide los atributos de sus ítems.
- **Bases de empresa:** migraciones nuevas (cajas, sesiones, movimientos, fondo, apartados, adelantos, ventas sin registro) y la copia de las categorías nuevas a las empresas existentes.
- **Base de control:**
  - Alta del módulo `CAJA` y sus permisos `CAJA:VER`, `CAJA:OPERAR`, `CAJA:SUPERVISAR` y `CAJA:CONFIGURAR`.
  - Parámetros globales `CAJA_OBLIGATORIA`, `MODO_CAJA` y `TOLERANCIA_CAJA`.
  - Listas `CATEGORIA_EGRESO_CAJA` y `CATEGORIA_INGRESO_CAJA` con su naturaleza, y el atributo `efectivo` en el medio de pago EFECTIVO.
- **API:** nuevas rutas `/api/v1/cajas/**` y `/api/v1/fondo-guardado/**`, y `/api/v1/personal/empleados/{id}/adelantos`. Las ventas pueden responder `CAJA_NO_ABIERTA` y `CAJA_NO_DETERMINADA`.
- **Fuera de alcance:**
  - Cuentas por cobrar y cobros: van en el cambio `cuentas-por-cobrar`, que se implementa después de este.
  - Descuento de adelantos en el pago y liquidación por cese: van al cambio de Planilla.
  - Deuda con proveedores por mercadería comprada a crédito: va al cambio de Compras. Por ahora el pago desde el fondo solo guarda el nombre del proveedor.
  - Banco, Yape y Visa como cuentas de dinero, préstamos que no pasan por la caja, y vincular préstamos con sus intereses o con la compra que financiaron: van al cambio de Finanzas.
  - Conciliación bancaria de Yape y tarjetas.
