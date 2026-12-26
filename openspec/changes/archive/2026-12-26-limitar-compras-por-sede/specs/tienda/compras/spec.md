## ADDED Requirements

### Requirement: Compras solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver, corregir y anular solo las compras de sus sedes, y ver, agregar y quitar solo los adjuntos de documentos de sus sedes. Leer un documento de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar esa compra. Un pago MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario; una cuenta sin sede sirve a todos.

#### Scenario: Compra de otra sede
- **WHEN** un usuario de NORTE pide una compra de CENTRO y luego intenta anularla
- **THEN** recibe 404 al leerla y 403 al anularla, y la compra sigue vigente

#### Scenario: Adjunto de otra sede
- **WHEN** un usuario de NORTE descarga y luego intenta quitar la foto de una compra de CENTRO
- **THEN** recibe 404 y 403, y la foto sigue ahí

#### Scenario: Clave repetida de otra sede
- **WHEN** un usuario de NORTE registra una compra con una clave ya usada en CENTRO
- **THEN** recibe 403 sin datos de la compra de CENTRO

#### Scenario: Pago desde la cuenta de otra sede
- **WHEN** un usuario de NORTE paga una compra de NORTE con la cuenta bancaria de CENTRO
- **THEN** recibe 403, no se registra la compra y el saldo de la cuenta no cambia
