# tienda/metricas-atencion Specification

## Purpose

Mide cómo atiende el negocio a sus clientes (volumen, rapidez y cumplimiento de plazos) para decidir cuántas personas atienden y en qué horario.

## Requirements

### Requirement: Indicadores de conversaciones
Un usuario con `MESA_AYUDA:SUPERVISAR` SHALL consultar, por período (fechas de Lima), canal y usuario:
- conversaciones recibidas y resueltas;
- mensajes entrantes y salientes;
- tiempo de primera respuesta (promedio y mediana);
- tiempo de resolución (promedio y mediana);
- porcentaje de conversaciones que empezaron fuera del horario de atención.

Los mensajes automáticos MUST NOT contar como respuesta.

#### Scenario: Primera respuesta del día
- **WHEN** en el día hubo 3 conversaciones con primeras respuestas a los 2, 4 y 30 minutos
- **THEN** el promedio de primera respuesta es 12 minutos y la mediana 4 minutos

### Requirement: Indicadores de tickets
Un usuario con `MESA_AYUDA:SUPERVISAR` SHALL consultar, por período, categoría, prioridad y responsable:
- tickets creados, resueltos y abiertos al final del período;
- porcentaje de cumplimiento de primera respuesta y de resolución.

Un ticket cuenta en el período de su creación.

#### Scenario: Cumplimiento del mes
- **WHEN** en el mes se resolvieron 10 tickets, 8 dentro de su plazo de resolución
- **THEN** el cumplimiento de resolución del mes es 80 %

### Requirement: Volumen por hora
Las métricas SHALL incluir los mensajes entrantes por día de la semana y por hora, en hora de Lima, para comparar la demanda con el horario de atención.

#### Scenario: Demanda fuera de horario
- **WHEN** el negocio atiende hasta las 19:00 y recibió 40 mensajes entre las 20:00 y las 22:00 en el mes
- **THEN** las métricas muestran esos 40 mensajes en las horas 20 y 21
