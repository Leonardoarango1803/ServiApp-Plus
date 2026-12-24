# Design

## Context

Ver proposal.md (Why). Lo que existe hoy y condiciona el diseño:

- **Ventas** (`tienda/ventas`):
  - `VentasServicio.registrar` confirma una venta detallada en una transacción: correlativo por sede, líneas con descuento, cupón, pagos, caja, documento por cobrar y salida de stock.
  - `registrarDePedido` hace lo mismo para un pedido web, con su cargo de envío.
  - `anular` revierte stock, caja, cuentas, finanzas y promociones.
  - No hay devolución parcial.
  - Ventas usa otros módulos por interfaces de `compartido.api` (`RegistroCaja`, `PromocionesVenta`, `MovimientosCuentas`) inyectadas con `ObjectProvider`: si el módulo no está, no pasa nada.
- **Pagos en línea** (`tienda/pagos`) ya resolvió el mismo problema con una pasarela externa:
  - interfaz `PasarelaPago` y `RegistroPasarelas`;
  - `PasarelaSimulada` con su controlador de pruebas;
  - `Credenciales` (AES-GCM con una clave de la plataforma, enmascarado, 503 sin clave);
  - `CuentasPasarelaServicio` (PRUEBA → PRODUCCION);
  - `CobrosProgramados`, que recorre `EmpresasActivas` con `ContextoEmpresa.ejecutarComo`;
  - `FuenteCobrosEnRevision`, una `FuenteVencimientos` para la bandeja.
- **Datos que facturación necesita y viven en otros módulos:**
  - el RUC y la razón social, en `EmpresaActual.Datos`, sin `rucVerificado`;
  - el régimen tributario por período, en `notificaciones.tributos`, sin interfaz en `compartido.api`;
  - las unidades de medida, en la lista `UNIDAD_MEDIDA`, con `atributos` jsonb;
  - `TASA_IGV`, como parámetro global;
  - el reparto de descuentos, en `ventas.servicio.Prorrateo`.
- **Migraciones:** control `V1_27` y empresa `V1_55` son las siguientes libres. Las de empresa van en el módulo dueño de cada tabla: catálogo `V1_55`, ventas `V1_56` y facturación `V1_57`. `EsquemaAnterior.ULTIMA` pasa a "1.57".

## Goals / Non-Goals

**Goals:**
- Un módulo `tienda/facturacion` que no toque la lógica de ventas más que con un aviso en tres puntos: confirmar, anular y devolver.
- Numeración sin huecos ni duplicados bajo concurrencia, en la misma transacción que la venta.
- Envío desacoplado: ninguna llamada al proveedor dentro de la transacción de la venta.
- Agregar un PSE real escribiendo solo un adaptador.

**Non-Goals:**
- Generar o firmar XML UBL en la plataforma. El proveedor lo hace; el simulado devuelve un XML de muestra.
- Representación impresa en PDF hecha por la plataforma. La API da los datos y el PDF del proveedor.
- Reprocesar comprobantes de prueba como reales, o pasarlos de una cuenta a otra.

## Decisions

### 1. Módulo nuevo `tienda/facturacion`, enganchado a ventas por una interfaz opcional
Ventas define y llama a `compartido.api.ComprobantesVenta`, con `ObjectProvider` como `RegistroCaja`:
- `alConfirmar(ventaId, tipoPedido)`, dentro de la transacción de la venta;
- `alAnular(ventaId)`;
- `alDevolver(ventaId, devolucionId)`.

Facturación la implementa y lee la venta por `compartido.api.VentasComprobante`, que implementa ventas (cliente, líneas netas y pagos a cuenta): así facturación depende solo de `compartido`. Las reglas del comprobante (RUC, S/ 700, NRUS) se validan en `alConfirmar`: un `ErrorNegocio` revierte toda la venta, como pide la spec. `alConfirmar` no hace nada si el módulo no está activo o si la empresa nunca conectó una cuenta del proveedor: el módulo viene en los planes PRUEBA y PRO, y una tienda que no factura electrónicamente debe vender como antes. Cuenta una cuenta eliminada, para que cambiar de proveedor no deje ventas sin comprobante en el intervalo.

*Alternativa descartada:* eventos de Spring después del commit. No permiten rechazar la venta ni numerar en la misma transacción, y una caída entre el commit y el evento deja una venta sin comprobante y sin rastro.

### 2. Importes: ventas da líneas netas, facturación separa el IGV
`VentasComprobante.venta` devuelve cada línea con su importe final: el descuento de línea aplicado y el cupón o el descuento global repartido con `Prorrateo`, cuyo ajuste va a la línea mayor. El cargo de envío llega como una línea de servicio. Así la suma cuadra con `venta.total` por construcción.

Facturación aplica la afectación y la tasa:
- `valor = round2(importe / (1 + tasa))`;
- `igv = importe - valor`.

Los totales salen de sumar las líneas. La tasa y la afectación se copian al comprobante: cambiarlas después no altera lo emitido. La devolución usa el mismo cálculo sobre las cantidades devueltas, con el importe unitario neto de la línea original.

### 3. Numeración con bloqueo de la fila de la serie
`serie_comprobante(id, sede_id, tipo, serie, siguiente, activa)`. Se toma el número con `SELECT … FOR UPDATE` sobre la serie y se incrementa en la misma transacción. Restricción única `(serie, numero)` en `comprobante`.

*Alternativa descartada:* secuencias de PostgreSQL. No se revierten, y dejarían huecos con ventas que fallan después de numerar.

### 4. Estados y envío desde un proceso programado con reintentos
`ComprobantesProgramados`, cada minuto y por empresa activa (patrón `CobrosProgramados`):
- envía los `PENDIENTE` vencidos de su `proximo_intento`, con espera exponencial: 1, 2, 4… minutos, hasta 60;
- consulta los tickets de resúmenes y bajas `ENVIADO`;
- marca los fuera de plazo.

A las 06:00 de Lima arma el resumen del día anterior. Cada envío va en su propia transacción y bloquea el comprobante con `FOR UPDATE SKIP LOCKED`, para que dos instancias no lo envíen a la vez. Reenviar a pedido usa el mismo camino con `proximo_intento = ahora`.

Tras confirmar una venta, un `@TransactionalEventListener(AFTER_COMMIT)` interno de facturación intenta el primer envío en otro hilo, para que la boleta salga en segundos sin esperar al minuto. Si falla, queda para el programado.

### 5. Interfaz `ProveedorFacturacion`
Calco de `PasarelaPago`:
- `codigo()` y `credenciales()`, con la descripción de cada campo;
- `verificarCredenciales`;
- `enviar(Comprobante)`, que devuelve un resultado o un ticket;
- `enviarResumen` y `enviarBaja`, que devuelven un ticket;
- `consultarTicket`;
- `resumenPorPlataforma()`, que dice si espera el resumen diario.

Los errores de red lanzan `ProveedorNoDisponible`, que deja el comprobante en `PENDIENTE`. Hay un `RegistroProveedores` y un catálogo en la base de control (`plataforma.proveedor_facturacion`), activado por el ADMIN como `pasarela_pago`. `ProveedorSimulado` aplica las reglas por nombre del cliente y guarda tickets en memoria con resultado diferido de un ciclo.

### 6. Credenciales con su propia clave
Facturación cifra con `compartido.seguridad.CifradorAesGcm`, que ya usan la mesa de ayuda y los respaldos, y con su propia clave `app.facturacion.clave-cifrado` (`FACTURACION_CLAVE_CIFRADO`). Pagos no cambia. Las claves separadas permiten rotarlas sin tocar el otro módulo. La columna cifrada se marca como secreta para la exportación de datos, y la auditoría usa `Cambios.secreto`.

### 7. Datos de otros módulos por `compartido.api`
- `EmpresaActual.Datos` suma `rucVerificado`.
- Nueva `RegimenesTributarios.vigente(LocalDate)`, implementada por notificaciones (tributos). Sin el módulo o sin régimen configurado, devuelve vacío, y entonces no se aplica la regla de NRUS: no hay base para negar la factura.
- `SedeConsulta` ya da la dirección de la sede.

El código SUNAT de la unidad es el atributo `codigoSunat` de la lista `UNIDAD_MEDIDA`. La migración de control lo agrega a las unidades globales sembradas (`UND`→`NIU`, `KG`→`KGM`, `MT`→`MTR`, `LT`→`LTR`, `CAJA`→`BX`…). La de empresa completa las listas propias: por código conocido y, si no, `NIU`.

### 8. Afectación en el producto
Columna `producto.afectacion_igv`, con `GRAVADO` por defecto y un check de los tres valores. En el modelo de variantes, el modelo lleva su afectación y la variante la hereda al generarse, como el precio. La ve el catálogo, ventas la pasa en cada línea de `VentasComprobante` y facturación no consulta el catálogo directamente.

### 9. Devolución parcial en ventas
Tablas nuevas:
- `venta_devolucion`: venta, motivo, almacén, total, usuario y caja;
- `venta_devolucion_linea`: línea de venta, cantidad e importe.

`DevolucionesServicio.devolver` valida las cantidades contra lo devuelto antes (con bloqueo de la venta) y hace lo siguiente:
- devuelve stock con un ingreso de inventario `DEVOLUCION_VENTA`;
- reduce el documento por cobrar sin cobros (`cuentasCobrar.reducir`) y el saldo del cliente;
- registra en caja el resto como `EGRESO` en efectivo, con origen `DEVOLUCION_VENTA`;
- avisa a facturación.

Si la venta se pagó en línea, devuelve el aviso de reembolso pendiente, como `anular`. Los reportes de ventas restan las devoluciones por su fecha, como otra fuente de `FuentesReporteVentas`. Una venta `DEVUELTA` sigue contando en su fecha como una vendida, sin excluirse como las anuladas: lo devuelto ya se resta en la fecha de cada devolución, y excluirla lo restaría dos veces.

Decisiones tomadas al implementar:
- Una venta cargada a planilla del personal no admite devoluciones (422 `DEVOLUCION_NO_PERMITIDA`): prorratear el cargo de planilla queda fuera de este cambio.
- El cargo de envío no se devuelve; una devolución completa suma las líneas, sin el envío.
- Con algún pago en línea en la venta, nada se reembolsa en caja: queda el aviso de reembolso pendiente.
- Una devolución no libera el uso de cupones ni promociones; solo la anulación lo hace.
- Anular una venta con devoluciones anula lo que queda: el stock no devuelto vuelve con un ingreso nuevo y la caja devuelve lo pagado menos lo ya reembolsado en efectivo.
- `VENTAS_PAGOS` y el margen del comparativo de sedes no descuentan devoluciones: muestran lo cobrado y lo vendido.
- El stock devuelto entra a un almacén de la sede de la venta (si no, 400 en `almacenId`); llevarlo a otra sede es un traslado.
- Límite conocido: si una venta pagada con un medio que entra a una cuenta de Finanzas (por ejemplo Yape) tuvo un reembolso en efectivo y después se anula, Finanzas revierte el ingreso completo de esa cuenta aunque la caja ya devolvió una parte en efectivo. Queda para un cambio de Finanzas.

### 10. Archivos del proveedor
XML, CDR y PDF se guardan con `AlmacenArchivos` en la carpeta privada de la empresa, con ruta `facturacion/<anio>/<mes>/<serie>-<numero>.<ext>`. Así entran en respaldos y exportación sin cambios. La descarga verifica permiso y sede antes de leer.

### 11. Avisos y auditoría
`FuenteComprobantes` implementa `FuenteVencimientos` con la fuente `COMPROBANTE`, el módulo `FACTURACION` y el permiso `FACTURACION:EMITIR`. Las acciones auditadas son estas, con las credenciales siempre en `Cambios.secreto`:
- `FACTURACION.CUENTA_CONECTADA`, `CUENTA_ACTIVADA`, `CUENTA_ELIMINADA`;
- `FACTURACION.SERIE_CREADA`;
- `FACTURACION.COMPROBANTE_EMITIDO` (manual), `COMPROBANTE_REENVIADO`, `BAJA_SOLICITADA`;
- `VENTAS.VENTA_DEVUELTA`.

### 12. QR y hash
El texto del QR sigue el formato de SUNAT, separado por `|`: RUC emisor, tipo, serie, número, IGV, total, fecha, tipo y número de documento del cliente, y hash. El hash es el que devuelve el proveedor; sin él, el QR no se ofrece.

El hash SUNAT es público (va impreso en el comprobante), así que la exportación de datos lo incluye: `comprobante.hash` es una excepción explícita a la regla que omite las columnas llamadas `hash`.

## Risks / Trade-offs

- [Riesgo] Un proveedor caído varios días hace que se pase el plazo de envío. → El comprobante sigue reintentándose, queda marcado fuera de plazo y genera un aviso. La empresa puede cambiar de proveedor: los `PENDIENTE` salen con la cuenta activa al momento del envío.
- [Riesgo] La validación dentro de `alConfirmar` alarga la transacción de la venta. → Solo hace lecturas locales y la numeración: sin red.
- [Riesgo] La espera del bloqueo de la serie con muchas cajas. → El bloqueo dura lo que queda de la transacción de la venta. Con una serie por caja (B001, B002) se reparte. El volumen esperado de una pyme no lo justifica antes.
- [Trade-off] El proveedor simulado no valida un XML real. Las pruebas cubren la plataforma, no la conformidad UBL, que es del PSE.
- [Riesgo] Una boleta rechazada en un resumen arrastra el resumen entero de vuelta a `PENDIENTE`. → El resumen guarda sus ítems. El aviso dice qué resumen falló, y un usuario corrige y reenvía antes del siguiente día.
- [Riesgo, revisión de seguridad] Un número con exponente enorme (`1E+999999999`) en la emisión manual haría que el redondeo construya un entero de mil millones de dígitos. → La cantidad, el precio y el importe de cada línea tienen tope y escala máxima, comprobados antes de cualquier cálculo. El mismo riesgo existe en otros módulos que reciben montos y queda para un cambio propio, con un límite global en la lectura del JSON.
- [Decisión, revisión de seguridad] El resumen diario lleva las boletas de toda la empresa: enviarlo a pedido exige acceso a todas las sedes (403 `SEDE_NO_PERMITIDA`). La lista de resúmenes sigue visible a quien tiene `FACTURACION:CONSULTAR`, porque solo muestra identificadores, cantidades y la respuesta del proveedor.
- [Trade-off] Facturación lee la venta en la misma transacción, por `VentasComprobante`. Ventas llama a `alConfirmar` al final de la confirmación, con el documento por cobrar ya creado: si el comprobante se rechaza, la transacción revierte todo lo hecho.

## Migration Plan

1. `V1_27` (control):
   - `proveedor_facturacion` con `SIMULADO`;
   - módulo `FACTURACION` (depende de `VENTAS`) y sus 3 permisos;
   - parámetros globales `PLAZO_ENVIO_COMPROBANTES_DIAS`, `PLAZO_BAJA_COMPROBANTES_DIAS` y `EMISION_COMPROBANTES`;
   - `codigoSunat` en las unidades globales.
2. Empresa, cada una en el módulo dueño de sus tablas:
   - `V1_55` (catálogo): `afectacion_igv` en producto y modelo, y `codigoSunat` en las unidades propias;
   - `V1_56` (ventas): devoluciones y sus líneas;
   - `V1_57` (facturación): tablas de cuenta, serie, comprobante, línea, cuota, evento, resumen y baja.
   No toca ventas existentes: el módulo empieza vacío.
3. `EsquemaAnterior`: `ULTIMA = "1.57"` y el borrado de V1_55 a V1_57 al inicio de `SIN_MULTI_SEDE`.
4. Despliegue: sin `FACTURACION_CLAVE_CIFRADO`, el módulo responde 503 y las ventas siguen sin comprobante. Rollback: desactivar el módulo en los planes. Las migraciones solo agregan, y el código anterior las ignora.

## Open Questions

- La lista exacta de unidades SUNAT a mapear en las semillas (catálogo 03) se completa al implementar; las no reconocidas quedan `NIU`.
- La hora del resumen diario (06:00) puede pasar a parámetro si alguna empresa lo pide.
