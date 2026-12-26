# tienda/tributos Specification

## Purpose

Arma el calendario de declaraciones de la empresa ante SUNAT según su régimen, el último dígito de su RUC y el cronograma de la plataforma, y lleva la marca de lo que ya se presentó, para que ninguna declaración se pase de fecha.

## Requirements

### Requirement: Perfil tributario de la empresa
Un usuario con NOTIFICACIONES:GESTIONAR SHALL registrar el régimen de la empresa (NRUS, RER, RMT o GENERAL) desde un período, si es buen contribuyente y si declara planilla electrónica (PLAME). Un RUC 20 MUST NOT estar en el NRUS. Cada cambio de régimen rige desde su período y guarda el anterior en un historial.

#### Scenario: Bodega en el NRUS
- **WHEN** una empresa con RUC 10456789013 registra el régimen NRUS desde 2027-01 sin PLAME
- **THEN** el perfil queda con NRUS desde 2027-01

#### Scenario: RUC 20 en el NRUS
- **WHEN** una empresa con RUC 20123456789 intenta registrar el régimen NRUS
- **THEN** el sistema rechaza el perfil con un error de validación que indica el régimen

#### Scenario: Paso al RMT
- **WHEN** la empresa en el NRUS desde 2027-01 registra el RMT desde 2027-07
- **THEN** los períodos de enero a junio siguen con NRUS, los de julio en adelante usan RMT y el historial muestra los dos regímenes

### Requirement: Cambio de régimen con declaraciones presentadas
Un cambio de régimen MUST NOT empezar en un período anterior o igual al último período mensual con una declaración presentada.

#### Scenario: Cambio hacia atrás
- **WHEN** la empresa tiene presentada la declaración de 2027-05 e intenta registrar el RMT desde 2027-04
- **THEN** el sistema rechaza el cambio con un conflicto que indica el período 2027-05

### Requirement: Obligaciones según el régimen
El calendario SHALL incluir por cada período mensual la cuota NRUS (NRUS) o la declaración IGV-Renta (RER, RMT y GENERAL), y la PLAME si la empresa la declara. Por cada ejercicio cuyo régimen de diciembre sea RMT o GENERAL, SHALL incluir la Renta anual. El vencimiento es el del cronograma para el último dígito del RUC, o el de buenos contribuyentes si la empresa lo es.

#### Scenario: Tienda en el RMT con trabajadores
- **WHEN** una empresa con RUC 20123456789 en el RMT con PLAME consulta el período 2027-01
- **THEN** el calendario muestra IGV-Renta y PLAME con el vencimiento del dígito 9 de 2027-01

#### Scenario: Buen contribuyente
- **WHEN** la misma empresa se marca como buen contribuyente
- **THEN** sus obligaciones usan la fecha de buenos contribuyentes de cada período

#### Scenario: Renta anual
- **WHEN** la empresa está en el RMT en diciembre de 2026 y está cargado el cronograma ANUAL 2026
- **THEN** el calendario incluye la Renta anual del ejercicio 2026 con el vencimiento del dígito 9

### Requirement: Estado de cada obligación
Cada obligación SHALL estar PENDIENTE hasta su vencimiento, VENCIDA si pasó sin presentarse o PRESENTADA. Un período cerrado sin cronograma cargado SHALL mostrarse SIN_CRONOGRAMA. El calendario empieza en el primer período del perfil y se consulta por año, tipo de obligación y estado.

#### Scenario: Declaración olvidada
- **WHEN** el IGV-Renta de 2027-01 vencía el 2027-02-25 y el 2027-02-26 no está presentado
- **THEN** el calendario lo muestra VENCIDA

#### Scenario: Cronograma aún no publicado
- **WHEN** el 2027-12-02 el período 2027-11 está cerrado y la plataforma no cargó su cronograma
- **THEN** el calendario muestra las obligaciones de 2027-11 SIN_CRONOGRAMA

#### Scenario: Empresa sin perfil
- **WHEN** una empresa que no registró su régimen consulta el calendario
- **THEN** el sistema responde que falta el perfil tributario y no lista obligaciones

### Requirement: Marca de declaración presentada
Un usuario con NOTIFICACIONES:TRIBUTOS SHALL marcar una obligación como presentada con fecha no futura, número de orden opcional y nota. Si la fecha es posterior al vencimiento, la obligación queda marcada como presentada fuera de plazo. Un usuario con NOTIFICACIONES:GESTIONAR SHALL deshacer la marca con motivo.

#### Scenario: PDT presentado a tiempo
- **WHEN** se marca presentado el IGV-Renta de 2027-01 el 2027-02-20 con número de orden 750012345
- **THEN** la obligación queda PRESENTADA con esa fecha y número

#### Scenario: PLAME presentada tarde
- **WHEN** se marca presentada la PLAME de 2027-01 el 2027-03-02 y vencía el 2027-02-25
- **THEN** la obligación queda PRESENTADA fuera de plazo

#### Scenario: Marca equivocada
- **WHEN** un gestor deshace la marca del IGV-Renta de 2027-01 con motivo "Era el período anterior"
- **THEN** la obligación vuelve a su estado según la fecha y el cambio queda en el historial

### Requirement: Acceso al calendario tributario
Consultar el calendario y marcar declaraciones SHALL requerir NOTIFICACIONES:TRIBUTOS; el perfil, NOTIFICACIONES:GESTIONAR. Con el módulo NOTIFICACIONES inactivo, todo MUST rechazarse con acceso denegado.

#### Scenario: Vendedor sin permiso
- **WHEN** un usuario sin NOTIFICACIONES:TRIBUTOS consulta el calendario
- **THEN** el sistema rechaza la consulta con acceso denegado

### Requirement: Mes de inicio de un régimen acotado
El mes desde el que rige un régimen SHALL estar entre 2000-01 y 12 meses después del mes actual. Fuera de ese rango, el sistema MUST responder 400 en `desde`. Un régimen ya guardado con un inicio anterior a 2000-01 MUST calcular su calendario desde 2000-01.

#### Scenario: Régimen desde el año 0000
- **WHEN** un usuario registra el régimen RMT desde 0000-01
- **THEN** el sistema responde 400 en `desde` y el perfil no cambia

#### Scenario: Régimen desde dentro de dos años
- **WHEN** en 2027-03 un usuario registra el régimen RMT desde 2029-05
- **THEN** el sistema responde 400 en `desde`
