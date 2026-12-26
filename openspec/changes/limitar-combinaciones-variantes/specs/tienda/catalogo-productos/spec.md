## ADDED Requirements

### Requirement: Tope de valores por atributo
Un atributo de variante SHALL tener como máximo 100 valores, activos o inactivos. Agregar un valor a un atributo que ya tiene 100 o más MUST responder 422 `DEMASIADOS_VALORES` sin crear nada. Un atributo que ya pasa el tope SHALL conservar sus valores.

#### Scenario: Valor número 101
- **WHEN** se agrega un valor al atributo COLOR, que ya tiene 100 valores
- **THEN** el sistema responde 422 `DEMASIADOS_VALORES` y el atributo sigue con 100 valores

#### Scenario: Valor dentro del tope
- **WHEN** se agrega la talla "38" al atributo TALLA, que tiene 6 valores
- **THEN** el valor se crea como hoy

### Requirement: Tope de la generación antes de armar combinaciones
Antes de armar las combinaciones, el sistema SHALL calcular cuántas pide la solicitud, como el producto de los valores distintos elegidos en cada atributo, sin desborde. Si ese número pasa de 200 más las variantes que ya tiene el modelo, MUST responder 422 `DEMASIADAS_VARIANTES` con la cantidad de combinaciones pedidas, sin crear ninguna variante. Dentro de ese tope, la generación SHALL comportarse como hoy.

#### Scenario: Demasiadas combinaciones
- **WHEN** se generan las variantes de un modelo sin variantes con 30 tallas, 30 colores y 30 valores de un tercer atributo
- **THEN** el sistema responde 422 `DEMASIADAS_VARIANTES` con 27000 combinaciones y no crea ninguna variante

#### Scenario: Combinaciones que ya existen
- **WHEN** el modelo ya tiene 150 variantes y la solicitud pide 300 combinaciones, de las que 150 ya existen
- **THEN** se crean las 150 nuevas, como hoy

### Requirement: Tope de códigos por atributo en la generación
La generación de variantes MUST rechazar con 400 en `valores` una lista de más de 100 códigos para un atributo, antes de buscar los valores.

#### Scenario: Lista de códigos demasiado larga
- **WHEN** la solicitud trae 101 códigos para el atributo TALLA
- **THEN** el sistema responde 400 en `valores` y no crea ninguna variante
