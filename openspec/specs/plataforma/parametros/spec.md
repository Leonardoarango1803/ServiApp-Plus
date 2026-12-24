# plataforma/parametros Specification

## Purpose
Centraliza los datos reutilizables y configurables del sistema (valores únicos y listas de valores) para que cada módulo los consulte en un solo lugar, con valores globales de la plataforma que cada empresa o sede puede personalizar.

## Requirements

### Requirement: Parámetros de valor único
El sistema SHALL manejar parámetros identificados por un código único, con tipo de dato (texto, número, decimal, booleano, fecha, JSON), valor y descripción, y MUST validar el valor contra su tipo.

#### Scenario: Valor con tipo incorrecto
- **WHEN** se intenta guardar "abc" en el parámetro TASA_IGV de tipo decimal
- **THEN** el sistema rechaza el cambio con un error de validación

### Requirement: Herencia de parámetros
Un parámetro SHALL poder definirse a nivel global (plataforma), empresa o sede. La consulta de un parámetro MUST devolver el valor del nivel más específico disponible: sede, luego empresa, luego global.

#### Scenario: Valor sobrescrito por la empresa
- **WHEN** la plataforma define MONEDA=PEN y la empresa define MONEDA=USD
- **THEN** la consulta de MONEDA en esa empresa devuelve USD

#### Scenario: Sin valor propio
- **WHEN** una empresa no define TASA_IGV y el valor global es 0.18
- **THEN** la consulta de TASA_IGV en esa empresa devuelve 0.18

### Requirement: Parámetros protegidos
La plataforma SHALL poder marcar parámetros globales como no sobrescribibles; una empresa MUST NOT poder definir su propio valor para ellos. Si una empresa o una sede ya tenía un valor propio de un parámetro que pasa a protegido, el sistema MUST usar el valor global y no el propio.

#### Scenario: Intento de sobrescribir UIT
- **WHEN** una empresa intenta definir su propio valor del parámetro protegido UIT
- **THEN** el sistema rechaza el cambio

#### Scenario: Valor propio anterior a la protección
- **WHEN** una empresa había fijado `TIENDA_WEB_CONSULTAS_MINUTO` en 100000 y el parámetro pasa a protegido con valor global 120
- **THEN** la tienda web de esa empresa aplica 120 consultas por minuto

### Requirement: Listas de valores
El sistema SHALL manejar listas de valores reutilizables (por ejemplo MEDIO_PAGO, UNIDAD_MEDIDA, TIPO_DOCUMENTO, CATEGORIA_GASTO), cada elemento con código, nombre, orden, estado activo y atributos adicionales opcionales. Las empresas SHALL poder agregar elementos propios y desactivar elementos globales para su uso.

#### Scenario: Medio de pago propio
- **WHEN** una empresa agrega "Plin" a la lista MEDIO_PAGO
- **THEN** la lista de medios de pago de esa empresa incluye los globales activos más "Plin", y otras empresas no lo ven

#### Scenario: Elemento en uso
- **WHEN** se intenta eliminar un elemento de lista usado por registros existentes
- **THEN** el sistema impide la eliminación y permite solo desactivarlo

### Requirement: Datos semilla por rubro
Al aprovisionar una empresa, el sistema SHALL cargar los parámetros y listas de valores predeterminados de su rubro.

#### Scenario: Rubro ferretería
- **WHEN** se aprovisiona una empresa del rubro ferretería
- **THEN** su lista UNIDAD_MEDIDA incluye las unidades definidas para ese rubro (por ejemplo metro, kilo, unidad, caja)

### Requirement: Historial de cambios de parámetros
Cada cambio de valor de un parámetro SHALL registrar el valor anterior, el nuevo, el usuario y la fecha.

#### Scenario: Consulta de historial
- **WHEN** se cambia TASA_IGV de 0.18 a 0.16 y luego se consulta su historial
- **THEN** el historial muestra ambos valores con usuario y fecha del cambio

### Requirement: Límites de abuso de la plataforma protegidos
Los límites públicos de la tienda web y del chat web, el límite de imágenes por minuto y `CAPTCHA_OBLIGATORIO` SHALL ser parámetros globales protegidos. Solo un operador ADMIN SHALL poder cambiarlos, y su valor MUST aplicarse a todas las empresas por igual.

#### Scenario: Empresa intenta levantar el límite de seguimientos
- **WHEN** el administrador de una empresa intenta fijar `TIENDA_WEB_SEGUIMIENTO_HORA` en 10000
- **THEN** el sistema responde 422 `PARAMETRO_PROTEGIDO` y el límite sigue en el valor global

#### Scenario: Empresa intenta apagar el captcha
- **WHEN** el administrador de una empresa intenta fijar `CAPTCHA_OBLIGATORIO` en falso
- **THEN** el sistema responde 422 `PARAMETRO_PROTEGIDO`

#### Scenario: Empresa intenta crear un límite del chat
- **WHEN** el administrador de una empresa intenta crear un parámetro propio con el código `TIENDA_WEB_CHAT_MENSAJES_MINUTO`
- **THEN** el sistema responde conflicto porque el parámetro ya existe como global

### Requirement: Parámetros de sede limitados a las sedes del usuario
Consultar un parámetro indicando una sede MUST exigir que el usuario tenga acceso a esa sede, y responder 403 `SEDE_NO_PERMITIDA` si no lo tiene. El historial de un parámetro SHALL mostrar los cambios globales, los de la empresa y solo los de las sedes a las que el usuario tiene acceso.

#### Scenario: Consulta de una sede ajena
- **WHEN** un usuario con acceso solo a la sede CENTRO consulta un parámetro con el `sedeId` de la sede NORTE
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Historial con cambios de varias sedes
- **WHEN** un parámetro tiene cambios de empresa, de la sede CENTRO y de la sede NORTE, y lo consulta un usuario con acceso solo a CENTRO
- **THEN** el historial muestra los cambios de empresa y de CENTRO, y no los de NORTE

#### Scenario: Usuario con acceso a todas las sedes
- **WHEN** el administrador de la empresa consulta el mismo historial
- **THEN** el historial muestra todos los cambios

### Requirement: Valores decimales acotados
El valor de un parámetro de tipo decimal SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres. Un valor fuera del límite MUST rechazarse con un error de validación en el campo `valor`, en los parámetros de empresa, de sede y globales. Un valor guardado antes de este cambio que exceda el límite MUST fallar al leerlo sin calcular con él.

#### Scenario: Exponente enorme en un parámetro decimal
- **WHEN** un administrador guarda `1E-999999999` en un parámetro de tipo decimal
- **THEN** el sistema responde 400 `VALIDACION` en el campo `valor` y no cambia el parámetro

#### Scenario: Valor decimal normal
- **WHEN** un administrador guarda `0.18` en un parámetro de tipo decimal
- **THEN** el sistema guarda el valor y lo usa como hasta ahora
