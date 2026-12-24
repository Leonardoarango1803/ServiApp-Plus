# Spec Delta

## Purpose
Define cómo se nombran las rutas REST de la API para que cualquier persona entienda qué hace una ruta al leerla, y obliga a que todos los módulos sigan la misma forma.

## ADDED Requirements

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
