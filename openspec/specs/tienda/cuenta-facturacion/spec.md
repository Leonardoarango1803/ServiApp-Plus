# tienda/cuenta-facturacion Specification

## Purpose
Permite que la empresa conecte su cuenta de un proveedor de facturación electrónica sin exponer sus credenciales, y configure sus series y la forma de emitir, para que sus ventas salgan con comprobante.

## Requirements
### Requirement: Módulo de facturación
La facturación electrónica SHALL ser el módulo contratable `FACTURACION`, que depende de `VENTAS`. Sus permisos son `FACTURACION:CONFIGURAR` (cuenta, series y forma de emisión), `FACTURACION:EMITIR` (emisión manual, notas de crédito, bajas y reenvíos) y `FACTURACION:CONSULTAR` (listas, detalle, descargas y registro de ventas). Con el módulo inactivo, las ventas se registran sin comprobante y las rutas de facturación responden 403.

#### Scenario: Módulo inactivo
- **WHEN** una empresa sin el módulo `FACTURACION` confirma una venta
- **THEN** la venta se registra sin comprobante y la ruta de comprobantes responde 403 `MODULO_SIN_ACCESO`

### Requirement: Conexión de la cuenta del proveedor
Un usuario con `FACTURACION:CONFIGURAR` SHALL conectar una cuenta de un proveedor activo, en modo `PRUEBA` o `PRODUCCION`, con las credenciales que pide el proveedor. La empresa MUST tener a lo sumo una cuenta activa por modo. La cuenta queda inactiva hasta verificarla.

#### Scenario: Conectar una cuenta de prueba
- **WHEN** se conecta el proveedor `SIMULADO` en modo `PRUEBA` con su usuario y su clave
- **THEN** la cuenta queda conectada e inactiva hasta verificarla

### Requirement: Credenciales protegidas
Las credenciales de la cuenta SHALL guardarse cifradas y MUST NOT devolverse en ninguna respuesta, log, auditoría ni exportación. Las consultas solo muestran los últimos 4 caracteres de cada credencial. Reemplazar una credencial MUST exigir el valor completo. Sin la clave de cifrado de la plataforma, la facturación responde 503 `FACTURACION_NO_CONFIGURADA`.

#### Scenario: Consulta de la cuenta
- **WHEN** se consulta una cuenta conectada con la clave "pse_test_9f8e7d61"
- **THEN** la respuesta muestra solo "••••7d61"

### Requirement: Verificación de la cuenta
Antes de activar una cuenta, el sistema SHALL verificar sus credenciales con el proveedor; si fallan, MUST responder 422 `CREDENCIALES_INVALIDAS` con el mensaje del proveedor y la cuenta sigue inactiva.

#### Scenario: Credenciales rechazadas
- **WHEN** se intenta activar una cuenta cuyas credenciales el proveedor rechaza
- **THEN** el sistema responde 422 `CREDENCIALES_INVALIDAS` y la cuenta sigue inactiva

### Requirement: Activación en producción
Activar una cuenta de modo `PRODUCCION` MUST exigir una verificación exitosa en `PRUEBA` con el mismo proveedor (422 `PRUEBA_PENDIENTE`) y el RUC de la empresa verificado (422 `RUC_NO_VERIFICADO`).

#### Scenario: Producción con RUC sin verificar
- **WHEN** una empresa registrada con su RUC sin verificar intenta activar su cuenta de producción
- **THEN** el sistema responde 422 `RUC_NO_VERIFICADO` y la cuenta sigue inactiva

### Requirement: Comprobantes de prueba
Se emite con la cuenta activa de producción o, si no hay, con la de prueba. Los comprobantes emitidos con una cuenta de prueba SHALL quedar marcados como de prueba y MUST NOT tener validez ante SUNAT.

#### Scenario: Emisión en modo de prueba
- **WHEN** la única cuenta activa de la empresa es de modo `PRUEBA`
- **THEN** sus comprobantes se emiten marcados como de prueba

### Requirement: Desconexión de la cuenta
Un usuario con `FACTURACION:CONFIGURAR` SHALL desactivar o eliminar la cuenta. Desactivarla MUST impedir emisiones nuevas con ella y conservar el envío de lo pendiente. Eliminarla MUST borrar las credenciales y está prohibido mientras haya comprobantes, resúmenes o bajas sin estado final (409 `COMPROBANTES_EN_CURSO`).

#### Scenario: Eliminar con comprobantes pendientes
- **WHEN** se elimina una cuenta que tiene una factura `PENDIENTE`
- **THEN** el sistema responde 409 `COMPROBANTES_EN_CURSO`

### Requirement: Series por sede
Un usuario con `FACTURACION:CONFIGURAR` SHALL definir para cada sede su código de establecimiento SUNAT (cuatro dígitos, `0000` para el domicilio fiscal) y una serie activa por tipo: boleta y nota de crédito de boleta (`B` y tres caracteres), factura y nota de crédito de factura (`F` y tres caracteres). Una serie MUST ser única en la empresa (409 `SERIE_DUPLICADA`).

#### Scenario: Serie de otra sede
- **WHEN** se intenta crear la serie B001 para la sede Norte y B001 ya es de la sede Centro
- **THEN** el sistema responde 409 `SERIE_DUPLICADA`

### Requirement: Correlativo de una serie
El correlativo de una serie SHALL empezar en 1 o en el número que se indique al crearla, para continuar una numeración anterior. Una serie con comprobantes MUST NOT borrarse ni cambiar de tipo o sede; solo desactivarse.

#### Scenario: Continuar una numeración
- **WHEN** se crea la serie F001 para la sede Centro empezando en 1532
- **THEN** la primera factura de la sede sale como F001-1532

#### Scenario: Borrar una serie usada
- **WHEN** se intenta borrar la serie B001, que ya tiene boletas
- **THEN** el sistema responde 409 `SERIE_EN_USO`; la serie solo puede desactivarse

### Requirement: Forma de emisión
Cada empresa (o sede) SHALL elegir en el parámetro `EMISION_COMPROBANTES` si emite un comprobante por cada venta (`CADA_VENTA`, por defecto) o solo cuando se pide (`A_PEDIDO`). En `A_PEDIDO` la venta puede pedir su comprobante al confirmarse o después, dentro del plazo de envío.

#### Scenario: Venta sin comprobante a pedido
- **WHEN** una sede en `A_PEDIDO` confirma una venta sin pedir comprobante
- **THEN** la venta se registra sin comprobante y puede pedirlo después desde su detalle
