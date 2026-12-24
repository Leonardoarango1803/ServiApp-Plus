# Spec Delta

## Purpose

Centraliza los datos reutilizables y configurables del sistema (valores únicos y listas de valores) para que cada módulo los consulte en un solo lugar, con valores globales de la plataforma que cada empresa o sede puede personalizar.

## ADDED Requirements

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
La plataforma SHALL poder marcar parámetros globales como no sobrescribibles; una empresa MUST NOT poder definir su propio valor para ellos.

#### Scenario: Intento de sobrescribir UIT
- **WHEN** una empresa intenta definir su propio valor del parámetro protegido UIT
- **THEN** el sistema rechaza el cambio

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
