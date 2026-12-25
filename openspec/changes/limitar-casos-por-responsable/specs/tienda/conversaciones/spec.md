## ADDED Requirements

### Requirement: Tickets de una conversación
El detalle de una conversación SHALL mostrar solo los tickets vinculados que el usuario puede ver.

#### Scenario: Ticket pasado a otra persona
- **WHEN** Luis creó un ticket desde su conversación, lo pasó a Carmen y vuelve a abrir la conversación
- **THEN** el detalle no muestra ese ticket

### Requirement: Minutos de espera de una conversación
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL definir desde cuántos minutos sin respuesta se destaca una conversación, entre 1 y 1440. El valor inicial es 30. La bandeja de conversaciones SHALL entregarlo a quien atiende.

#### Scenario: Valor inicial
- **WHEN** un agente consulta la bandeja de una empresa que no cambió el valor
- **THEN** la respuesta indica 30 minutos

#### Scenario: Fuera de rango
- **WHEN** se configura 0 minutos
- **THEN** el sistema responde 400 y conserva el valor anterior

## MODIFIED Requirements

### Requirement: Ficha del contacto
La ficha del contacto SHALL mostrar sus conversaciones y los tickets que el usuario puede ver, y, según los módulos activos:
- del cliente vinculado: sus últimas ventas y su saldo por cobrar;
- de su teléfono: sus pedidos web con su estado.

#### Scenario: Ficha con pedido y deuda
- **WHEN** se abre la ficha de un contacto vinculado a un cliente con saldo de 120.00 y un pedido web `PENDIENTE`
- **THEN** la ficha muestra el saldo de 120.00 y el pedido con su estado

#### Scenario: Tickets de otra persona en la ficha
- **WHEN** Luis, con solo `MESA_AYUDA:ATENDER`, abre la ficha de un contacto con un ticket suyo y otro de Carmen
- **THEN** la ficha muestra solo el ticket de Luis
