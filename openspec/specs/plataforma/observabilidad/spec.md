# plataforma/observabilidad Specification

## Purpose
Permite a quienes operan la plataforma saber si cada instancia está viva y lista, cuánto trabaja y cuánto falla cada empresa, y encontrar en los logs una solicitud concreta, sin exponer esa información fuera de la red interna.

## Requirements

### Requirement: Puerto de gestión separado
Las sondas y las métricas SHALL servirse en un puerto de gestión distinto del de la API, configurable, que por defecto MUST escuchar solo en la máquina local. El puerto de la API MUST NOT exponer ninguna ruta de gestión.

#### Scenario: Sonda en el puerto de gestión
- **WHEN** se consulta la sonda de vida en el puerto de gestión desde la misma máquina
- **THEN** responde 200

#### Scenario: Gestión en el puerto de la API
- **WHEN** se consulta la ruta de métricas en el puerto de la API
- **THEN** responde 404

### Requirement: Solo sondas y métricas
El puerto de gestión SHALL exponer únicamente la sonda de vida, la sonda de disponibilidad y las métricas. Las variables de entorno, la configuración, los volcados de memoria y cualquier otra ruta de gestión MUST permanecer desactivados.

#### Scenario: Ruta de entorno
- **WHEN** se consulta la ruta de variables de entorno en el puerto de gestión
- **THEN** responde 404

### Requirement: Sondas de vida y disponibilidad
La sonda de vida SHALL responder que la instancia está viva mientras el proceso funcione. La sonda de disponibilidad SHALL responder lista solo si la base de control responde y terminó la migración inicial de las empresas. Una base de empresa caída MUST NOT hacer que la instancia deje de estar lista.

#### Scenario: Base de control caída
- **WHEN** la base de control no responde
- **THEN** la sonda de disponibilidad responde 503 y la de vida sigue respondiendo 200

#### Scenario: Una empresa con su base caída
- **WHEN** la base de una sola empresa no responde y la de control sí
- **THEN** la sonda de disponibilidad responde 200

### Requirement: Métricas en formato Prometheus
El puerto de gestión SHALL publicar las métricas del proceso, de la API y de las bases en formato Prometheus.

#### Scenario: Lectura de métricas
- **WHEN** Prometheus consulta la ruta de métricas en el puerto de gestión
- **THEN** recibe en texto Prometheus, entre otras, las solicitudes HTTP de la API y las conexiones de la base de control

### Requirement: Métricas por empresa
Las métricas SHALL incluir por empresa la cantidad de solicitudes según su resultado (éxito, error del cliente, error del servidor), su latencia y las conexiones activas y ociosas de su pool. Una empresa SHALL identificarse por su id, sin nombre ni RUC.

#### Scenario: Errores de una empresa
- **WHEN** la empresa A recibe 10 solicitudes, 2 de ellas con error 500
- **THEN** las métricas muestran para el id de A 8 solicitudes con éxito y 2 con error del servidor

### Requirement: Tope de empresas en las métricas
La cantidad de empresas distintas en las métricas MUST tener un tope configurable. Al cerrarse el pool de una empresa por inactividad, SHALL retirarse de las métricas de pool.

#### Scenario: Se alcanza el tope
- **WHEN** con un tope de 500 llega la solicitud de la empresa número 501 desde el arranque
- **THEN** sus solicitudes no agregan series nuevas a las métricas por empresa y las demás métricas siguen funcionando

### Requirement: Métricas de procesos internos
Las métricas SHALL incluir los trabajos pendientes en la cola de aprovisionamiento, los respaldos fallidos y los fallos al guardar la auditoría.

#### Scenario: Respaldo fallido
- **WHEN** falla el respaldo de una empresa
- **THEN** la métrica de respaldos fallidos aumenta en uno

### Requirement: Identificador de la solicitud
Cada respuesta de la API SHALL llevar la cabecera `X-Id-Solicitud`, y las respuestas de error SHALL incluir además el campo `idSolicitud` con el mismo valor. Un `X-Request-Id` entrante SHALL usarse solo si viene de un proxy confiable y tiene entre 8 y 64 caracteres de letras, números o guiones. Si no, SHALL generarse uno nuevo.

#### Scenario: Error con identificador
- **WHEN** una solicitud responde 404
- **THEN** la respuesta tiene la cabecera `X-Id-Solicitud` y el cuerpo del error incluye `idSolicitud` con el mismo valor

#### Scenario: Identificador de un cliente cualquiera
- **WHEN** un cliente que no es un proxy confiable envía `X-Request-Id: abc`
- **THEN** la respuesta lleva un `X-Id-Solicitud` generado y distinto de `abc`

#### Scenario: Identificador de un proxy confiable
- **WHEN** un proxy confiable envía `X-Request-Id: 7f3c2a1b-9d4e`
- **THEN** la respuesta lleva `X-Id-Solicitud: 7f3c2a1b-9d4e`

### Requirement: Logs con contexto
Cada línea de log escrita durante una solicitud SHALL incluir el identificador de la solicitud y, cuando se conocen, la empresa, el usuario y el acceso de soporte. Los logs MUST NOT incluir tokens, contraseñas ni la cabecera `Authorization`.

#### Scenario: Error registrado
- **WHEN** una operación de la empresa A hecha por el usuario U falla con un error inesperado
- **THEN** la línea del error en el log incluye el id de la solicitud, el id de A y el id de U

### Requirement: Formato de logs configurable
El formato de los logs SHALL elegirse por configuración entre texto legible y JSON estructurado. El formato por defecto MUST ser texto legible.

#### Scenario: Logs en JSON
- **WHEN** la instancia arranca con el formato JSON configurado
- **THEN** cada línea del log es un objeto JSON con la fecha, el nivel, el mensaje y los campos de contexto

### Requirement: Estado técnico de una empresa
Los operadores ADMIN y SOPORTE SHALL poder consultar el estado técnico de una empresa: estado de su base y versión de esquema, su pool, sus solicitudes y errores del servidor desde el arranque de la instancia, su último error (fecha, ruta e id de solicitud) y su último respaldo. Lo que depende de la instancia MUST indicarlo.

#### Scenario: Empresa con errores recientes
- **WHEN** un operador SOPORTE consulta el estado técnico de una empresa que tuvo un error 500
- **THEN** recibe su versión de esquema, su pool, sus contadores marcados como de esta instancia y su último error con la ruta y el id de la solicitud

#### Scenario: Operador sin permiso
- **WHEN** un operador VENTAS consulta el estado técnico de una empresa
- **THEN** responde 403

#### Scenario: Base de la empresa no disponible
- **WHEN** la base de la empresa no responde
- **THEN** el estado técnico se devuelve igual, con la base marcada como no disponible
