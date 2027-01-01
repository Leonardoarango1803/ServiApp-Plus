# Design

## Context

- `FuenteVencimientos` (compartido) es el patrón existente: cada módulo declara su fuente, su módulo y sus permisos, y entrega lo pendiente hasta una fecha. La consume `AvisosServicio`, que guarda avisos y vive en `NOTIFICACIONES`.
- `NOTIFICACIONES` no está en el plan Básico. El inicio sí debe funcionar en ese plan.
- `AccesoModulo.activo` dice si un módulo está activo, y `SedeConsulta` resuelve las sedes de la persona y responde 403 `SEDE_NO_PERMITIDA`.
- `FuenteComprobantes` solo avisa de un comprobante sin aceptar cuando le queda un día o menos. La agenda necesita los de toda la semana.
- `recepcion.fecha` es la fecha de registro y no admite fechas futuras. Ninguna tabla de compras guarda cuándo se espera la mercadería.
- En el prototipo las tareas son de ejemplo, son seis por rol y se marcan tocándolas.

## Goals / Non-Goals

**Goals:** tareas y agenda calculadas al consultar, iguales en todos los planes, que respeten módulos, permisos y sedes.

**Non-Goals:** guardar tareas, asignarlas, avisarlas, ni reemplazar la bandeja.

## Decisions

### D1. Una interfaz por necesidad, en compartido

`FuenteTareas` declara `modulo()` y `tareas(Consulta)`, y devuelve `Tarea(codigo, sedeId, pendientes, hechas, referenciaId, detalle)`. Cada código declara sus permisos. `Consulta` lleva usuario, permisos, sedes y la fecha y hora de Lima. `FuenteAgenda` declara módulo, permisos y `eventos(Consulta, desde, hasta)`.

Descartado: ampliar `FuenteVencimientos`. Sus datos alimentan los avisos guardados, y una tarea sin fecha ni monto los llenaría de filas.

### D2. El servicio vive en plataforma

El paquete `pe.gestion.plataforma.inicio` reúne las fuentes con `ObjectProvider`. No lleva `@RequiereModulo`: basta una sesión con empresa. Plataforma no conoce los módulos de la tienda, así que se mantiene la regla de `ArquitecturaModulosTest`.

Descartado: un módulo de tienda nuevo. Habría que contratarlo, y el inicio es de todos.

### D3. El servicio filtra, y la fuente también

El servicio omite las fuentes de módulos inactivos y los códigos sin permiso antes de consultar, y descarta lo que no sea de las sedes pedidas. La fuente recibe las sedes para consultar solo esas. El doble filtro evita que una fuente mal escrita muestre datos de otra sede.

Lo que no tiene sede, como un gasto de toda la empresa, se entrega solo a quien ve todas las sedes, igual que en la bandeja. La excepción son los mensajes: la mesa de ayuda es de toda la empresa y siguen solo su permiso.

### D4. Permiso de hacer, no de ver

La tarea se muestra a quien puede completarla. Así "Abrir la caja" no le aparece a quien solo consulta cajas, y no hace falta una lista de tareas por rol. Esto responde qué tareas cuentan para cada rol: las que sus permisos le dejan hacer.

Descartado: que la empresa elija las tareas de cada rol. Es más configuración para un resultado que los permisos ya dan.

### D5. Hecha se deduce

`hechas` cuenta lo terminado hoy cuando el módulo guarda la fecha en que se hizo. Si no la guarda, vale 0. Una tarea con `pendientes` y `hechas` en 0 no se devuelve. El estado es `HECHA` si no queda nada pendiente, y `PENDIENTE` en otro caso.

El paisaje de seis partes se enciende en proporción a las tareas hechas. Esa cuenta es de la pantalla: la respuesta da `total` y `hechas`.

Descartado: dejar marcarlas a mano. Obligaría a guardar una lista aparte, y una tarea marcada sin hacer el trabajo engaña.

### D6. Orden de las tareas

El orden es fijo y sale del catálogo: abrir la caja primero, cerrarla al final y las demás según la tabla de la propuesta. Dentro de una tarea, por código de sede. "Empezar" abre la primera pendiente. Cerrar la caja no cuenta como siguiente mientras quede otra tarea pendiente, porque va al final.

### D7. Agenda desde vencimientos y fuentes propias

La agenda usa directamente las fuentes de vencimientos `GASTO_FIJO`, `ALQUILER`, `PRESTAMO`, `CUENTA_POR_PAGAR`, `CUENTA_POR_COBRAR`, `TRIBUTO`, `SUSCRIPCION`, `BAJA_EMPRESA` y `FECHA_ESPECIAL`, con sus permisos actuales. Es una lista cerrada: una fuente nueva no entra sola.

Quedan fuera `PEDIDO_WEB`, `TICKET_ATENCION` y `COBRO_EN_LINEA`, que se atienden en el momento y no se planean. `COMPROBANTE` se reemplaza por la fuente de agenda de facturación, que mira toda la semana.

Lo vencido antes de hoy aparece en el día de hoy, con `vencido` en verdadero. En otra semana no aparece.

### D8. Turnos

La fuente de personal agrupa por sede, fecha y turno, con el número de personas. Quien tiene `PERSONAL:VER` ve los de sus sedes. Los demás reciben solo los del empleado vinculado a su usuario, si lo hay. Por eso esta fuente no declara un permiso obligatorio y decide según la consulta.

### D9. Fecha esperada de llegada

`llegadaEsperada` es opcional y se pide al registrar una recepción en camino. No puede ser anterior a la fecha de la recepción. Se puede cambiar o quitar con `PUT /api/v1/compras/recepciones/{id}/llegada-esperada` mientras la recepción siga en camino o en el terminal, con los permisos que ya permiten registrarla.

Sin la fecha, la recepción no sale en la agenda ni como tarea hasta llegar al terminal.

Descartado: calcularla con los días que suele tardar el proveedor. Ese dato no existe, y una fecha inventada confunde.

### D10. Fallas y límites

Una fuente que falla se registra en el log sin datos de clientes, y su módulo va en `incompletas`. Cada fuente cuenta en la base, sin traer las filas. La agenda acepta una semana por consulta, de lunes a domingo, y entrega hasta 50 eventos por día con el total del día.

## Risks / Trade-offs

- [El inicio consulta hasta nueve módulos cada vez] → solo los activos y con permiso, con consultas de conteo. La prueba mide que el número de consultas no crezca con los datos.
- [Una tarea sin registro de cuándo se hizo desaparece en vez de quedar hecha] → se acepta y se documenta en el diseño.
- [Cambia el prototipo, donde las tareas se marcan al tocarlas] → tocar una tarea abre su pantalla. Se actualiza `DISENO.md`.
- [La agenda y la bandeja muestran los mismos vencimientos] → es lo diseñado: la bandeja avisa y la agenda ayuda a planear.

## Migration Plan

Una migración de empresa agrega `recepcion.llegada_esperada DATE` sin valor inicial. Usar el número siguiente al último de `main` al programarlo. Para volver atrás basta dejar de usar la columna.
