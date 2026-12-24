# Spec Delta

## ADDED Requirements

### Requirement: Avisos de comprobantes electrónicos
Además de las fuentes de vencimientos, con el módulo `FACTURACION` activo el sistema SHALL reunir avisos de la fuente `COMPROBANTE`: comprobantes rechazados, comprobantes sin aceptar a los que les queda un día o menos del plazo de envío o que ya lo pasaron, resúmenes diarios rechazados y ventas por emitir. Cada aviso lleva el comprobante o la venta, el cliente, el monto y el vencimiento del plazo de envío.

#### Scenario: Factura rechazada
- **WHEN** la factura F001-121 de 500.00 al cliente "Ferretería Sur SAC" queda rechazada
- **THEN** la bandeja muestra un aviso COMPROBANTE de esa factura, de 500.00, con ese cliente y el vencimiento de su plazo de envío

#### Scenario: Facturación inactiva
- **WHEN** el módulo `FACTURACION` está inactivo en la empresa
- **THEN** la bandeja no muestra avisos COMPROBANTE

### Requirement: Quién ve los avisos de comprobantes
Los avisos `COMPROBANTE` SHALL verse solo con `FACTURACION:EMITIR`, además de `NOTIFICACIONES:VER`, y respetan las sedes del usuario como los demás avisos por sede.

#### Scenario: Cajero sin facturación
- **WHEN** un cajero con NOTIFICACIONES:VER y sin FACTURACION:EMITIR abre su bandeja
- **THEN** no ve los avisos COMPROBANTE
