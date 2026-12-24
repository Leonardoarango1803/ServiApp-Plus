# Spec Delta

## Purpose

Reúne en una bandeja por usuario los vencimientos próximos y vencidos de pagos, cobros y declaraciones de la empresa, y envía cada día un resumen por correo y WhatsApp a quien lo pidió, para que nada se pase de fecha por olvido.

## ADDED Requirements

### Requirement: Fuentes de vencimientos
El sistema SHALL reunir como avisos lo pendiente con fecha de cada fuente cuyo módulo está activo:
- GASTO_FIJO: obligaciones con saldo y recibos esperados.
- ALQUILER: cuotas con saldo, cobradas y pagadas.
- PRESTAMO: cuotas y períodos con saldo.
- CUENTA_POR_PAGAR y CUENTA_POR_COBRAR: documentos con saldo y vencimiento.
- TRIBUTO: obligaciones PENDIENTES o VENCIDAS.

Cada aviso lleva fuente, título, contraparte, monto, vencimiento y referencia a su origen.

#### Scenario: Recibo de luz por vencer
- **WHEN** el recibo de "Luz del local" de 196.40 vence en dos días y no tiene pagos
- **THEN** la bandeja muestra un aviso GASTO_FIJO "Luz del local" de 196.40 con su vencimiento

#### Scenario: Compras inactivo
- **WHEN** el módulo COMPRAS está inactivo en la empresa
- **THEN** la bandeja no muestra avisos CUENTA_POR_PAGAR

### Requirement: Avisos visibles según permisos
Cada usuario SHALL ver solo los avisos de las fuentes que su rol le permite consultar: GASTO_FIJO, ALQUILER y PRESTAMO con FINANZAS:VER; CUENTA_POR_PAGAR con COMPRAS:VER o COMPRAS:PAGAR; CUENTA_POR_COBRAR con VENTAS:CUENTAS o VENTAS:COBRAR; TRIBUTO con NOTIFICACIONES:TRIBUTOS. La bandeja requiere NOTIFICACIONES:VER.

#### Scenario: Cajero sin finanzas
- **WHEN** un cajero con NOTIFICACIONES:VER y VENTAS:COBRAR abre su bandeja
- **THEN** ve los avisos CUENTA_POR_COBRAR y no los de alquileres, préstamos ni tributos

### Requirement: Anticipación por fuente
Un aviso SHALL aparecer desde los días de anticipación de su fuente antes del vencimiento y seguir mientras esté vencido y pendiente. Un usuario con NOTIFICACIONES:GESTIONAR configura la anticipación de cada fuente entre 0 y 30 días; por defecto 3 días, y 5 para TRIBUTO.

#### Scenario: Declaración con cinco días
- **WHEN** el IGV-Renta vence el 2027-02-25 y la anticipación de TRIBUTO es 5
- **THEN** el aviso aparece desde el 2027-02-20

#### Scenario: Anticipación fuera de rango
- **WHEN** un gestor configura 45 días para ALQUILER
- **THEN** el sistema rechaza el cambio con un error de validación

### Requirement: Bandeja de avisos
Un usuario con NOTIFICACIONES:VER SHALL consultar su bandeja con los avisos vencidos primero y los demás por vencimiento, filtrable por fuente, con el número de no leídos y el monto por fuente. La bandeja MUST reflejar el estado actual de cada origen al consultarla.

#### Scenario: Pago registrado
- **WHEN** se paga completo el recibo de "Luz del local" y el usuario vuelve a consultar su bandeja
- **THEN** el aviso ya no aparece y el contador de no leídos baja

#### Scenario: Orden de la bandeja
- **WHEN** hay una cuota de alquiler vencida ayer y una factura de proveedor que vence mañana
- **THEN** la cuota vencida aparece primero

### Requirement: Avisos leídos y descartados
Un usuario SHALL marcar avisos como leídos, uno a uno o todos, y descartar un aviso. El estado es propio de cada usuario. Un aviso descartado MUST NOT aparecer en la bandeja ni en los resúmenes de ese usuario. Si el vencimiento o el monto de su origen cambia, vuelve como aviso nuevo.

#### Scenario: Descartar un aviso
- **WHEN** el dueño descarta el aviso de la cuota de Rosa
- **THEN** el aviso deja de mostrarse al dueño y el administrador lo sigue viendo

#### Scenario: Cuota con mora nueva
- **WHEN** la cuota descartada suma mora y su monto cambia
- **THEN** el dueño vuelve a ver el aviso con el monto nuevo

### Requirement: Preferencias de notificación
Cada usuario SHALL activar o desactivar en cualquier momento el resumen por correo, a su correo de acceso, y por WhatsApp. WhatsApp MUST pedir un teléfono móvil peruano (+51 y 9 dígitos que empiezan en 9) y el consentimiento explícito del usuario, que se guarda con su fecha. Las preferencias son por usuario y empresa; por defecto ambos canales están desactivados.

#### Scenario: Activar WhatsApp
- **WHEN** el dueño activa WhatsApp con +51987654321 y acepta recibir mensajes
- **THEN** sus preferencias quedan con WhatsApp activo y la fecha del consentimiento

#### Scenario: WhatsApp sin consentimiento
- **WHEN** un usuario activa WhatsApp sin aceptar recibir mensajes
- **THEN** el sistema rechaza el cambio con un error de validación

### Requirement: Resumen diario
Cada día, a la hora configurada por la empresa (por defecto 07:00, hora de Lima), el sistema SHALL enviar a cada usuario con un canal activo un resumen con sus avisos vencidos y por vencer no descartados, con el nombre de la empresa. Si no tiene avisos, MUST NOT enviar nada. El correo lista cada aviso; el WhatsApp usa una plantilla con totales y los primeros avisos.

#### Scenario: Resumen de la mañana
- **WHEN** a las 07:00 el dueño tiene una cuota vencida y dos recibos por vencer, con correo y WhatsApp activos
- **THEN** recibe un correo con los tres avisos y un WhatsApp con 1 vencido y 2 por vencer de su empresa

#### Scenario: Nada que avisar
- **WHEN** a la hora del resumen un usuario no tiene avisos
- **THEN** el sistema no le envía nada y registra el envío como OMITIDO

### Requirement: Registro y reintento de envíos
El sistema SHALL enviar como máximo un resumen por usuario, canal, empresa y día, y registrar cada envío ENVIADO, FALLIDO u OMITIDO con su motivo. Un envío FALLIDO se reintenta hasta tres veces ese día. Si un canal no está configurado en la plataforma, el envío queda OMITIDO. Un usuario consulta sus envíos; con NOTIFICACIONES:GESTIONAR, los de la empresa.

#### Scenario: Proveedor de WhatsApp caído
- **WHEN** el envío por WhatsApp falla dos veces y el tercer intento funciona
- **THEN** el registro muestra un solo envío ENVIADO con tres intentos

#### Scenario: Tarea repetida
- **WHEN** la tarea del resumen corre dos veces el mismo día
- **THEN** cada usuario recibe un solo resumen por canal

### Requirement: Canales de la plataforma
Los resúmenes SHALL salir de un correo y un número de WhatsApp Business de la plataforma. Un operador de la plataforma SHALL consultar qué canales están configurados, sin ver sus credenciales, y enviar un mensaje de prueba a un destino que indique.

#### Scenario: WhatsApp sin configurar
- **WHEN** el operador consulta los canales y la plataforma no tiene credenciales de WhatsApp
- **THEN** la consulta muestra el correo configurado y WhatsApp no configurado

### Requirement: Módulo de notificaciones
La bandeja, las preferencias y los resúmenes SHALL pertenecer al módulo NOTIFICACIONES. Con el módulo inactivo, la bandeja y las preferencias MUST rechazarse con acceso denegado y la empresa no recibe resúmenes.

#### Scenario: Módulo desactivado
- **WHEN** la empresa desactiva NOTIFICACIONES y llega la hora del resumen
- **THEN** sus usuarios no reciben resúmenes y la bandeja responde acceso denegado
