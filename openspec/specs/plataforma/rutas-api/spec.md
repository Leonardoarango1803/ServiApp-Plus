# plataforma/rutas-api Specification

## Purpose
Define cómo se nombran las rutas REST de la API para que cualquier persona entienda qué hace una ruta al leerla, y obliga a que todos los módulos sigan la misma forma.

## Requirements

### Requirement: Nombres de recursos
Toda ruta de la API SHALL empezar por `/api/v1/` y nombrar sus recursos con sustantivos en español, en plural, en minúsculas y con guiones. Si el sustantivo solo es ambiguo, el nombre MUST completarse, como en `modelos-producto`. Una ruta MUST NOT contener verbos: la acción la indica el método HTTP.

#### Scenario: Inicio de sesión sin verbo
- **WHEN** un usuario inicia sesión con `POST /api/v1/auth/sesiones` y su correo y contraseña
- **THEN** recibe sus tokens y sus empresas, igual que antes con `/auth/login`

#### Scenario: Ruta anterior
- **WHEN** un cliente con una sesión válida llama a `POST /api/v1/auth/login`
- **THEN** el sistema responde 404

### Requirement: Identificadores y anidamiento
Cada identificador de una ruta SHALL ir detrás del nombre de su colección. En una ruta anidada, cada parámetro MUST llevar el nombre de su recurso, como `{empleadoId}` o `{varianteId}`. Una ruta MUST NOT anidar más de tres colecciones.

#### Scenario: Ítem de una lista de valores
- **WHEN** se edita el ítem `YAPE` de la lista `MEDIO_PAGO`
- **THEN** la ruta es `PUT /api/v1/listas/MEDIO_PAGO/items/YAPE`

#### Scenario: Asistencia de un día
- **WHEN** se registra la asistencia de un empleado el 2027-03-15
- **THEN** la ruta es `PUT /api/v1/asistencia/empleados/{empleadoId}/dias/2027-03-15`

### Requirement: Cambios de estado
Activar, desactivar, pausar o reanudar un recurso SHALL hacerse con `PATCH /api/v1/{recurso}/{id}/estado`. La respuesta y las reglas de negocio MUST ser las mismas que las de la operación que reemplaza.

#### Scenario: Pausar una promoción
- **WHEN** se envía `PATCH /api/v1/promociones/{promocionId}/estado` con `{"estado": "PAUSADA"}`
- **THEN** la promoción queda pausada y deja de aplicarse en las ventas

#### Scenario: Desactivar un proveedor
- **WHEN** se envía `PATCH /api/v1/proveedores/{proveedorId}/estado` con `{"activo": false}`
- **THEN** el proveedor queda inactivo y conserva su historia

### Requirement: Operaciones del negocio y consultas calculadas
Una operación del negocio con datos propios o efectos, como anular, cerrar, confirmar o ejecutar un proceso, SHALL ser un `POST` a un sustantivo en singular bajo su recurso, como `/anulacion` o `/ejecucion`. Una consulta calculada SHALL tener un nombre que diga qué devuelve. Los filtros simples MUST ir como parámetros de la consulta, en camelCase.

#### Scenario: Procesar la cola de aprovisionamiento
- **WHEN** un operador envía `POST /api/v1/plataforma/aprovisionamiento/ejecucion`
- **THEN** se procesan las empresas pendientes, igual que antes con `/aprovisionamiento/procesar`

#### Scenario: Avisos no leídos
- **WHEN** un usuario consulta `GET /api/v1/avisos/cantidad-no-leidos`
- **THEN** recibe el número de sus avisos no leídos

### Requirement: Solicitudes mal formadas
Una solicitud con un cuerpo que no se puede interpretar, un parámetro de tipo equivocado o un parámetro, cabecera o parte obligatoria ausente SHALL responder 400 `SOLICITUD_INVALIDA` con un texto fijo. La respuesta SHALL nombrar el campo o el parámetro afectado cuando se conoce, y MUST NOT incluir el mensaje interno del intérprete, nombres de clases ni detalles del parser.

#### Scenario: Valor fuera de una lista cerrada
- **WHEN** un cliente envía un estado de pedido "ENTREGAD" que no existe
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` sin nombres de clases ni de paquetes Java en el cuerpo

#### Scenario: JSON roto
- **WHEN** un cliente envía un cuerpo JSON sin la llave de cierre
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` con el texto fijo y sin la posición ni el detalle del parser

#### Scenario: Parámetro de tipo equivocado
- **WHEN** un cliente envía `sedeId=abc` donde se espera un identificador
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` y nombra el parámetro `sedeId`

### Requirement: Números decimales acotados en las solicitudes
Todo número decimal que llegue en el cuerpo JSON o en un parámetro de consulta o de ruta SHALL tener como máximo 30 dígitos significativos, una escala entre −30 y 30 y un texto de hasta 100 caracteres, en cualquier ruta y en cualquier nivel del cuerpo. Un número fuera de ese límite MUST rechazarse con 400 `VALIDACION` que nombre el campo, antes de ejecutar la operación, y sin incluir el valor recibido ni detalles del intérprete.

#### Scenario: Exponente positivo enorme en un monto
- **WHEN** un usuario registra una venta con el precio de una línea escrito como `1E+999999999`
- **THEN** el sistema responde en menos de un segundo 400 `VALIDACION` con `errores[0].campo` igual a `lineas[0].precio`
- **AND** no registra la venta

#### Scenario: Exponente negativo enorme
- **WHEN** un usuario registra un gasto con el monto `1E-999999999`
- **THEN** el sistema responde 400 `VALIDACION` en el campo `monto` sin registrar el gasto

#### Scenario: Número escrito como texto
- **WHEN** un cliente envía `"monto": "1E+999999999"` donde se espera un decimal
- **THEN** el sistema responde 400 `VALIDACION` en el campo `monto`, igual que si llegara como número

#### Scenario: Demasiados dígitos
- **WHEN** un cliente envía un monto de 31 dígitos significativos
- **THEN** el sistema responde 400 `VALIDACION` en ese campo

#### Scenario: Números válidos con otra notación
- **WHEN** un cliente envía `1E+3` como cantidad y `12.50` como precio
- **THEN** el sistema los acepta como 1000 y 12.50, y aplica las validaciones de negocio de siempre

#### Scenario: Parámetro de consulta decimal
- **WHEN** una ruta recibe un parámetro de consulta decimal con el valor `1E+999999999`
- **THEN** el sistema responde 400 `VALIDACION` y nombra el parámetro

### Requirement: Valor máximo de los decimales en las solicitudes
Todo número decimal que llegue en el cuerpo JSON, en un parámetro de consulta o de ruta, en un parámetro `DECIMAL`, en el CSV de ingreso masivo o en un filtro de reporte SHALL tener un valor absoluto menor que 10 000 000 000. Un número fuera de ese tope MUST rechazarse con 400 `VALIDACION` que nombre el campo, antes de ejecutar la operación. Los servicios MAY fijar máximos menores para sus campos.

#### Scenario: Precio enorme dentro del límite de dígitos
- **WHEN** un usuario registra una venta con el precio de una línea igual a `1E+20`
- **THEN** el sistema responde 400 `VALIDACION` con `errores[0].campo` igual a `lineas[0].precio`
- **AND** no registra la venta

#### Scenario: Monto en el borde
- **WHEN** un usuario registra un gasto con el monto `9999999999.99`
- **THEN** el tope común lo acepta y aplica las validaciones de negocio de siempre

#### Scenario: Monto negativo enorme
- **WHEN** un usuario registra un ajuste con la cantidad `-1E+12`
- **THEN** el sistema responde 400 `VALIDACION` en el campo de la cantidad

#### Scenario: Parámetro de configuración
- **WHEN** un administrador guarda un parámetro `DECIMAL` con el valor `1E+15`
- **THEN** el sistema responde 400 `VALIDACION` en el campo `valor`

### Requirement: Número que no cabe en su columna
Si al guardar un valor numérico la base lo rechaza porque no cabe en su columna, la API SHALL responder 400 `VALIDACION` con un mensaje general, sin nombre de campo, en vez de 409 `CONFLICTO`. Las demás violaciones de integridad MUST seguir respondiendo 409 `CONFLICTO`.

#### Scenario: Total calculado demasiado grande
- **WHEN** un usuario registra una compra a crédito de 9 000 000 000 unidades a un costo unitario de 9 000 000 000, valores que el tope común admite, y el total calculado no cabe en su columna
- **THEN** el sistema responde 400 `VALIDACION` y no registra la compra

#### Scenario: Registro duplicado
- **WHEN** dos solicitudes crean a la vez un registro con el mismo código único
- **THEN** la que pierde sigue recibiendo 409 `CONFLICTO`
