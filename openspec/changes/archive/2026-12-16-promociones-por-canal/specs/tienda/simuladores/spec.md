# Spec Delta

## ADDED Requirements

### Requirement: Simulación por canal
La simulación de una promoción SHALL aceptar los canales de la promoción. El período base y el aumento aprendido del historial MUST usar solo las ventas de esos canales. El resultado se muestra por canal.

#### Scenario: Polo al 20 % solo por WhatsApp
- **WHEN** se simula 20 % en el polo solo en `WHATSAPP` y en el período base se vendieron 1 polo por día por WhatsApp y 3 en el mostrador
- **THEN** la simulación parte de 1 unidad por día y no cuenta las del mostrador

### Requirement: Cupo en la simulación
Si la promoción simulada tiene cupo o máximo por pedido, las unidades con promoción SHALL limitarse al cupo. El resultado MUST indicar si el cupo se agotaría y en qué día de la vigencia.

#### Scenario: Cupo agotado antes de tiempo
- **WHEN** se simula una oferta con cupo de 50 polos que estima 10 polos por día durante 7 días
- **THEN** la simulación cuenta 50 unidades con oferta y avisa que el cupo se agota el quinto día

### Requirement: Simulación de una campaña
Un usuario con SIMULADORES:SIMULAR SHALL simular una campaña completa: todas sus promociones a la vez, sobre sus productos y canales, con la regla del mayor descuento por línea. Muestra los totales de la campaña, por promoción y por canal.

#### Scenario: Campaña con dos promociones
- **WHEN** se simula una campaña con 15 % en "Regalos" y un 3x2 en "Tarjetas"
- **THEN** la simulación muestra unidades, descuento y margen de cada promoción y el total de la campaña
