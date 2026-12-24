# Propuesta: compras

## Why

Así se repone la mercadería en la tienda real:

- **Lista de faltantes:** durante la semana, cuando el dueño lo pide, el cajero o el encargado revisa qué modelos, tallas o colores faltan y lo anota a mano. Por ejemplo: "pantalón jean varón clásico talla 28" o "polo varón de 45 soles, faltan rojo, verde y negro".
- **Envío al dueño:** la lista se le manda por WhatsApp, escrita o en foto.
- **Compra:** el dueño compra en persona, por menor, o le pide directamente a un proveedor por celular o WhatsApp. Lo comprado viaja como encomienda en sacos.
- **Llegada:** a veces la agencia entrega en la tienda y el cajero paga el flete. Otras veces la encomienda queda en el terminal y un empleado va a recogerla, con pasajes de ida y vuelta.
- **Conteo:** en la tienda se cuenta en el "cuaderno de ingresos de mercadería", con fecha, cantidad y descripción. Las cantidades se suman por partes: "12+14 polos deportivos dama", "8+5+5 shorts varón".
- **Visto bueno:** se le envía al dueño la foto del conteo y él lo contrasta con lo que mandó.

Hoy nada de esto deja rastro. Lo que no se consiguió se olvida o se vuelve a pedir sin saber cuántas veces faltó. El flete y los pasajes se pierden entre los gastos del día. Lo que se compra a crédito a un proveedor solo vive en la memoria del dueño. `caja-y-guardado` y `cuentas-por-cobrar` dejaron para este cambio la deuda con proveedores. Por ahora el fondo de guardado solo guarda el nombre del proveedor.

El sistema es multiempresa, así que cada empresa debe poder adaptar este flujo sin cambios de código: proveedores, agencias, motivos, tallas, colores y gastos se administran como datos.

## What Changes

- **Módulo nuevo `COMPRAS`** (depende de `INVENTARIO`). Permisos:
  - `COMPRAS:VER`.
  - `COMPRAS:ANOTAR`: anotar faltantes.
  - `COMPRAS:GESTIONAR`: pedidos, seguimiento, compras y proveedores.
  - `COMPRAS:RECIBIR`: llegada, gastos de recepción y conteo.
  - `COMPRAS:APROBAR`: visto bueno.
  - `COMPRAS:PAGAR`: pagos a proveedores.
- **Proveedores:** CRUD por empresa.
  - Datos: nombre, documento opcional (RUC o DNI), teléfono y WhatsApp, contacto, lugar (p. ej. "Gamarra, galería X, stand 12"), plazo de crédito y notas.
  - Historial de costos de compra por producto y proveedor.
- **Lista de faltantes y pedidos:**
  - **Lista abierta por sede.** Durante la semana se anotan líneas en texto libre, con cantidad, tallas, colores y precio de referencia opcionales. Cada línea se puede vincular a un producto del catálogo. Las tallas y los colores son listas configurables.
  - **Sugerencias:** los productos bajo su stock mínimo se pueden agregar a la lista con la cantidad que falta.
  - **Envío como pedido:** el pedido va al dueño (número configurable) o directamente a un proveedor.
    - El sistema arma el texto del mensaje con un encabezado configurable y lo abre en WhatsApp con un enlace `wa.me`, o lo deja listo para copiar.
    - Al enviarse, empieza una nueva lista abierta para lo que se siga anotando.
  - **Seguimiento por línea:** PENDIENTE, COMPRADO (cantidad comprada opcional; si es menor que lo pedido queda parcial) o NO_COMPRADO con un motivo configurable (no había, ya no lo venden, precio, no alcanzó el dinero).
  - **Cierre del pedido:** cada línea no comprada, o el saldo de una parcial, se **traslada al siguiente pedido** o se **desiste** con motivo. Nada se borra, y cada faltante muestra en cuántos pedidos estuvo.
- **Registro de compras:**
  - Datos: proveedor (opcional al contado), fecha, comprobante opcional, pedido de origen opcional y foto del comprobante.
  - Líneas en texto libre con producto opcional, cantidad y costo unitario. Una línea vinculada a una línea del pedido la marca como comprada.
  - **Pago:** al contado desde la caja, el fondo de guardado o un medio externo (dinero del dueño, transferencia o Yape), o a crédito, o una mezcla.
  - El costo es lo efectivamente pagado; el IGV no se separa.
- **Recepción de mercadería:**
  - **Envío:** cuando el dueño despacha la encomienda, registra la agencia (lista configurable), el número de guía o recibo, los bultos, el destino (TIENDA o TERMINAL), la foto del recibo y lo que va dentro (desde sus compras, desde las líneas compradas del pedido o a mano). Si el proveedor entrega directo, la recepción empieza en la tienda.
  - **Llegada:** se registra cuándo llega al terminal y cuándo a la tienda.
  - **Gastos de recepción:** flete y pasajes, con categorías de gasto configurables. Salen de la caja como gasto del día, o por un medio externo, y quedan ligados a la recepción.
  - **Conteo digital del cuaderno de ingresos:** una cantidad por línea, que se puede ingresar por partes (12+14), con la foto del cuaderno. También admite líneas que no se esperaban. Se compara contra lo esperado: sobrantes, faltantes y diferencias por línea.
  - **Visto bueno del dueño:** aprueba u observa con una nota, y la observación devuelve el conteo para corregirlo. Con el parámetro `APROBACION_RECEPCION` en falso, el conteo se aprueba solo.
  - **Al aprobar:** las líneas vinculadas a productos entran al stock del almacén elegido como ingreso por COMPRA, con el costo de la compra.
  - **Costo total de la recepción:** mercadería más gastos, como dato informativo.
- **Cuentas por pagar:**
  - El saldo a crédito de una compra genera un documento por pagar, que vence según el plazo del proveedor.
  - Los abonos se pagan desde la caja, el fondo o un medio externo, con idempotencia, y se aplican a documentos elegidos o a los que vencen primero.
  - Un abono se anula con motivo, y su anulación se revierte en la caja o en el fondo.
  - Consultas: estado de cuenta por proveedor, deuda total, antigüedad y documentos por vencer.
- **Configuración por empresa:**
  - Listas nuevas: `MOTIVO_NO_COMPRA`, `AGENCIA_ENCOMIENDA`, `TALLA`, `COLOR` y `TIPO_COMPROBANTE_COMPRA`.
  - Categorías de egreso nuevas: "Pago de encomienda" y "Pasajes para recoger mercadería", ambas GASTO. También la categoría de sistema "Pago a proveedor", COMPRA_MERCADERIA.
  - Parámetros: `WHATSAPP_PEDIDOS`, `ENCABEZADO_PEDIDO`, `PLAZO_CREDITO_PROVEEDOR` y `APROBACION_RECEPCION`.
  - Rubro nuevo ROPA, con tallas y colores semilla; MULTIRUBRO también los recibe.
- **Caja, fondo e inventario:**
  - La caja registra los pagos a proveedores y los gastos de recepción que origina compras, y sus reversiones.
  - El fondo registra salidas con el proveedor del catálogo y la referencia al pago.
  - Inventario recibe el ingreso por recepción aprobada, de forma idempotente.

## Capabilities

### New Capabilities

- `tienda/proveedores`: proveedores por empresa, plazo de crédito, contacto y lugar, e historial de costos de compra.
- `tienda/pedidos-compra`: lista de faltantes por sede, sugerencias por stock mínimo, envío del pedido como mensaje de WhatsApp, seguimiento por línea y cierre con traslado o desistimiento.
- `tienda/compras`: registro de compras con líneas, comprobante y foto, y pago al contado, a crédito o mixto.
- `tienda/recepcion-mercaderia`: envío de la encomienda, llegada, gastos de recepción, conteo del cuaderno de ingresos, comparación, visto bueno e ingreso al stock.
- `tienda/cuentas-por-pagar`: deuda con proveedores, abonos y su anulación, estado de cuenta, antigüedad y vencimientos.

### Modified Capabilities

- `tienda/caja`: nuevo requisito "Pagos y gastos registrados por compras".
- `tienda/fondo-guardado`: nuevo requisito "Salidas registradas por compras".
- `tienda/movimientos-inventario`: nuevo requisito "Ingreso por recepción de compra".

## Impact

- **Código:**
  - Módulo Maven nuevo `tienda/compras` (paquete `pe.gestion.compras`) con proveedores, pedidos, compras, recepciones, cuentas por pagar y adjuntos.
  - Inventario expone el ingreso por compra en `InventarioApi`.
  - Caja implementa un contrato nuevo para pagos y gastos de compras.
- **Contratos en `compartido.api`:**
  - `OperacionesCompraCaja`, implementado por caja: egresos y reversiones en la caja y el fondo, con proveedor y referencia.
  - `Modulos.COMPRAS`, los parámetros nuevos y las listas nuevas.
- **Bases de empresa:**
  - Migraciones de compras: proveedor, pedido y sus líneas, compra con líneas y pagos, recepción con esperado, gastos y conteo, documento por pagar, abono con aplicaciones, y adjuntos.
  - En caja y fondo: el tipo de referencia de los movimientos.
  - Las listas y categorías nuevas se agregan a las empresas existentes.
- **Base de control:** módulo `COMPRAS` en los planes PRUEBA y PRO, sus permisos, los parámetros, las listas globales, el rubro ROPA y sus semillas.
- **API:** nuevas rutas `/api/v1/proveedores/**`, `/api/v1/compras/**` (listas, pedidos, compras y recepciones) y `/api/v1/cuentas-por-pagar/**`.
- **Supuestos:**
  - El costo de la mercadería es lo pagado, con IGV si lo hubo.
  - Las fotos se guardan en la base de la empresa, hasta 5 MB cada una, en JPG, PNG, WEBP o PDF.
  - No hay saldo a favor del proveedor.
- **Fuera de alcance:**
  - Transcripción de fotos con IA (lista escrita o cuaderno).
  - Conexión de ida y vuelta con WhatsApp Business: irá en el cambio de WhatsApp/CRM.
  - Tallas y colores como variantes del catálogo, con stock por talla: irán en un cambio de catálogo de prendas.
  - Prorrateo del flete en el costo de los productos.
  - Devoluciones a proveedores y notas de crédito.
  - Crédito fiscal del IGV.
  - Reposición sugerida por ventas o rotación.
  - Avisos de vencimiento por WhatsApp o correo: irán en el cambio de notificaciones.
