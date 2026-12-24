# plataforma/restauracion-empresas Specification

## Purpose

Permite que un administrador de la plataforma devuelva la base y los archivos de una empresa al estado de un respaldo, sin poner en riesgo los datos actuales si la restauración falla.

## Requirements

### Requirement: Solicitud de restauración
Solo un operador ADMIN SHALL poder restaurar un respaldo COMPLETADO de una empresa con `POST /api/v1/plataforma/empresas/{empresaId}/respaldos/{respaldoId}/restauracion`, indicando un motivo y confirmando el RUC de la empresa. La respuesta SHALL ser 202 con la restauración EN_CURSO. Una empresa MUST NOT tener dos restauraciones EN_CURSO a la vez.

#### Scenario: Restauración pedida
- **WHEN** un operador ADMIN restaura el respaldo de ayer de una empresa con motivo "Borrado accidental de productos" y su RUC
- **THEN** el sistema responde 202 con la restauración EN_CURSO, el respaldo elegido, el motivo y el operador

#### Scenario: RUC que no coincide
- **WHEN** el RUC confirmado no es el de la empresa
- **THEN** el sistema responde 400 CONFIRMACION_INVALIDA y no empieza ninguna restauración

#### Scenario: Soporte no restaura
- **WHEN** un operador SOPORTE intenta restaurar un respaldo
- **THEN** el sistema responde 403

#### Scenario: Respaldo no restaurable
- **WHEN** se intenta restaurar un respaldo FALLIDO, INVALIDO o de otra empresa
- **THEN** el sistema responde 409 RESPALDO_NO_RESTAURABLE o 404 según el caso

### Requirement: Respaldo previo a la restauración
Antes de tocar nada, la restauración SHALL tomar un respaldo del estado actual de la empresa, de tipo PREVIO_RESTAURACION. Si ese respaldo falla, la restauración MUST terminar FALLIDA sin cambiar la base de la empresa.

#### Scenario: Copia del estado actual
- **WHEN** empieza una restauración
- **THEN** la empresa tiene un respaldo PREVIO_RESTAURACION COMPLETADO tomado justo antes, que permite deshacer la restauración

### Requirement: Empresa en mantenimiento durante la restauración
Mientras una restauración está EN_CURSO, toda ruta de la empresa SHALL responder 503 `EMPRESA_EN_MANTENIMIENTO`, incluidas la tienda web pública y los webhooks de sus canales, y sus procesos programados MUST NOT ejecutarse para ella. Al terminar, con éxito o con fallo, la empresa SHALL volver a operar en el estado que tenía.

#### Scenario: Venta durante la restauración
- **WHEN** un cajero intenta registrar una venta mientras la restauración de su empresa está EN_CURSO
- **THEN** el sistema responde 503 EMPRESA_EN_MANTENIMIENTO

#### Scenario: Otras empresas no se afectan
- **WHEN** la restauración de una empresa está EN_CURSO
- **THEN** las demás empresas operan normalmente

### Requirement: Carga en una base nueva y verificación
La restauración SHALL cargar el respaldo en una base nueva de la empresa, crear su estructura en la versión de migraciones del respaldo, cargar los datos, restaurar las secuencias, migrar la base a la versión actual y comprobar que cada tabla tiene las filas que indica el respaldo. Antes de cargar, SHALL verificar la huella del respaldo. La base vigente de la empresa MUST NOT modificarse en ningún paso.

#### Scenario: Respaldo de una versión anterior
- **WHEN** se restaura un respaldo tomado con la versión de migraciones 1.47 y la versión actual es 1.48
- **THEN** la base nueva queda en la versión 1.48 con los datos del respaldo

#### Scenario: Correlativos después de restaurar
- **WHEN** termina la restauración de una empresa y se registra una venta nueva
- **THEN** la venta toma un número que no choca con ninguna venta restaurada

#### Scenario: Conteo que no coincide
- **WHEN** después de cargar una tabla tiene menos filas que las que indica el respaldo
- **THEN** la restauración termina FALLIDA y la empresa sigue en su base original

### Requirement: Cambio a la base restaurada
Si la verificación es correcta, la empresa SHALL pasar a usar la base restaurada y los archivos del respaldo reemplazar a los actuales. Las conexiones abiertas a la base anterior se cierran. La restauración queda COMPLETADA, y el historial de la empresa registra el respaldo, el motivo y el operador.

#### Scenario: Datos recuperados
- **WHEN** una empresa borró por error 50 productos y se restaura el respaldo de la noche anterior
- **THEN** al terminar la restauración la empresa vuelve a ver esos 50 productos y sus fotos

#### Scenario: Historial de la restauración
- **WHEN** termina con éxito una restauración
- **THEN** el historial de la empresa registra la restauración con el respaldo usado, el motivo y el operador

### Requirement: Conservación de la base anterior
La base y los archivos que la empresa usaba antes de la restauración SHALL conservarse durante los días del parámetro global `RESTAURACION_RETENCION_DIAS` (7 por defecto, de 1 a 30) y eliminarse después con el proceso nocturno. Mientras se conserven, la restauración SHALL indicar el nombre de la base anterior.

#### Scenario: Base anterior conservada
- **WHEN** consultan una restauración COMPLETADA hace 2 días con retención de 7
- **THEN** la restauración indica la base anterior y esa base todavía existe

#### Scenario: Base anterior eliminada
- **WHEN** el proceso nocturno corre 8 días después de la restauración
- **THEN** la base anterior y sus archivos se eliminan y la restauración lo indica

### Requirement: Fallo de la restauración
Si cualquier paso falla, la restauración SHALL terminar FALLIDA con el detalle del error, eliminar la base nueva a medio cargar y dejar a la empresa en su base y sus archivos originales, operando como antes. Un reinicio de la aplicación con una restauración EN_CURSO MUST dejarla FALLIDA y la empresa fuera de mantenimiento.

#### Scenario: Falla la carga
- **WHEN** la carga de una tabla falla a mitad de la restauración
- **THEN** la restauración queda FALLIDA, la base nueva se elimina y la empresa opera con sus datos de antes

#### Scenario: Reinicio a mitad de una restauración
- **WHEN** la aplicación se reinicia con una restauración EN_CURSO
- **THEN** al arrancar la restauración queda FALLIDA con el motivo "Interrumpida por reinicio" y la empresa sale de mantenimiento

### Requirement: Consulta de restauraciones
Los operadores ADMIN y SOPORTE SHALL poder listar las restauraciones de una empresa con `GET /api/v1/plataforma/empresas/{empresaId}/restauraciones`, con el respaldo usado, el respaldo previo, el estado (EN_CURSO, COMPLETADA, FALLIDA), las fechas, el motivo, el operador, el error y la base anterior.

#### Scenario: Seguimiento de una restauración
- **WHEN** un operador consulta las restauraciones de una empresa con una restauración EN_CURSO
- **THEN** la ve con el respaldo que se está restaurando y el respaldo previo tomado
