# plataforma/respaldos-empresas Specification

## Purpose

Guarda copias periódicas, consistentes y cifradas de la base de datos y los archivos de cada empresa, para poder recuperarla ante errores, borrados o migraciones fallidas sin depender solo de la infraestructura.

## Requirements

### Requirement: Respaldo automático nocturno
Un proceso nocturno SHALL respaldar una vez al día la base de cada empresa ACTIVA, VENCIDA o SUSPENDIDA. Las empresas PENDIENTE, ERROR_APROVISIONAMIENTO, DADA_DE_BAJA y ELIMINADA MUST NOT respaldarse. Una empresa que ya tiene un respaldo automático COMPLETADO ese día MUST NOT respaldarse de nuevo, y el fallo de una empresa MUST NOT impedir el respaldo de las demás.

#### Scenario: Respaldo de una empresa activa
- **WHEN** el proceso nocturno corre y la empresa ACTIVA "Bodega Rosa" no tiene respaldo del día
- **THEN** se crea un respaldo AUTOMATICO de la empresa que termina COMPLETADO

#### Scenario: Empresa dada de baja sin respaldo
- **WHEN** el proceso nocturno corre y una empresa está DADA_DE_BAJA
- **THEN** no se crea ningún respaldo para esa empresa

#### Scenario: Un fallo no detiene a las demás
- **WHEN** el respaldo de una empresa falla porque su base no responde
- **THEN** ese respaldo queda FALLIDO con el detalle del error y las demás empresas se respaldan igual

#### Scenario: Proceso repetido el mismo día
- **WHEN** el proceso nocturno se ejecuta dos veces el mismo día
- **THEN** cada empresa tiene un solo respaldo automático COMPLETADO de ese día

### Requirement: Respaldo manual
Un operador ADMIN o SOPORTE SHALL poder pedir un respaldo manual de una empresa con un motivo, con `POST /api/v1/plataforma/empresas/{empresaId}/respaldos`, que responde 202 con el respaldo EN_CURSO. Si la empresa ya tiene un respaldo EN_CURSO, el sistema MUST responder 409 `RESPALDO_EN_CURSO`. El motivo MUST ser obligatorio.

#### Scenario: Soporte pide un respaldo antes de un ajuste
- **WHEN** un operador SOPORTE pide un respaldo de una empresa ACTIVA con motivo "Antes de corregir stock"
- **THEN** el sistema responde 202 con un respaldo MANUAL EN_CURSO que luego termina COMPLETADO con ese motivo y ese operador

#### Scenario: Respaldo ya en curso
- **WHEN** se pide un respaldo manual de una empresa que tiene otro EN_CURSO
- **THEN** el sistema responde 409 RESPALDO_EN_CURSO

#### Scenario: Sin motivo
- **WHEN** se pide un respaldo manual sin motivo
- **THEN** el sistema responde 400

### Requirement: Contenido consistente del respaldo
El respaldo SHALL contener todas las filas de todas las tablas de la base de la empresa tal como estaban en un mismo instante, los valores de sus secuencias, la versión de migraciones de la base y los archivos guardados de la empresa. Las escrituras que la empresa haga mientras corre el respaldo MUST NOT quedar a medias en él. El respaldo SHALL registrar la cantidad de filas por tabla, la cantidad de archivos y su tamaño.

#### Scenario: Venta durante el respaldo
- **WHEN** la empresa registra una venta con su detalle mientras se está tomando su respaldo
- **THEN** el respaldo contiene la venta con todo su detalle o no contiene ni la venta ni su detalle

#### Scenario: Detalle del respaldo
- **WHEN** termina el respaldo de una empresa con 120 productos y 3 fotos de productos
- **THEN** el respaldo indica la versión de migraciones de la base, 120 filas en la tabla de productos, 3 archivos y el tamaño total

### Requirement: Cifrado e integridad del respaldo
Todo respaldo SHALL guardarse cifrado con una clave de la plataforma que nunca se guarda junto a él, y con una huella SHA-256 de su contenido. Al terminar, el sistema SHALL leerlo de nuevo, descifrarlo y comprobar la huella; si no coincide, el respaldo MUST quedar FALLIDO. El respaldo MUST indicar con qué clave se cifró, para poder rotar la clave sin perder los respaldos anteriores.

#### Scenario: Archivo ilegible sin la clave
- **WHEN** alguien abre el archivo de un respaldo sin la clave de la plataforma
- **THEN** no puede leer ninguna fila ni ningún archivo de la empresa

#### Scenario: Respaldo alterado
- **WHEN** el archivo de un respaldo COMPLETADO se modifica en disco y luego se usa para restaurar
- **THEN** la verificación de la huella falla, la restauración no empieza y el respaldo queda INVALIDO

#### Scenario: Rotación de la clave
- **WHEN** la plataforma cambia su clave de respaldos y conserva la anterior como clave antigua
- **THEN** los respaldos nuevos usan la clave nueva y los anteriores se siguen pudiendo restaurar

### Requirement: Retención de respaldos
Los respaldos automáticos COMPLETADOS SHALL conservarse durante los días del parámetro global `RESPALDOS_RETENCION_DIAS` (14 por defecto, de 3 a 365) y eliminarse después. El último respaldo COMPLETADO de una empresa MUST NOT eliminarse por retención. Los respaldos manuales y los tomados antes de una restauración MUST NOT vencer solos. Los respaldos FALLIDOS SHALL eliminarse a los 7 días.

#### Scenario: Respaldo automático antiguo
- **WHEN** el proceso nocturno corre y una empresa tiene respaldos automáticos de hace 20 días con retención de 14
- **THEN** esos respaldos y sus archivos se eliminan

#### Scenario: Último respaldo de una empresa vencida
- **WHEN** el único respaldo COMPLETADO de una empresa tiene 30 días
- **THEN** ese respaldo se conserva

#### Scenario: Respaldo manual antiguo
- **WHEN** un respaldo manual tiene 60 días
- **THEN** el respaldo se conserva

### Requirement: Eliminación de un respaldo
Un operador ADMIN SHALL poder eliminar un respaldo con `DELETE /api/v1/plataforma/empresas/{empresaId}/respaldos/{respaldoId}`, salvo el último respaldo COMPLETADO de la empresa y los que están EN_CURSO o en uso por una restauración, que MUST responder 409 `RESPALDO_EN_USO`. La eliminación SHALL quedar en el historial de la empresa.

#### Scenario: Eliminar un respaldo manual
- **WHEN** un operador ADMIN elimina un respaldo manual que no es el último
- **THEN** el respaldo y su archivo se eliminan y el historial de la empresa registra la eliminación con el operador

#### Scenario: Último respaldo
- **WHEN** un operador ADMIN intenta eliminar el único respaldo COMPLETADO de una empresa
- **THEN** el sistema responde 409 RESPALDO_EN_USO

### Requirement: Consulta de respaldos
Los operadores ADMIN y SOPORTE SHALL poder listar los respaldos de una empresa con `GET /api/v1/plataforma/empresas/{empresaId}/respaldos`, del más reciente al más antiguo, con tipo (AUTOMATICO, MANUAL, PREVIO_RESTAURACION), estado (EN_CURSO, COMPLETADO, FALLIDO, INVALIDO), fechas, versión de migraciones, tamaño, filas, archivos, motivo, operador y error. La ficha de la empresa SHALL mostrar su último respaldo COMPLETADO.

#### Scenario: Listado de respaldos
- **WHEN** un operador SOPORTE consulta los respaldos de una empresa con 3 respaldos
- **THEN** recibe los 3 ordenados del más reciente al más antiguo con su tipo, estado y tamaño

#### Scenario: Ventas no ve respaldos
- **WHEN** un operador VENTAS consulta los respaldos de una empresa
- **THEN** el sistema responde 403

### Requirement: Fallos de respaldo visibles para la plataforma
El sistema SHALL listar con `GET /api/v1/plataforma/respaldos-fallidos` las empresas respaldables cuyo último intento falló o que llevan más de 48 horas sin un respaldo COMPLETADO, con la causa y la fecha del último respaldo correcto, para operadores ADMIN y SOPORTE.

#### Scenario: Empresa sin respaldo reciente
- **WHEN** una empresa ACTIVA tiene su último respaldo COMPLETADO de hace 3 días y los siguientes fallaron
- **THEN** aparece en los respaldos fallidos con el error del último intento y la fecha de hace 3 días

#### Scenario: Todo en orden
- **WHEN** todas las empresas respaldables tienen un respaldo COMPLETADO del día
- **THEN** la lista de respaldos fallidos está vacía
