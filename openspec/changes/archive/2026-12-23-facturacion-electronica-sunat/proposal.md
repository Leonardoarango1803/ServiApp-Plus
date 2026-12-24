# Proposal

## Why

En Perú casi todo negocio debe entregar comprobantes electrónicos (boletas y facturas) y reportarlos a SUNAT. Hoy las tiendas registran sus ventas en el sistema pero tienen que emitir el comprobante en otra herramienta, digitando dos veces y sin cuadrar lo vendido con lo declarado. La facturación electrónica era la última pieza de la hoja de ruta (`fundacion-saas-nucleo-tienda`), y los módulos de ventas, clientes, sedes, tributos y pagos en línea ya dejan los datos que necesita.

## What Changes

- **Proveedores de facturación (OSE/PSE).** La plataforma mantiene un catálogo de proveedores detrás de una interfaz, igual que las pasarelas de pago. El proveedor firma el XML, lo envía a SUNAT y devuelve la constancia (CDR). Incluye el proveedor `SIMULADO` para pruebas y demostraciones. Conectar un PSE real queda como un adaptador más, sin cambiar las tiendas.
- **Cuenta de facturación de la empresa.** La empresa conecta su cuenta del proveedor con credenciales cifradas, la verifica en modo `PRUEBA` y luego en `PRODUCCION`. Producción exige el RUC verificado. Configura sus series por sede y tipo de comprobante, y si emite en cada venta o a pedido.
- **Comprobantes desde la venta.** En modo `DETALLADO` o `AMBOS`, al confirmar una venta (de mostrador o de un pedido web) se emite una boleta o una factura según lo que pida el cliente. La factura exige un cliente con RUC; la boleta de más de S/ 700 exige identificar al comprador. Una empresa en el NRUS solo emite boletas. Una venta a cuenta sale como factura al crédito, con su cuota.
- **Emisión manual.** Las empresas en modo `REPORTE_DIARIO` (y cualquier empresa, para casos sueltos) emiten un comprobante con cliente, líneas e importes, sin venta detallada ni efecto en stock ni caja.
- **Importes por afectación al IGV.** Cada producto es gravado, exonerado o inafecto (gravado por defecto). Los precios incluyen IGV; el comprobante separa valor de venta, IGV y total por afectación, y su total coincide con el de la venta, descuentos, cupón y cargo de envío incluidos.
- **Envío y estados.** Cada comprobante pasa por `PENDIENTE`, `ENVIADO`, `ACEPTADO` (con o sin observaciones), `RECHAZADO` o `ANULADO`. Los que no se pudieron enviar se reintentan solos. Las boletas viajan en el resumen diario. Los rechazos y los pendientes cerca de su plazo llegan como avisos.
- **Notas de crédito.** Al anular una venta con comprobante aceptado se emite una nota de crédito por anulación. Se agrega la **devolución parcial de una venta** (líneas y cantidades, con stock y dinero de vuelta), que emite una nota de crédito por devolución.
- **Comunicación de baja.** Un comprobante aceptado con un error se da de baja dentro del plazo, con motivo: las facturas por comunicación de baja y las boletas por el resumen diario.
- **Consulta y descarga.** Lista de comprobantes con filtros, detalle con los datos de la representación impresa (hash y texto del QR), descarga del XML, la constancia y el PDF del proveedor, y el registro de ventas del mes en CSV para el contador.
- Nuevo módulo contratable `FACTURACION` con sus permisos.

## Capabilities

### New Capabilities
- `plataforma/proveedores-facturacion`: catálogo de proveedores OSE/PSE con su interfaz común, y el proveedor simulado.
- `tienda/cuenta-facturacion`: conexión, verificación y activación de la cuenta del proveedor, credenciales protegidas, series por sede y forma de emisión.
- `tienda/comprobantes-electronicos`: emisión de boletas, facturas y notas de crédito (desde la venta o manual), cálculo de importes, envío y estados, resumen diario, comunicación de baja, consulta, descarga y registro de ventas.

### Modified Capabilities
- `tienda/catalogo-productos`: se agregan la afectación al IGV de cada producto y el código SUNAT de las unidades de medida.
- `tienda/ventas`: se agrega la devolución parcial de una venta detallada.
- `tienda/notificaciones`: se agregan los avisos de la fuente `COMPROBANTE` (rechazos, pendientes cerca de su plazo y ventas por emitir).

## Impact

- **Código.** Nuevo módulo Maven `tienda/facturacion` (cuenta, series, comprobantes, envío, resumen, baja, proveedor simulado). `ventas` avisa a facturación por una interfaz de `compartido.api` al confirmar, anular o devolver una venta. Cambios en `catalogo` (afectación), `ventas` (devolución), `plataforma` (catálogo de proveedores, módulo, permisos, códigos SUNAT de unidades) y `notificaciones` (nueva fuente).
- **Base de datos.** Migración de control `V1_27` (catálogo de proveedores, módulo `FACTURACION` y sus permisos) y de empresa `V1_55` (cuenta, series, comprobantes, líneas, eventos, resúmenes, bajas, devoluciones y afectación de productos).
- **API.** Rutas nuevas bajo `/api/v1/facturacion/...` y `/api/v1/comprobantes...`; las ventas aceptan el tipo de comprobante pedido; nueva ruta de devolución de una venta.
- **Configuración.** Nueva variable `FACTURACION_CLAVE_CIFRADO` para las credenciales del proveedor. Sin dependencias nuevas.
- **Fuera de alcance.** Envío directo a SUNAT con certificado propio, guías de remisión, notas de débito, retenciones, percepciones, detracciones, ICBPER, otras monedas y la integración con un PSE real (queda un adaptador por escribir). La representación impresa la arma el frontend con los datos que da la API.
