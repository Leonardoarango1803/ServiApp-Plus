## ADDED Requirements

### Requirement: Pedidos web limitados a las sedes del usuario
La cantidad de pedidos pendientes SHALL contar solo los pedidos de las sedes a las que el usuario tiene acceso. Abrir el detalle de un pedido, o ajustarlo, confirmarlo, renovar su reserva, cambiar su estado o cancelarlo, MUST exigir acceso a la sede del pedido. Si el usuario no lo tiene, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` sin mostrar los datos del pedido ni cambiarlo.

#### Scenario: Cantidad de pendientes de mis sedes
- **WHEN** hay 2 pedidos `PENDIENTE` en "CENTRO" y 3 en "NORTE", y un usuario que solo tiene "CENTRO" consulta la cantidad de pendientes
- **THEN** recibe 2

#### Scenario: Detalle de un pedido de otra sede
- **WHEN** ese usuario abre por su identificador un pedido de "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no muestra el nombre, el teléfono ni la dirección del cliente

#### Scenario: Cambiar un pedido de otra sede
- **WHEN** ese usuario intenta confirmar, ajustar, renovar la reserva, cambiar el estado o cancelar un pedido de "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, el pedido no cambia y su reserva de stock queda igual

#### Scenario: Usuario con todas las sedes
- **WHEN** un usuario con `CONFIGURACION:TODAS_LAS_SEDES` consulta la cantidad de pendientes
- **THEN** recibe 5
