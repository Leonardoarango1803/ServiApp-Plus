# tienda/traslados-sedes (delta)

## ADDED Requirements

### Requirement: Cantidades exactas en los traslados
Al despachar un traslado, pedir mercadería o recibirla, una cantidad con más de 3 decimales, sin contar ceros finales, MUST responder 400 `VALIDACION` con el error de su línea. El stock y el estado del traslado o de la solicitud no cambian.

#### Scenario: Despacho con cuatro decimales
- **WHEN** se despacha un traslado cuya línea 1 tiene la cantidad `2.0005`
- **THEN** recibe 400 con el error de la línea 1 en `cantidad`, y no se crea el traslado

#### Scenario: Solicitud que quedaría en cero
- **WHEN** se pide mercadería con la cantidad `0.0004`
- **THEN** recibe 400 con el error de la línea en `cantidad`, y no se crea la solicitud

#### Scenario: Recepción con cuatro decimales
- **WHEN** se recibe un traslado de 6 unidades indicando `5.9999` y un motivo de diferencia
- **THEN** recibe 400 con el error de la línea en `cantidadRecibida`, y el traslado sigue en tránsito
