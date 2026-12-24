# plataforma/proveedores-facturacion Specification

## Purpose
Define qué proveedores de facturación electrónica (OSE o PSE) ofrece la plataforma y qué hace cada uno, para que las empresas emitan sus comprobantes por el proveedor que contraten y la plataforma pueda sumar proveedores sin cambiar las tiendas.

## Requirements
### Requirement: Catálogo de proveedores de facturación
La plataforma SHALL mantener un catálogo de proveedores de facturación electrónica. Cada proveedor tiene código, nombre, credenciales que pide, si envía él mismo el resumen diario de boletas o espera que la plataforma lo arme, y estado activo. Un operador ADMIN SHALL activarlos y desactivarlos. Un proveedor desactivado MUST NOT aceptar cuentas ni comprobantes nuevos, pero los comprobantes ya enviados con él SHALL seguir consultándose hasta su estado final.

#### Scenario: Desactivar un proveedor con comprobantes en curso
- **WHEN** el ADMIN desactiva un proveedor que tiene un comprobante `ENVIADO` sin respuesta
- **THEN** ninguna empresa puede conectar una cuenta nueva con él, y el comprobante enviado se sigue consultando hasta quedar aceptado o rechazado

#### Scenario: Empresa sin proveedor activo
- **WHEN** una empresa intenta conectar una cuenta con un proveedor desactivado
- **THEN** el sistema responde 422 `PROVEEDOR_NO_DISPONIBLE`

### Requirement: Responsabilidad del proveedor
El proveedor SHALL recibir cada comprobante con los datos del emisor, el cliente, las líneas y los importes, generar y firmar el XML, enviarlo a SUNAT y devolver el resultado: aceptado (con o sin observaciones) o rechazado con su código y mensaje, el hash del comprobante, y los archivos que entregue (XML firmado, constancia de recepción y PDF). La plataforma MUST NOT guardar ni manejar certificados digitales de las empresas.

#### Scenario: Comprobante aceptado por el proveedor
- **WHEN** el proveedor acepta una boleta enviada
- **THEN** la plataforma guarda su estado `ACEPTADO`, el hash y los archivos que el proveedor devolvió

### Requirement: Proveedor simulado
La plataforma SHALL incluir el proveedor `SIMULADO`, que se comporta como un PSE: valida las credenciales, acepta o rechaza los comprobantes, responde con un ticket a los resúmenes y las bajas, y devuelve un XML, una constancia y un PDF de prueba. Espera que la plataforma arme el resumen diario. Solo admite el modo `PRUEBA` y MUST estar desactivado en producción, salvo que un ADMIN lo active para demostraciones.

#### Scenario: Resumen a cargo de la plataforma
- **WHEN** una empresa usa el proveedor `SIMULADO`
- **THEN** sus boletas no se envían una por una: viajan en el resumen diario de su fecha

### Requirement: Resultados del proveedor simulado
El proveedor `SIMULADO` SHALL decidir el resultado por el nombre del cliente: si empieza por "RECHAZAR", rechaza con el código 2800; si empieza por "OBSERVAR", acepta con una observación; si empieza por "SIN RESPUESTA", no responde; en otro caso, acepta.

#### Scenario: Rechazo simulado
- **WHEN** se emite con el proveedor `SIMULADO` una factura para el cliente "RECHAZAR SAC"
- **THEN** el comprobante queda `RECHAZADO` con el código 2800 y el mensaje del proveedor

#### Scenario: Proveedor que no responde
- **WHEN** se emite con el proveedor `SIMULADO` una factura para el cliente "SIN RESPUESTA SAC"
- **THEN** el comprobante queda `PENDIENTE` con el intento registrado, y se reintenta después
