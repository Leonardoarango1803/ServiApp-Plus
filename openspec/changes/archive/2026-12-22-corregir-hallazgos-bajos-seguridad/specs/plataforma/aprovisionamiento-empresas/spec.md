## MODIFIED Requirements

### Requirement: Registro de empresa
El sistema SHALL permitir registrar una empresa con razón social, RUC, tipo de contribuyente (RUC 10 persona natural o RUC 20 persona jurídica), rubro, datos de contacto y el usuario administrador inicial. El RUC MUST tener 11 dígitos, empezar en 10 o 20 y no pertenecer a otra empresa con el RUC verificado que no esté ELIMINADA.

#### Scenario: Registro válido
- **WHEN** se envía un registro con RUC 20123456789, rubro "ferretería" y un correo de administrador válido
- **THEN** el sistema crea la empresa en estado PENDIENTE y devuelve su identificador y un token para consultar el estado del registro

#### Scenario: RUC duplicado
- **WHEN** se envía un registro con un RUC que ya pertenece a otra empresa con el RUC verificado
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC registrado por otro sin verificar
- **WHEN** se envía un registro público con un RUC que solo tiene otra empresa registrada desde el formulario público y todavía sin verificar
- **THEN** el sistema acepta el registro y crea la empresa con el RUC sin verificar

#### Scenario: RUC de una empresa dada de baja
- **WHEN** se envía un registro con el RUC verificado de una empresa DADA_DE_BAJA que todavía está en su plazo de retiro
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC con formato inválido
- **WHEN** se envía un RUC de 10 dígitos o que empieza en 15
- **THEN** el sistema rechaza el registro con un error de validación que indica el campo RUC

### Requirement: Cola de aprovisionamiento con prioridad
Los aprovisionamientos SHALL procesarse en una cola asíncrona donde las empresas con plan pagado o marcadas como prioritarias se atienden antes que las de prueba, y el estado del aprovisionamiento SHALL ser consultable.

#### Scenario: Prioridad de plan pagado
- **WHEN** hay en cola una empresa de prueba registrada antes que una empresa con plan pagado
- **THEN** el sistema aprovisiona primero la empresa con plan pagado

#### Scenario: Consulta de estado
- **WHEN** el administrador consulta el estado de su registro con su token mientras está en cola
- **THEN** el sistema responde EN_PROCESO junto con la fecha de registro

## ADDED Requirements

### Requirement: RUC verificado
Una empresa registrada desde el formulario público SHALL quedar con el RUC sin verificar. Una empresa registrada por un operador SHALL quedar con el RUC verificado. Entre las empresas que no están ELIMINADA, MUST existir a lo sumo una con un mismo RUC verificado.

#### Scenario: Registro desde la plataforma
- **WHEN** un operador VENTAS registra una empresa con un RUC que nadie tiene verificado
- **THEN** la empresa queda con el RUC verificado

#### Scenario: Empresas registradas antes del cambio
- **WHEN** se aplica la migración del cambio sobre empresas que ya existían
- **THEN** todas quedan con el RUC verificado

### Requirement: Verificación del RUC por un operador
Un operador ADMIN o VENTAS SHALL poder marcar como verificado el RUC de una empresa. Si otra empresa que no está ELIMINADA ya tiene ese RUC verificado, el sistema MUST responder 409 `RUC_VERIFICADO_EN_OTRA` y no cambiar nada. Un operador SOPORTE MUST recibir 403.

#### Scenario: Verificar al dueño legítimo
- **WHEN** dos empresas sin verificar tienen el RUC 20123456789 y un operador VENTAS verifica el RUC de una de ellas
- **THEN** esa empresa queda con el RUC verificado y un nuevo registro con ese RUC responde conflicto

#### Scenario: RUC ya verificado en otra empresa
- **WHEN** un operador ADMIN intenta verificar el RUC de una empresa cuyo RUC ya está verificado en otra empresa ACTIVA
- **THEN** el sistema responde 409 `RUC_VERIFICADO_EN_OTRA`

#### Scenario: Soporte intenta verificar
- **WHEN** un operador SOPORTE intenta verificar el RUC de una empresa
- **THEN** el sistema responde 403

### Requirement: RUC repetidos para revisión
La plataforma SHALL listar a los operadores los RUC que comparten dos o más empresas que no están ELIMINADA, con cada empresa, su razón social, su estado, su fecha de registro y si su RUC está verificado.

#### Scenario: Dos registros del mismo RUC
- **WHEN** dos empresas sin verificar se registraron con el RUC 20123456789 y un operador consulta los RUC repetidos
- **THEN** la lista incluye ese RUC con las dos empresas y ambas sin verificar

### Requirement: Token de consulta del estado del registro
El registro público SHALL devolver un token aleatorio para consultar el estado de ese registro. La consulta MUST exigir el token en la cabecera `X-Token-Registro`. Sin token, con uno que no corresponde a la empresa o pasadas 24 horas desde que la empresa quedó activa, MUST responder 404 igual que para una empresa inexistente.

#### Scenario: Consulta sin token
- **WHEN** alguien consulta `GET /api/v1/registro/{empresaId}/estado` con el identificador de una empresa existente y sin la cabecera `X-Token-Registro`
- **THEN** el sistema responde 404

#### Scenario: Token de otra empresa
- **WHEN** alguien consulta el estado de la empresa A con el token que recibió al registrar la empresa B
- **THEN** el sistema responde 404

#### Scenario: Empresa activa hace más de un día
- **WHEN** el administrador consulta con su token el estado de una empresa que quedó ACTIVA hace 25 horas
- **THEN** el sistema responde 404

### Requirement: Respuesta del estado del registro
La consulta del estado del registro SHALL responder solo `EN_PROCESO` mientras la empresa espera o se aprovisiona, `LISTA` cuando el aprovisionamiento terminó y `FALLIDA` cuando falló. La respuesta MUST NOT incluir el estado de vida de la empresa ni el texto del error interno. Con `FALLIDA` SHALL incluir un mensaje genérico.

#### Scenario: Aprovisionamiento fallido
- **WHEN** el administrador consulta con su token el estado de una empresa en ERROR_APROVISIONAMIENTO por un error de migración
- **THEN** el sistema responde `FALLIDA` con un mensaje genérico, sin el texto de la excepción

#### Scenario: Empresa suspendida poco después de activarse
- **WHEN** el administrador consulta con su token el estado de una empresa que quedó ACTIVA hace 3 horas y ya está SUSPENDIDA
- **THEN** el sistema responde `LISTA`
