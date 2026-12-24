# Tasks

## 1. Base del módulo y datos compartidos

- [x] 1.1 Crear el módulo Maven `tienda/facturacion` (paquetes `datos`, `servicio`, `proveedores`, `web`), agregarlo al `pom` padre y a `app`, y `FACTURACION` a `Modulos`. Verificar que `mvn -o -q compile` pasa y que `ArquitecturaModulosTest` (Modulith) acepta el módulo nuevo.
- [x] 1.2 Migración de control `V1_27__facturacion.sql` (D7, plan de migración 1):
  - `plataforma.proveedor_facturacion` con `SIMULADO`;
  - módulo `FACTURACION`, que depende de `VENTAS`, y sus permisos `CONFIGURAR`, `EMITIR` y `CONSULTAR`;
  - parámetros `PLAZO_ENVIO_COMPROBANTES_DIAS` (3, de 1 a 7), `PLAZO_BAJA_COMPROBANTES_DIAS` (7) y `EMISION_COMPROBANTES` (`CADA_VENTA`/`A_PEDIDO`);
  - `codigoSunat` en las unidades globales.

  Verificar con `PlanesModulosTest` que el módulo aparece en el catálogo con su dependencia.
- [x] 1.3 Migraciones de empresa, en el módulo dueño de cada tabla:
  - catálogo `V1_55`: `afectacion_igv` en producto y modelo, con `GRAVADO` por defecto y un check, y `codigoSunat` en las unidades propias;
  - ventas `V1_56`: devolución y sus líneas;
  - facturación `V1_57`: cuenta, serie, comprobante, línea, cuota, evento, resumen y sus ítems, y baja.

  Actualizar `EsquemaAnterior` (`ULTIMA = "1.57"` y el borrado de V1_55 a V1_57 en `SIN_MULTI_SEDE`). Verificar con las pruebas de migración de empresas existentes, `ExportacionDatosTest` y `RestauracionTest`.
- [x] 1.4 Crear `CredencialesFacturacion` sobre `compartido.seguridad.CifradorAesGcm`, con la clave `app.facturacion.clave-cifrado` (D6): sin clave, 503 `FACTURACION_NO_CONFIGURADA`. Agregar la clave aleatoria en `PruebaIntegracion`. Verificar con una prueba que cifra, descifra y enmascara, y que sin clave responde 503.
- [x] 1.5 Agregar a `compartido.api`:
  - `rucVerificado` en `EmpresaActual.Datos`;
  - `RegimenesTributarios.vigente(LocalDate)`, implementada en notificaciones y vacía sin régimen;
  - `ComprobantesVenta` (`alConfirmar`, `alAnular`, `alDevolver`);
  - la fuente `COMPROBANTE` en `FuenteVencimientos`.

  Verificar con una prueba que el régimen vigente se resuelve por período.

## 2. Catálogo: afectación y unidades SUNAT

- [x] 2.1 Agregar `afectacionIgv` al producto (alta, edición, vista y búsqueda), con herencia del modelo a sus variantes. Verificar con pruebas en el catálogo los escenarios "Arroz exonerado" y "Productos existentes" (empresa migrada con productos queda `GRAVADO`), y que una variante generada toma la afectación de su modelo.
- [x] 2.2 Exigir y mostrar `codigoSunat` en los ítems de `UNIDAD_MEDIDA`: al crear una unidad propia, `NIU` si no se indica. Verificar el escenario "Venta por kilos" en el paso de la línea al comprobante (grupo 5) y con una prueba de listas que una unidad nueva sin código queda `NIU`.
- [x] 2.3 Documentar la afectación y el código SUNAT en la sección del catálogo del README.

## 3. Proveedores y cuenta de facturación

- [x] 3.1 Crear la interfaz `ProveedorFacturacion`, `ProveedorNoDisponible`, `RegistroProveedores` y el catálogo de control con activación por ADMIN (D5). Verificar los escenarios de "Catálogo de proveedores de facturación" (desactivado: 422 `PROVEEDOR_NO_DISPONIBLE`; los enviados se siguen consultando).
- [x] 3.2 Crear `ProveedorSimulado`: resultados por nombre del cliente, tickets diferidos un ciclo, archivos de muestra, solo `PRUEBA` y desactivado en producción. Verificar los escenarios "Rechazo simulado", "Proveedor que no responde", "Resumen a cargo de la plataforma" y "Comprobante aceptado por el proveedor".
- [x] 3.3 Crear `CuentasFacturacionServicio` y su controlador: conectar, consultar enmascarado, verificar, activar en PRUEBA y en PRODUCCION, desactivar y eliminar. Con `FACTURACION_CLAVE_CIFRADO` (503 `FACTURACION_NO_CONFIGURADA` sin ella), auditoría con `Cambios.secreto` y la columna cifrada fuera de la exportación. Verificar todos los escenarios de `tienda/cuenta-facturacion` sobre cuenta, credenciales, verificación, producción, prueba y desconexión, y que `ExportacionDatosTest` no ve la credencial.
- [x] 3.4 Crear las series por sede: código de establecimiento, formato `B…`/`F…`, unicidad, inicio del correlativo, desactivar sin borrar si tiene comprobantes. Verificar los escenarios "Serie de otra sede", "Continuar una numeración" y "Borrar una serie usada".
- [x] 3.5 Proteger las rutas con `@RequiereModulo("FACTURACION")` y los tres permisos. Verificar "Módulo inactivo" (403 `MODULO_SIN_ACCESO`; la venta se registra sin comprobante) y que `ExtremoAExtremoTest` documente las rutas nuevas en OpenAPI.

## 4. Emisión desde la venta

- [x] 4.1 Agregar a ventas el comprobante pedido (`BOLETA`/`FACTURA`/ninguno) en `Solicitud` y en `PedidoVenta`, y `compartido.api.VentasComprobante` (implementado en ventas): líneas netas con `Prorrateo`, cargo de envío como línea de servicio y pagos a cuenta (D2). Verificar con una prueba que la suma de las líneas netas es igual al total de la venta, con cupón, descuento global y envío.
- [x] 4.2 Implementar `alConfirmar` (D1, D3):
  - reglas `CLIENTE_SIN_RUC`, `COMPRADOR_REQUERIDO` y `FACTURA_NO_PERMITIDA`, que revierten la venta;
  - numeración con `FOR UPDATE` en la serie;
  - comprobante `PENDIENTE`;
  - venta por emitir si falta cuenta o serie;
  - forma `A_PEDIDO`;
  - sin efecto mientras la empresa no haya conectado nunca una cuenta.

  Ventas la llama después de guardar líneas y pagos, en `registrar` y en `registrarDePedido`. Verificar los escenarios de "Comprobante pedido en la venta", "Numeración del comprobante" (con dos hilos), "Reglas del comprobante pedido", "Venta sin facturación lista", "Venta sin comprobante a pedido" y "Bodega con el módulo sin configurar".
- [x] 4.3 Calcular los importes por afectación y tasa, guardar la tasa y la afectación en el comprobante, y aplicar la forma de pago crédito con su cuota. Verificar los escenarios "Venta con gravado y exonerado", "Cupón repartido", "Redondeo" y "Factura con parte a cuenta".
- [x] 4.4 Emitir el comprobante de una venta por emitir o con comprobante rechazado o dado de baja (`POST /api/v1/ventas/{id}/comprobante`). Verificar "Rechazo y nuevo comprobante" y que una venta con comprobante vigente responde 409.

## 5. Envío, estados y emisión manual

- [x] 5.1 Crear `EnvioComprobantes`:
  - envío por la cuenta activa al momento del envío;
  - estados e historial de eventos;
  - archivos en `AlmacenArchivos` (D10);
  - `FOR UPDATE SKIP LOCKED`;
  - espera exponencial;
  - primer intento después del commit (D4).

  Verificar "Aceptación con observaciones", "Proveedor caído" y que dos procesos a la vez no envían el mismo comprobante.
- [x] 5.2 Crear `ComprobantesProgramados` (bandera `app.facturacion.programado`): envíos, consulta de tickets y marca de fuera de plazo. Una empresa fallida no detiene a las demás. Agregar el reenvío inmediato por ruta. Verificar "Factura fuera de plazo" y el reenvío manual.
- [x] 5.3 Emisión manual (`POST /api/v1/comprobantes`), con las mismas reglas e importes y sin efectos en stock, caja, cuentas ni reportes. Verificar "Tienda en modo de reporte diario" y "Fecha futura", y que el código SUNAT de la unidad llega a la línea ("Venta por kilos").
- [x] 5.4 Crear `FuenteComprobantes` para la bandeja (D11). Verificar los escenarios de `tienda/notificaciones`: "Factura rechazada", "Facturación inactiva" y "Cajero sin facturación".

## 6. Resumen diario y comunicación de baja

- [x] 6.1 Armar el resumen diario (06:00 de Lima y a pedido) con boletas, notas de boleta y boletas dadas de baja, cuando el proveedor lo espera. Enviarlo, consultar su ticket y aplicar el resultado. Verificar "Resumen del día", "Ticket sin respuesta", "Resumen aceptado", y que un resumen rechazado deja sus boletas `PENDIENTE` con aviso.
- [x] 6.2 Implementar la comunicación de baja con motivo, plazo, rechazo con nota de crédito aceptada, facturas por ticket y boletas en el resumen. La venta queda vigente y sin comprobante. Verificar "Baja fuera de plazo" y "Boleta en vez de factura".

## 7. Notas de crédito y devolución parcial

- [x] 7.1 Implementar `alAnular`: nota de crédito por anulación con la serie de notas de su sede y referencia al comprobante. No se envía hasta que este quede aceptado, y si se rechaza, la nota queda `ANULADO`. Sin nota si el comprobante está rechazado o dado de baja. Verificar "Anulación de una venta con boleta aceptada" y "Anulación antes del envío".
- [x] 7.2 Agregar en ventas la devolución parcial (D9):
  - `POST /api/v1/ventas/{id}/devoluciones` con `VENTAS:ANULAR`;
  - validar cantidades con bloqueo de la venta;
  - ingreso de stock `DEVOLUCION_VENTA`;
  - reducir el documento por cobrar y el saldo del cliente;
  - egreso en caja;
  - estado `DEVUELTA`;
  - anular solo lo que queda;
  - aviso de reembolso en pagos en línea;
  - auditoría `VENTAS.VENTA_DEVUELTA`.

  Verificar los escenarios de "Devolución parcial de una venta" y "Reembolso de una devolución".
- [x] 7.3 Restar las devoluciones en los reportes de ventas por su fecha; una venta `DEVUELTA` sigue contando en su propia fecha. Verificar "Reporte del día de la devolución" y que `VentasTest` y `FuentesVentasTest` siguen en verde.
- [x] 7.4 Implementar `alDevolver`: nota de crédito por devolución con las líneas devueltas, sin superar el total del comprobante. Verificar "Devolución de un polo" y que una devolución sobre una venta sin comprobante no crea nota.

## 8. Consulta, descarga y registro de ventas

- [x] 8.1 Lista paginada con filtros y ventas por emitir, y detalle con historial, hash y texto del QR (D12). Respetar las sedes del usuario. Verificar "Comprobante de otra sede" y "Datos para imprimir".
- [x] 8.2 Descarga del XML, la constancia y el PDF (404 si el proveedor no los entregó). Verificar "Constancia de una factura aceptada" y que el archivo entra en un respaldo de la empresa.
- [x] 8.3 Registro de ventas del mes en CSV con `Csv` (fórmulas neutralizadas), sin comprobantes de prueba. Verificar "Registro de marzo".
- [x] 8.4 Documentar en el README la sección "## Facturación electrónica": proveedores, cuenta y modos, series, forma de emisión, estados, resumen, baja, notas de crédito, devoluciones, rutas y permisos, `FACTURACION_CLAVE_CIFRADO`, `app.facturacion.programado`, y el aviso de que el simulado no tiene validez ante SUNAT. Agregar la variable a la tabla de arranque.

## 9. Verificación final

- [x] 9.1 Correr la suite completa con `mvn -o verify` y corregir lo que falle.
- [x] 9.2 Hacer una revisión de seguridad del diff con la skill (un agente, con aprobación previa) y corregir lo que se confirme.
- [x] 9.3 Pasar `openspec validate facturacion-electronica-sunat --strict` sin errores.

## Workflow follow-up

- Archivar el cambio y sincronizar sus specs cuando el usuario lo apruebe.
