# plataforma/implementacion-empresas Specification

## Purpose

Acompaña la puesta en marcha de cada empresa nueva con un checklist que muestra qué tiene configurado y qué le falta para empezar a operar, para que el equipo de implementación sepa a quién ayudar y en qué.

## Requirements

### Requirement: Checklist de implementación
Cada empresa SHALL tener un checklist de implementación con estos pasos: `SEDE` (al menos una sede activa), `ALMACEN` (al menos un almacén), `PRODUCTOS` (al menos 10 productos activos), `USUARIOS` (al menos un usuario activo además del administrador inicial), `CAJA` (al menos una caja), `PRIMERA_VENTA` (una venta detallada o un reporte diario) y `CAPACITACION` (manual).

#### Scenario: Empresa recién activada
- **WHEN** un operador consulta el checklist de una empresa recién activada con INVENTARIO, ALMACENES, VENTAS y CAJA
- **THEN** ve `SEDE` completo (la sede principal), `ALMACEN` completo (el almacén por defecto) y los demás pasos pendientes, con avance de 2 de 7

### Requirement: Cálculo de los pasos automáticos
Los pasos automáticos SHALL calcularse con los datos de la base de la empresa al consultarlos. Un paso cuyo módulo la empresa no tiene contratado SHALL marcarse como no aplica y no contar en el avance.

#### Scenario: Paso automático completado
- **WHEN** la empresa registra su décimo producto activo
- **THEN** el paso `PRODUCTOS` aparece completo en la siguiente consulta del checklist

#### Scenario: Módulo no contratado
- **WHEN** una empresa no tiene contratado el módulo CAJA
- **THEN** el paso `CAJA` aparece como no aplica y el avance se calcula sobre 6 pasos

### Requirement: Pasos manuales y omitidos
Un operador SHALL poder marcar como completo el paso manual `CAPACITACION` con una nota, y SHALL poder marcar cualquier paso pendiente como omitido con motivo (por ejemplo, una empresa que no usará caja). Un paso omitido SHALL contar como resuelto en el avance y poder volver a pendiente.

#### Scenario: Capacitación realizada
- **WHEN** un operador marca `CAPACITACION` como completa con la nota "Capacitación remota de 1 hora con la dueña"
- **THEN** el paso queda completo con la nota, el operador y la fecha, y el historial de la empresa lo registra

#### Scenario: Omitir un paso
- **WHEN** un operador omite `PRIMERA_VENTA` con motivo "Solo usará inventario por ahora"
- **THEN** el paso queda omitido con el motivo y cuenta como resuelto en el avance

### Requirement: Responsable y estado de implementación
Cada empresa SHALL tener un operador responsable de su implementación, asignable por un operador ADMIN o VENTAS, y un estado de implementación `EN_CURSO` o `COMPLETA`. La implementación SHALL quedar `COMPLETA`, con su fecha, la primera vez que todos los pasos aplicables están completos u omitidos, y MUST NOT volver a `EN_CURSO` aunque luego un dato cambie.

#### Scenario: Implementación completa
- **WHEN** el último paso pendiente de una empresa se completa
- **THEN** la implementación queda COMPLETA con la fecha y el listado de empresas la muestra al 100 %

#### Scenario: Empresas sin implementar
- **WHEN** un operador filtra el listado de empresas por implementación EN_CURSO
- **THEN** recibe las empresas que aún no completan su checklist con su avance y responsable
