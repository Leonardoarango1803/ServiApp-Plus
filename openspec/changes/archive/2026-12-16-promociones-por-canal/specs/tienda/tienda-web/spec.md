# Spec Delta

## ADDED Requirements

### Requirement: Precios por canal en la tienda pública
Cuando la tienda habilita los dos canales y el precio vigente de un producto difiere entre ellos, la tienda pública SHALL mostrar el precio de cada canal con su promoción. El carrito MUST calcular con el canal elegido.

#### Scenario: Más barato por WhatsApp
- **WHEN** el polo de 40.00 tiene un precio de oferta de 29.90 solo en `WHATSAPP`
- **THEN** la tienda muestra 29.90 por WhatsApp y 40.00 comprando en la página

### Requirement: Ofertas relámpago en la tienda pública
Un producto con una promoción con horario o cupo SHALL mostrar la hora de fin de la oferta. Si la tienda lo habilita, también muestra las unidades restantes del cupo. Agotado el cupo, la tienda MUST mostrar el precio normal.

#### Scenario: Cuenta regresiva
- **WHEN** una oferta rige hasta las 14:00 con 12 unidades restantes y la tienda muestra el cupo
- **THEN** el producto muestra el precio de oferta, la hora de fin 14:00 y 12 unidades restantes

### Requirement: Campañas en la tienda pública
Una campaña activa que incluye un canal de la tienda SHALL tener su página pública con su nombre, descripción, banner, productos destacados con sus precios vigentes, y las promociones vigentes. Fuera de su vigencia, la página MUST responder 404.

#### Scenario: Página de la campaña
- **WHEN** un visitante abre la campaña "DIA-MADRE-2027" el 5 de mayo
- **THEN** ve sus 12 productos destacados con los precios de la promoción "Regalos 15 %"
