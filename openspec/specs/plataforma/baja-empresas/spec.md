# plataforma/baja-empresas Specification

## Purpose

Ordena la salida de una empresa del servicio: le da un plazo para llevarse sus datos y luego elimina definitivamente su base, sus archivos y sus respaldos, conservando solo un registro mínimo.

## Requirements

### Requirement: Baja pedida por la empresa
Un usuario con el permiso `CONFIGURACION:USUARIOS` SHALL poder dar de baja su empresa con `POST /api/v1/baja`, indicando un motivo y confirmando el RUC. Debe hacerlo con su propia sesión: un token de soporte MUST NOT poder dar de baja la empresa. La empresa pasa a DADA_DE_BAJA, con la fecha de eliminación definitiva calculada.

#### Scenario: Administrador da de baja su empresa
- **WHEN** el administrador de una empresa ACTIVA pide la baja con motivo "Cierre del negocio" y el RUC correcto
- **THEN** la empresa queda DADA_DE_BAJA con la fecha de eliminación a los 30 días y el historial registra la baja con el usuario y el motivo

#### Scenario: RUC que no coincide
- **WHEN** el administrador pide la baja con un RUC distinto al de su empresa
- **THEN** el sistema responde 400 CONFIRMACION_INVALIDA y la empresa no cambia

#### Scenario: Soporte no da de baja
- **WHEN** un operador con un acceso de soporte completo pide la baja de la empresa
- **THEN** el sistema responde 403

### Requirement: Baja registrada por un operador
Un operador ADMIN SHALL poder dar de baja una empresa ACTIVA, VENCIDA o SUSPENDIDA con `POST /api/v1/plataforma/empresas/{empresaId}/baja` y un motivo obligatorio. La empresa SHALL quedar DADA_DE_BAJA y el historial registrar al operador y el motivo.

#### Scenario: Baja a pedido del cliente
- **WHEN** un operador ADMIN da de baja una empresa VENCIDA con motivo "Pidió la baja por correo"
- **THEN** la empresa queda DADA_DE_BAJA y el historial registra el motivo y al operador

#### Scenario: Ventas no da de baja
- **WHEN** un operador VENTAS intenta dar de baja una empresa
- **THEN** el sistema responde 403

### Requirement: Baja automática por vencimiento prolongado
El proceso nocturno SHALL dar de baja una empresa que lleva VENCIDA más días que el parámetro global `DIAS_VENCIDA_PARA_BAJA` (180 por defecto, de 0 a 730; 0 desactiva la baja automática), con el motivo "Vencida por más de N días". Las empresas SUSPENDIDA MUST NOT darse de baja automáticamente.

#### Scenario: Empresa vencida hace más de 180 días
- **WHEN** el proceso nocturno corre y una empresa lleva 181 días VENCIDA
- **THEN** la empresa queda DADA_DE_BAJA con motivo "Vencida por más de 180 días"

#### Scenario: Baja automática desactivada
- **WHEN** DIAS_VENCIDA_PARA_BAJA es 0 y una empresa lleva 400 días VENCIDA
- **THEN** la empresa sigue VENCIDA

### Requirement: Aviso de baja próxima
Una empresa VENCIDA SHALL ver en su bandeja de avisos, desde 30 días antes de su baja automática, un aviso con la fecha de baja y la indicación de que puede exportar sus datos o renovar. El aviso llega también en su resumen diario y se muestra a usuarios con permiso `CONFIGURACION:MODULOS`. El aviso SHALL desaparecer si la empresa vuelve a ACTIVA.

#### Scenario: Aviso a 30 días
- **WHEN** a una empresa VENCIDA le faltan 30 días para su baja automática
- **THEN** la bandeja de su administrador muestra el aviso con la fecha de baja

#### Scenario: Aviso que desaparece al renovar
- **WHEN** se registra un pago y la empresa vuelve a ACTIVA
- **THEN** el aviso de baja deja de aparecer

### Requirement: Plazo de retiro de datos
Durante los días del parámetro global `DIAS_RETIRO_DATOS` (30 por defecto, de 7 a 90) desde la baja, los usuarios de la empresa SHALL poder iniciar sesión, consultar sus datos y pedir y descargar exportaciones. Cualquier otra escritura MUST responder 403 `EMPRESA_DADA_DE_BAJA`. La empresa MUST NOT registrar pagos ni cambiar de plan mientras esté DADA_DE_BAJA: esas operaciones responden 409 `EMPRESA_DADA_DE_BAJA`. Su tienda web y sus canales de atención SHALL dejar de atender.

#### Scenario: Consulta durante el plazo
- **WHEN** el administrador de una empresa DADA_DE_BAJA consulta sus ventas
- **THEN** recibe sus ventas

#### Scenario: Venta durante el plazo
- **WHEN** un usuario de una empresa DADA_DE_BAJA intenta registrar una venta
- **THEN** el sistema responde 403 EMPRESA_DADA_DE_BAJA

#### Scenario: Pago de una empresa dada de baja
- **WHEN** un operador intenta registrar un pago de una empresa DADA_DE_BAJA
- **THEN** el sistema responde 409 EMPRESA_DADA_DE_BAJA

#### Scenario: Tienda web cerrada
- **WHEN** un visitante abre la tienda web de una empresa DADA_DE_BAJA
- **THEN** el sistema responde 404 como si la tienda no existiera

### Requirement: Reversión de la baja
Durante el plazo de retiro, un operador ADMIN SHALL poder revertir la baja con `POST /api/v1/plataforma/empresas/{empresaId}/baja/reversion` y un motivo. La empresa vuelve al estado que le corresponde por su suscripción: ACTIVA si su período o su gracia siguen vigentes, o VENCIDA si no, sin pérdida de datos. Pasado el plazo, la reversión MUST responder 409 `BAJA_NO_REVERSIBLE`.

#### Scenario: Cliente que se arrepiente
- **WHEN** un operador ADMIN revierte la baja de una empresa dada de baja hace 5 días, con su período pagado vigente
- **THEN** la empresa vuelve a ACTIVA con todos sus datos y el historial registra la reversión

#### Scenario: Reversión de una empresa sin período vigente
- **WHEN** se revierte la baja de una empresa cuyo período ya terminó
- **THEN** la empresa queda VENCIDA y puede reactivarse con un pago

### Requirement: Eliminación definitiva
Al terminar el plazo de retiro, el proceso nocturno SHALL eliminar la base de la empresa, sus archivos, sus respaldos, sus exportaciones y las bases conservadas por restauraciones. También SHALL quitar a sus usuarios el acceso a esa empresa y borrar sus datos de contacto y sus notas internas. La empresa queda ELIMINADA y la eliminación MUST ser irreversible.

#### Scenario: Fin del plazo de retiro
- **WHEN** el proceso nocturno corre al día 31 de la baja de una empresa con 30 días de retiro
- **THEN** su base, sus archivos y sus respaldos ya no existen y la empresa queda ELIMINADA

#### Scenario: Usuario de varias empresas
- **WHEN** se elimina una empresa cuyo administrador también es usuario de otra empresa
- **THEN** el usuario conserva su cuenta y su acceso a la otra empresa, y deja de ver la eliminada

#### Scenario: Fallo parcial de la eliminación
- **WHEN** falla el borrado de los archivos de una empresa a mitad de la eliminación
- **THEN** la empresa sigue DADA_DE_BAJA con el error registrado y el siguiente proceso nocturno completa lo que faltó

### Requirement: Registro mínimo de la empresa eliminada
Una empresa ELIMINADA SHALL conservar solo su RUC, razón social, plan, fechas de alta, baja y eliminación, motivo de la baja, historial y pagos de suscripción. Sus datos de contacto MUST borrarse. Los operadores la ven en el listado de empresas con estado ELIMINADA, y sus usuarios MUST NOT poder seleccionarla. El RUC de una empresa ELIMINADA SHALL poder registrarse de nuevo como empresa nueva.

#### Scenario: Ficha de una empresa eliminada
- **WHEN** un operador consulta una empresa ELIMINADA
- **THEN** ve su RUC, razón social, fechas, motivo, historial y pagos, sin correo ni teléfono de contacto

#### Scenario: Volver como empresa nueva
- **WHEN** se registra una empresa con el RUC de una empresa ELIMINADA
- **THEN** se crea una empresa nueva con su prueba y su propia base vacía
