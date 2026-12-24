# Spec Delta

## Purpose

Permite que una empresa se registre en la plataforma y reciba automáticamente su propia base de datos, lista para usar según su plan y rubro, y gobierna el ciclo de vida de la empresa durante la prueba y la suscripción.

## ADDED Requirements

### Requirement: Registro de empresa
El sistema SHALL permitir registrar una empresa con razón social, RUC, tipo de contribuyente (RUC 10 persona natural o RUC 20 persona jurídica), rubro, datos de contacto y el usuario administrador inicial. El RUC MUST tener 11 dígitos, empezar en 10 o 20 y ser único en la plataforma.

#### Scenario: Registro válido
- **WHEN** se envía un registro con RUC 20123456789, rubro "ferretería" y un correo de administrador válido
- **THEN** el sistema crea la empresa en estado PENDIENTE y devuelve su identificador

#### Scenario: RUC duplicado
- **WHEN** se envía un registro con un RUC que ya pertenece a otra empresa
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC con formato inválido
- **WHEN** se envía un RUC de 10 dígitos o que empieza en 15
- **THEN** el sistema rechaza el registro con un error de validación que indica el campo RUC

### Requirement: Plan de prueba
Toda empresa registrada sin plan pagado SHALL recibir el plan de prueba configurado en la plataforma, con una fecha de vencimiento calculada a partir de la duración del plan de prueba.

#### Scenario: Asignación de prueba
- **WHEN** se registra una empresa y la duración de prueba configurada es 30 días
- **THEN** la empresa queda con el plan de prueba y vencimiento 30 días después de la fecha de activación

### Requirement: Creación automática de la base de datos de la empresa
Al registrarse una empresa, el sistema SHALL crear una base de datos exclusiva para ella, aplicar todas las migraciones vigentes y cargar los datos semilla de su rubro y plan, sin intervención manual. La empresa SHALL pasar a ACTIVA solo cuando todo lo anterior terminó con éxito.

#### Scenario: Aprovisionamiento exitoso
- **WHEN** termina el aprovisionamiento de una empresa recién registrada
- **THEN** existe una base de datos solo para esa empresa con el esquema en la última versión, los parámetros semilla de su rubro, los módulos de su plan y el usuario administrador, y la empresa queda ACTIVA

#### Scenario: Falla durante el aprovisionamiento
- **WHEN** una migración falla al aprovisionar una empresa
- **THEN** la empresa queda en estado ERROR_APROVISIONAMIENTO, el error queda registrado y el aprovisionamiento puede reintentarse sin duplicar datos

### Requirement: Cola de aprovisionamiento con prioridad
Los aprovisionamientos SHALL procesarse en una cola asíncrona donde las empresas con plan pagado o marcadas como prioritarias se atienden antes que las de prueba, y el estado del aprovisionamiento SHALL ser consultable.

#### Scenario: Prioridad de plan pagado
- **WHEN** hay en cola una empresa de prueba registrada antes que una empresa con plan pagado
- **THEN** el sistema aprovisiona primero la empresa con plan pagado

#### Scenario: Consulta de estado
- **WHEN** el administrador consulta el estado de su registro mientras está en cola
- **THEN** el sistema responde PENDIENTE junto con la fecha de registro

### Requirement: Ciclo de vida de la empresa
El sistema SHALL manejar los estados PENDIENTE, ACTIVA, SUSPENDIDA, VENCIDA y ERROR_APROVISIONAMIENTO. Solo las empresas ACTIVA SHALL poder operar; una empresa VENCIDA o SUSPENDIDA MUST conservar sus datos y poder consultarlos en modo solo lectura.

#### Scenario: Vencimiento de prueba
- **WHEN** llega la fecha de vencimiento de la prueba y la empresa no contrató un plan
- **THEN** la empresa pasa a VENCIDA y cualquier operación de escritura devuelve un error que indica que la suscripción venció

#### Scenario: Reactivación
- **WHEN** un operador de la plataforma asigna un plan pagado a una empresa VENCIDA
- **THEN** la empresa vuelve a ACTIVA sin pérdida de datos

### Requirement: Aislamiento de datos entre empresas
Los datos de una empresa MUST ser accesibles solo con credenciales que tengan acceso a esa empresa; ninguna operación SHALL leer o escribir datos de otra empresa.

#### Scenario: Intento de acceso cruzado
- **WHEN** un usuario autenticado en la empresa A solicita un producto usando el identificador de un producto de la empresa B
- **THEN** el sistema responde que el recurso no existe y no revela datos de la empresa B
