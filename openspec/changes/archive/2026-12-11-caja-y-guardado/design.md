# Design: caja y fondo de guardado

## Context

La motivación está en proposal.md y el comportamiento, en los specs `tienda/caja`, `tienda/fondo-guardado` y los deltas de `tienda/ventas` y `tienda/personal`. Estado actual del código que condiciona el diseño:

- **Ventas** (`tienda/ventas`):
  - `VentasServicio.registrar` valida los pagos y suma el monto a cuenta a `cliente.saldo`; `anular` lo resta.
  - El reporte diario es único por sede y fecha, y sus correcciones dejan historial (`reporte_diario_historial`).
  - `ResumenVentas` combina reportes diarios y ventas detalladas.
- **Personal** (`tienda/personal`): empleados con estado ACTIVO o CESADO (`PersonalServicio.cesar`), puestos con tipo de remuneración y permisos `PERSONAL:VER`, `PERSONAL:EDITAR` y `PERSONAL:HORARIOS`.
- **Contratos entre módulos:** viven en `compartido.api` (`SedeConsulta`, `Parametros`, `ListasValores`, `VerificadorUsoLista`, `InicializadorEmpresa`). Los módulos de tienda solo dependen de la API pública de otros, y `ArquitecturaModulosTest` (Spring Modulith) lo verifica.
- **Listas de valores:** son genéricas, con ítems globales y propios y un JSON de `atributos` por ítem. Hoy ningún módulo valida los atributos de las listas que usa.
- **Persistencia:** cada módulo aporta sus migraciones `db/empresa/V1_n__*.sql`; la última es `V1_7__personal`. La base de control tiene `V1_1` y `V1_2`.
- **Referencia real:** dos hojas del cuaderno de una tienda fijan los cálculos:
  - Fondo anterior + ventas anotadas + "sin guía" − gastos = efectivo contado; contado − guardado = lo que queda.
  - Lo guardado se acumula varios días y sale por depósitos de distintas personas hasta que "no queda nada".
  - Se separa un monto diario para una meta (100 por día hasta 500).

## Goals / Non-Goals

**Goals:**
- Que el efectivo de cada venta y anulación quede en la sesión correcta dentro de la misma transacción de la operación.
- Que el cierre sirva tanto a tiendas que registran cada venta como a las que solo cuadran caja, sin cargar los datos dos veces.
- Que adelantos, financiamiento, compras de mercadería, traslados y retiros del dueño nunca se cuenten como gasto del negocio.
- Que el saldo de lo guardado siempre sea la suma de sus movimientos y nunca se escriba a mano.

**Non-Goals:**
- Sesiones con varios titulares. En modo `COMPARTIDA` la sesión tiene un titular (quien abre) y los demás operan en ella.
- Recalcular sesiones cerradas: una anulación posterior al cierre se registra en la sesión que corresponde en ese momento.
- Descontar adelantos en el pago o liquidarlos al cesar (Planilla).
- Cuentas de dinero (banco, Yape) y deuda con proveedores (Finanzas y Compras).
- Contabilidad (asientos o plan de cuentas).

## Decisions

### D1. Caja y fondo de guardado en un módulo nuevo (`tienda/caja`, `CAJA`)

El fondo de guardado solo recibe dinero desde la caja y comparte sus categorías y naturalezas, así que vive en el mismo módulo Maven y se contrata con él. Son dos capacidades de spec porque responden preguntas distintas.

*Alternativa:* un módulo `TESORERIA` aparte. Se descartó porque obligaría a contratar dos módulos para cuadrar un día, y Finanzas generalizará el fondo como una cuenta de dinero más adelante.

### D2. Dependencias entre módulos sin ciclos

- **Ventas → caja:** mediante el contrato `compartido.api.RegistroCaja`:
  - `resolverSesion(sedeId, usuarioId, cajaId?)`, que aplica `MODO_CAJA` y `CAJA_OBLIGATORIA`.
  - `registrar(...)`, que registra el movimiento.

  Ventas lo obtiene con `ObjectProvider` y lo llama dentro de su transacción. Si `CAJA` no tiene acceso efectivo en la empresa, la llamada no hace nada. El contrato queda disponible para otros módulos (cobros en `cuentas-por-cobrar`).
- **Caja → ventas:** a través de la API pública de ventas (`VentasApi`). La usa para:
  - Sumar el cierre al reporte diario (`aportarCierre`).
  - Registrar una venta sin registro (`registrarVentaSinRegistro`).
  - Leer `MODO_VENTAS` de la sede.

  `CAJA` depende de `VENTAS` en el catálogo, así que esta dirección es legítima.
- **Caja → personal:** mediante el contrato `compartido.api.AdelantosPersonal`, que personal implementa:
  - `verificarActivo(empleadoId)`, para pagos y adelantos.
  - `registrarAdelanto(empleadoId, fecha, monto, movimientoId)`, en la misma transacción del egreso.

  Si `PERSONAL` no está contratado, se aceptan pagos a personal sin empleado y se rechazan los adelantos (`PERSONAL_NO_DISPONIBLE`), porque un adelanto sin empleado no se podría descontar.

*Alternativa:* eventos de dominio después del commit. Se descartó porque `CAJA_OBLIGATORIA` debe rechazar la venta antes de confirmarla, y el cuadre y el adelanto deben quedar en la misma transacción que el movimiento de caja.

### D3. Modelo de caja

- **`caja`:** `id`, `sede_id`, `codigo` (único por sede), `nombre`, `activo`.
- **`caja_sesion`:**
  - `caja_id`, `sede_id`, `usuario_id` (titular), `estado` (ABIERTA o CERRADA), `fecha` (de apertura, en zona Lima), `abierta_en`, `cerrada_en`, `cerrada_por`, `modo_ventas` (el vigente al cerrar).
  - Apertura: `fondo_propuesto`, `fondo_inicial`, `diferencia_apertura`.
  - Cierre: `esperado`, `contado`, `desglose` (JSONB por denominación), `declarados` (JSONB: medio → monto), `diferencia`, `justificacion`, `venta_sin_registro`, `ventas_efectivo_calculadas`, `guardado`, `queda`, `observaciones`.
  - Índices únicos parciales: `(caja_id) WHERE estado='ABIERTA'` y `(usuario_id, sede_id) WHERE estado='ABIERTA'`. La base de datos impide dos sesiones abiertas aunque dos peticiones lleguen a la vez.
- **`caja_movimiento`** (solo se insertan filas):
  - Campos: `sesion_id`, `tipo` (INGRESO o EGRESO), `origen` (VENTA, ANULACION_VENTA, MANUAL, SEPARACION, GUARDADO_CIERRE, u otro que registre un módulo vía `RegistroCaja`), `categoria`, `naturaleza`, `medio_pago`, `monto`, `referencia_id`, `empleado_id`, `motivo`, `usuario_id`, `fecha`.
  - La naturaleza se copia de la categoría al registrar el movimiento. Así los reportes no dependen de cambios posteriores en la lista.
- **Efectivo:**
  - **Efectivo esperado** = fondo + ingresos − egresos de los movimientos en efectivo, sin el guardado al cierre, que ocurre después del arqueo. Las separaciones durante el día sí cuentan.
  - Se identifica por el atributo `{"efectivo": true}` en `MEDIO_PAGO`, que se agrega al ítem global EFECTIVO.
- **Concurrencia:** se bloquea la fila de la sesión (`FOR UPDATE`) al registrar egresos y al cerrar.
- **Límite de egresos:** en DETALLADO o AMBOS un egreso o una separación no puede superar el efectivo esperado. En REPORTE_DIARIO no se controla, porque el cajón tiene ventas que no están registradas.
- **Fondo propuesto:** es el `queda` de la última sesión CERRADA de la caja (0 si no hay).

### D4. Categorías con naturaleza: listas validadas por su dueño

- **Listas:**
  - `CATEGORIA_EGRESO_CAJA` admite GASTO, GASTO_FINANCIERO, PAGO_PERSONAL, ADELANTO_PERSONAL, COMPRA_MERCADERIA, FINANCIAMIENTO, TRASLADO y RETIRO_DUENO.
  - `CATEGORIA_INGRESO_CAJA` admite FINANCIAMIENTO y TRASLADO.
  - La naturaleza va en `atributos.naturaleza`.
- **Validación por el módulo dueño:** se agrega el contrato `compartido.api.ValidadorLista`, que `ListasServicio` consulta al agregar o editar ítems. Caja lo implementa para sus dos listas:
  - Exige una naturaleza válida.
  - Impide cambiarla si la categoría tiene movimientos en caja o en el fondo, apoyándose en el `VerificadorUsoLista` que ya existe.
- **Gasto del negocio:** solo GASTO, GASTO_FINANCIERO y PAGO_PERSONAL. La regla vive en un enum `Naturaleza` con `esGasto()`, usado por la sesión y por el fondo.
- **Semillas globales:**
  - Egresos: Gasto menor y Servicios (GASTO); Interés de préstamo (GASTO_FINANCIERO); Pago de personal (PAGO_PERSONAL); Adelanto de personal (ADELANTO_PERSONAL); Compra de mercadería (COMPRA_MERCADERIA); Pago de préstamo (FINANCIAMIENTO); Guardado y Depósito en banco (TRASLADO); Retiro del dueño (RETIRO_DUENO).
  - Ingresos: Préstamo recibido y Aporte del dueño (FINANCIAMIENTO); Reposición de fondo (TRASLADO).

*Alternativa:* naturalezas como enumeración sin categorías configurables. Se descartó porque las tiendas usan sus propios nombres (la "cebada" del cuaderno).

### D5. Cuadre según el modo de ventas

- **DETALLADO o AMBOS:**
  - Diferencia = contado − esperado.
  - Un sobrante puede declararse como `venta_sin_registro` (todo o parte). Esa parte deja de ser diferencia, y la caja llama a `VentasApi.registrarVentaSinRegistro(sede, fecha, monto, sesion)`.
  - Ventas guarda el monto en `venta_sin_registro`, y `ResumenVentas` lo suma al efectivo del día mostrándolo aparte.
  - Solo un faltante mayor que la tolerancia exige justificación.
- **REPORTE_DIARIO:**
  - No hay ventas automáticas en la sesión.
  - `ventas_efectivo_calculadas` = contado + egresos manuales y separaciones − fondo − ingresos que no son venta: los manuales y los que registran otros módulos vía `RegistroCaja`, como los cobros (el guardado al cierre no entra).
  - El cierre llama a `VentasApi.aportarCierre(sede, fecha_apertura, {EFECTIVO: calculado, ...declarados}, sesion)`, que crea el reporte del día o le suma los montos y deja una fila en `reporte_diario_historial` con `sesion_id`.
  - Si el cálculo da negativo, el cierre se rechaza: significa un error de conteo o un egreso mal registrado.
- **Fecha del aporte:** es la de apertura de la sesión, así un turno que cruza la medianoche no se reparte entre dos días.

Con la hoja del 01/09: 1141.90 + 599.00 − 40.90 = 1700.00 de ventas en efectivo, más Visa 115.00.

### D6. Modo de caja

`MODO_CAJA` (por sede, `POR_USUARIO` por defecto) decide la sesión de una operación con efectivo:
1. La sesión propia del usuario en la sede, si existe.
2. Si no, en `COMPARTIDA`: la caja indicada en la petición (`cajaId`) si tiene sesión abierta, o la única sesión abierta de la sede. Si hay varias abiertas y no se indicó caja, la operación se rechaza (`CAJA_NO_DETERMINADA`).
3. Si no hay sesión: la operación se rechaza con `CAJA_NO_ABIERTA` cuando `CAJA_OBLIGATORIA` está activo; si no, se registra sin caja.

En `COMPARTIDA`, cualquier usuario con `CAJA:OPERAR` registra movimientos manuales en la sesión compartida. Solo el titular o un supervisor la cierra.

### D7. Modelo del fondo de guardado

- **`fondo_guardado`:** una fila por sede (`sede_id` único), `saldo_general`. Se crea la primera vez que la sede guarda algo.
- **`fondo_apartado`:** `sede_id`, `nombre`, `meta` (nula = sin meta), `fecha_objetivo`, `saldo`, `estado` (ABIERTO o CERRADO), `cumplido_en`.
- **`fondo_movimiento`** (solo se insertan filas):
  - `sede_id`, `apartado_id` (nulo = saldo general), `tipo` (ENTRADA, SALIDA, TRASPASO_ENTRADA o TRASPASO_SALIDA), `origen` (SEPARACION, GUARDADO_CIERRE, MANUAL o TRASPASO), `categoria`, `naturaleza`, `monto`, `fecha`, `usuario_id`.
  - Detalle: `responsable`, `banco`, `numero_operacion`, `proveedor`, `motivo`, `sesion_id`, `traspaso_id` (une las dos filas de un traspaso).
- **Saldos:** `saldo_general` y `fondo_apartado.saldo` se mantienen desnormalizados en la misma transacción. Una prueba verifica que coinciden con la suma de movimientos. Un `CHECK (saldo >= 0)` los protege.
- **Concurrencia:** se bloquea la fila de `fondo_guardado` de la sede (`FOR UPDATE`) en toda entrada, salida o traspaso, incluidos los que vienen de la caja.
- **Caja → fondo:** la separación durante el día y el guardado al cierre crean el egreso TRASLADO en la sesión y la entrada en el fondo en la misma transacción, con `sesion_id`.
- **Permisos:** `CAJA:OPERAR` para entradas manuales, salidas y traspasos; `CAJA:VER` para consultar; `CAJA:CONFIGURAR` para crear y cerrar apartados.

### D8. Apartados con meta

- **Avance** = saldo / meta, con tope de 100 %. La meta queda cumplida (`cumplido_en`) la primera vez que el saldo llega a la meta.
- **Aporte sugerido** = (meta − saldo) / días restantes. Los días restantes van de hoy a la fecha objetivo, ambos incluidos. Si hoy ya hubo un aporte al apartado, se cuenta desde mañana, para que el lunes, después de aportar 100, siga sugiriendo 100 y no 80. Sin fecha objetivo no hay aporte sugerido. Vencida la fecha, se sugiere lo que falta.
- **Cierre:** un apartado con meta cumplida se cierra solo cuando su saldo vuelve a 0. Los apartados sin meta se cierran a pedido y solo con saldo 0.

### D9. Adelantos al personal

- **`adelanto`** (en personal): `empleado_id`, `fecha`, `monto`, `saldo` (por descontar), `movimiento_caja_id`, `estado` (PENDIENTE o DESCONTADO).
- Se crea solo mediante `AdelantosPersonal.registrarAdelanto`, dentro de la transacción del egreso de caja. No hay ruta para crearlos sueltos: todo adelanto sale de la caja.
- **Consulta:** `GET /api/v1/personal/empleados/{id}/adelantos` con `PERSONAL:VER`, que devuelve los adelantos y el total pendiente.
- **Cese:** `PersonalServicio.cesar` incluye `adelantosPendientes` en la respuesta. No bloquea: la liquidación es de Planilla, que también descontará el saldo.

### D10. Parámetros, permisos, listas y planes (base de control `V1_3__caja_guardado.sql`)

- Módulo `CAJA` (depende de `VENTAS`) con permisos `CAJA:VER`, `CAJA:OPERAR`, `CAJA:SUPERVISAR` y `CAJA:CONFIGURAR`.
- `CAJA` en los planes PRUEBA y PRO.
- Parámetros, todos con valor por sede:
  - `CAJA_OBLIGATORIA` (booleano, false).
  - `MODO_CAJA` (texto, `POR_USUARIO`).
  - `TOLERANCIA_CAJA` (decimal, 0.00).
- Atributo `efectivo` en el ítem EFECTIVO y las listas globales de categorías de D4.

Como `CAJA` es un módulo nuevo, sus permisos llegan al Administrador al contratarlo, con la sincronización que ya existe. Este cambio no agrega permisos a módulos ya contratados.

### D11. Migraciones de empresa

Las versiones son únicas entre módulos porque comparten la ubicación `db/empresa`:

- **`V1_8__ventas_cierres.sql`** (ventas): tabla `venta_sin_registro` y columnas `reporte_diario_historial.sesion_id` y `origen` (MANUAL o CIERRE).
- **`V1_9__caja.sql`** (caja):
  - Tablas de caja y del fondo de guardado.
  - Agrega a `lista_item` de la empresa el atributo `efectivo` del ítem EFECTIVO y copia las categorías globales nuevas. Así las empresas aprovisionadas antes de este cambio quedan igual que las nuevas.
- **`V1_10__adelantos.sql`** (personal): tabla `adelanto`.

## Risks / Trade-offs

- **[Riesgo]** En REPORTE_DIARIO no se pueden detectar faltantes: un robo o un error de conteo se ven como menos ventas, igual que en el cuaderno. → Se documenta en la respuesta del cierre (`deteccionFaltantes: false`). Una tienda que quiera control real debe registrar ventas (modo AMBOS).
- **[Riesgo]** Doble conteo si el usuario además registra a mano el reporte del mismo día. → El historial guarda el origen de cada aporte y la consulta lo muestra. El registro manual de un día que ya tiene aportes de cierre se rechaza con el `Reporte duplicado` de siempre, que obliga a corregir con historial.
- **[Riesgo]** Clasificar como "venta sin registro" lo que en realidad es otra cosa (un vuelto mal dado) infla las ventas. → La clasificación es explícita en cada cierre y queda auditada en la sesión. El resumen la muestra aparte.
- **[Riesgo]** Un apartado puede usarse como "caja chica" paralela y esconder gastos. → Toda salida exige categoría con naturaleza, y el resumen del fondo las muestra junto a las de la caja.
- **[Trade-off]** Una anulación posterior al cierre no corrige la sesión original. → La sesión cerrada nunca cambia. El movimiento conserva la referencia a la venta.
- **[Trade-off]** Los adelantos quedan pendientes hasta que exista Planilla. → Se ven en la ficha del empleado y al cesarlo. Mientras tanto, el descuento se hace a mano.
- **[Riesgo]** Una empresa con un medio de efectivo propio sin marcar registraría ese efectivo como si fuera otro medio. → La configuración de listas muestra el atributo `efectivo`.

## Migration Plan

1. Desplegar la versión nueva. Al arrancar se ejecutan `V1_3` en control y `V1_8` a `V1_10` en cada empresa, con el migrador de concurrencia limitada que ya existe.
2. Comprobar en `/plataforma/migraciones` que ninguna empresa quedó con esquema fallido.
3. **Si hay que volver atrás:** las migraciones solo agregan tablas y columnas, así que la versión anterior sigue funcionando e ignora la caja, el fondo y los adelantos. Lo registrado mientras tanto se conserva y vuelve a verse al desplegar otra vez.
