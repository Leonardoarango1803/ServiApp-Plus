# plataforma/administracion-empresas Specification

## Purpose

Da a los operadores de la plataforma la vista y las acciones para administrar las empresas clientes: encontrarlas, ver su situación completa, ajustar su prueba o su estado con motivo y dejar constancia de todo lo que se hizo con cada una.

## Requirements

### Requirement: Listado y búsqueda de empresas
La plataforma SHALL listar las empresas a los operadores, paginado y ordenado por fecha de registro descendente, con búsqueda por texto en RUC, razón social y correo de contacto (sin distinguir mayúsculas ni tildes) y filtros combinables por estado, plan, vencimiento hasta una fecha, empresas en período de gracia y estado de implementación. Cada fila SHALL mostrar RUC, razón social, estado, plan, ciclo, fin del período, si está en gracia y el avance de implementación.

#### Scenario: Búsqueda por texto
- **WHEN** un operador busca "ángel" y existen "Bodega Angel" y "MINIMARKET ÁNGEL SAC"
- **THEN** el listado devuelve ambas empresas con su estado, plan y fin de período

#### Scenario: Empresas por vencer
- **WHEN** un operador filtra por vencimiento hasta dentro de 7 días y estado ACTIVA
- **THEN** el listado devuelve solo las empresas activas cuyo período termina en esa fecha o antes

#### Scenario: Paginación
- **WHEN** hay 45 empresas y el operador pide la página 1 con tamaño 20
- **THEN** recibe las empresas 21 a 40, el total de 45 y 3 páginas

### Requirement: Ficha de la empresa
La plataforma SHALL mostrar a los operadores la ficha de una empresa con sus datos de registro, estado, suscripción vigente (plan, ciclo, precio, inicio y fin del período, fin de la gracia), módulos contratados con su vigencia y estado activo, uso de recursos, últimos pagos, avance de implementación y última nota.

#### Scenario: Ficha completa
- **WHEN** un operador consulta la ficha de una empresa ACTIVA con BASICO mensual y dos pagos
- **THEN** recibe sus datos, su suscripción, sus módulos, sus dos pagos, su avance de implementación y su última nota

### Requirement: Uso de recursos frente a los límites
La ficha SHALL mostrar el uso de usuarios, almacenes, productos y sedes frente a los límites del período vigente, contado en la base de la empresa al consultar. Si la base no responde, la ficha SHALL devolverse igual con el uso marcado como no disponible.

#### Scenario: Uso frente a límites
- **WHEN** una empresa con límite de 3 usuarios tiene 3 usuarios activos y 120 productos sin límite de productos
- **THEN** la ficha muestra usuarios 3 de 3 al límite y productos 120 sin límite

#### Scenario: Base de la empresa no disponible
- **WHEN** la base de una empresa en ERROR_APROVISIONAMIENTO no existe
- **THEN** la ficha se devuelve con sus datos de control y el uso marcado como no disponible

### Requirement: Extensión de la prueba
Un operador SHALL poder extender la prueba de una empresa en plan de prueba de 1 a 30 días por vez, con motivo obligatorio, sin que el total extendido pase de 60 días. La extensión SHALL correr desde el fin actual de la prueba o desde hoy si ya venció, y una empresa VENCIDA en prueba SHALL volver a ACTIVA.

#### Scenario: Extender una prueba vigente
- **WHEN** un operador extiende 15 días una prueba que termina el 2027-01-10 con motivo "Esperando migración de productos"
- **THEN** la prueba termina el 2027-01-25 y el historial registra la extensión con el motivo

#### Scenario: Reabrir una prueba vencida
- **WHEN** un operador extiende 7 días la prueba de una empresa VENCIDA cuyo fin fue hace 5 días
- **THEN** la empresa vuelve a ACTIVA con fin de prueba dentro de 7 días contados desde hoy

#### Scenario: Tope de extensión
- **WHEN** una prueba ya fue extendida 50 días y un operador pide 15 más
- **THEN** el sistema rechaza la extensión indicando que quedan 10 días disponibles

#### Scenario: Empresa con plan pagado
- **WHEN** un operador intenta extender la prueba de una empresa con plan pagado
- **THEN** el sistema rechaza la operación indicando que la empresa no está en prueba

### Requirement: Suspensión y reactivación con motivo
Un operador SHALL poder suspender una empresa ACTIVA y reactivar una SUSPENDIDA, siempre con motivo obligatorio de hasta 300 caracteres. Al reactivar, la empresa SHALL volver a ACTIVA si su período o su gracia siguen vigentes, y a VENCIDA si ya terminaron.

#### Scenario: Suspender por incumplimiento
- **WHEN** un operador suspende una empresa ACTIVA con motivo "Uso indebido reportado"
- **THEN** la empresa pasa a SUSPENDIDA, sus escrituras devuelven 403 EMPRESA_SUSPENDIDA y el historial registra el motivo

#### Scenario: Reactivar con período vigente
- **WHEN** un operador reactiva una empresa SUSPENDIDA cuyo período termina dentro de 10 días
- **THEN** la empresa vuelve a ACTIVA

#### Scenario: Reactivar con período terminado
- **WHEN** un operador reactiva una empresa SUSPENDIDA cuyo período y gracia terminaron
- **THEN** la empresa queda VENCIDA hasta que se registre un pago

#### Scenario: Suspender sin motivo
- **WHEN** un operador intenta suspender una empresa sin indicar motivo
- **THEN** el sistema responde un error de validación en `motivo`

### Requirement: Notas internas
Los operadores SHALL poder registrar notas internas sobre una empresa (texto de hasta 2000 caracteres, con autor y fecha) y listarlas de la más reciente a la más antigua. Las notas SHALL ser visibles solo para operadores y solo su autor o un operador ADMIN SHALL poder eliminarlas.

#### Scenario: Registrar una nota
- **WHEN** un operador de ventas registra la nota "Llamar el lunes para renovar anual"
- **THEN** la nota aparece primera en la lista de notas de la empresa con su autor y fecha

#### Scenario: Eliminar nota ajena
- **WHEN** un operador de soporte intenta eliminar una nota de otro operador
- **THEN** el sistema responde 403

### Requirement: Historial de la empresa
La plataforma SHALL registrar cada acción de operador y cada cambio automático sobre una empresa (registro, aprovisionamiento, cambio de plan, cambio de estado, vencimiento, extensión de prueba, pago registrado o anulado, cambio de módulos, nota, paso de implementación, acceso de soporte, cambio de marca) con tipo, detalle, operador (nulo si fue automático) y fecha, y SHALL mostrarlo paginado del más reciente al más antiguo, filtrable por tipo. El historial MUST ser de solo lectura.

#### Scenario: Historial de un vencimiento
- **WHEN** el proceso nocturno pasa una empresa a VENCIDA
- **THEN** el historial de la empresa registra el cambio de estado sin operador y con el fin de período y de gracia

#### Scenario: Filtrar por tipo
- **WHEN** un operador pide el historial de una empresa filtrado por PAGO
- **THEN** recibe solo los pagos registrados y anulados de esa empresa

#### Scenario: Cambio de marca
- **WHEN** un operador cambia el nombre comercial de una empresa de "Don Julio" a "Mercado Don Julio"
- **THEN** el historial registra un evento MARCA con el operador, el nombre anterior y el nuevo

### Requirement: Estado del acceso del administrador
La ficha de la empresa SHALL indicar si su administrador inicial ya creó su contraseña: `PENDIENTE` con su entrega y su vencimiento, `VENCIDO` o `CREADO`. MUST NOT mostrar la clave ni el enlace.

#### Scenario: Administrador que todavía no entra
- **WHEN** un operador consulta la ficha de una empresa registrada hace una hora cuyo administrador no ha creado su contraseña
- **THEN** ve el acceso `PENDIENTE` y cuándo vence

#### Scenario: Administrador que ya entró
- **WHEN** el administrador crea su contraseña y un operador consulta la ficha
- **THEN** ve el acceso `CREADO`

### Requirement: Acceso nuevo para el administrador
Solo un operador ADMIN SHALL poder generar otro acceso, por correo o en pantalla, para el administrador inicial de una empresa que no haya creado su contraseña. El acceso anterior MUST dejar de servir. Si ya la creó, el sistema MUST responder 409 `CLAVE_YA_CREADA`; si la empresa está DADA_DE_BAJA o ELIMINADA, 409. El historial de cada empresa que administra esa cuenta SHALL registrar cada acceso generado de nuevo, con su forma de entrega y su operador, sin la clave ni el enlace.

#### Scenario: Clave vencida
- **WHEN** un operador ADMIN genera otro acceso por correo para una administradora cuya clave temporal venció
- **THEN** ella recibe un enlace, la clave anterior ya no sirve y el historial registra el evento ACCESO con ese operador y la entrega por correo

#### Scenario: Clave vista en pantalla
- **WHEN** un operador ADMIN genera otro acceso en pantalla
- **THEN** recibe la clave una sola vez y el historial registra que ese operador la vio

#### Scenario: Administrador con contraseña propia
- **WHEN** un operador ADMIN intenta generar un acceso para un administrador que ya creó su contraseña
- **THEN** el sistema responde 409 `CLAVE_YA_CREADA` y la contraseña no cambia

#### Scenario: Ventas y Soporte no generan accesos
- **WHEN** un operador VENTAS o SOPORTE intenta generar otro acceso para el administrador de una empresa
- **THEN** el sistema responde 403

### Requirement: Enlace de recuperación para el administrador de una empresa
Solo un operador ADMIN SHALL poder pedir, con un motivo, que se envíe un enlace de recuperación al administrador inicial de una empresa. El enlace MUST salir únicamente al correo de su cuenta, y la respuesta MUST NOT incluirlo. El historial SHALL registrar el operador y el motivo. Si la persona aún no creó su contraseña, el sistema MUST responder 409 `ACCESO_PENDIENTE`; al superar el máximo por hora, 429 `DEMASIADOS_ENVIOS`.

#### Scenario: Cliente que pide ayuda
- **WHEN** un operador ADMIN pide el enlace para una administradora con motivo "Llamó porque olvidó su contraseña"
- **THEN** ella recibe el enlace en su correo, el operador solo ve a qué correo se envió y el historial registra el evento RECUPERACION

#### Scenario: Soporte y Ventas no envían enlaces
- **WHEN** un operador SOPORTE o VENTAS pide el enlace para el administrador de una empresa
- **THEN** el sistema responde 403 y no se envía nada

#### Scenario: Administrador que todavía no crea su contraseña
- **WHEN** un operador ADMIN pide el enlace para un administrador con su primer acceso pendiente
- **THEN** el sistema responde 409 `ACCESO_PENDIENTE` y no se envía nada
