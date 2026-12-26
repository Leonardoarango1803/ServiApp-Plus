# Design

## Context

Los hallazgos son independientes entre sí: cada uno es una operación que no cuenta antes de trabajar. El código ya usa topes parecidos:
- 366 días en el período base de los simuladores y en las métricas de atención;
- 62 días en la grilla de asistencia;
- `MAX_LINEAS = 10 000` en los movimientos de inventario;
- 16 MB en `Adjuntos.entrante`;
- `LimitesReportes` con las filas de exportación y el tiempo por consulta;
- 429 `DEMASIADAS_SOLICITUDES` con `Retry-After` en `LimitadorPublico` de la tienda web.

No hay despliegue ni límite de solicitudes delante de la API: la aplicación no puede contar con uno.

## Goals / Non-Goals

**Goals:**
- Que cada operación de los 9 hallazgos cuente antes de trabajar y responda con un error claro, con el mismo estilo de los topes que ya existen.

**Non-Goals:**
- Paginar listados.
- Un límite general de solicitudes por usuario.
- Repartir los reportes en una cola.

## Decisions

**1. Simuladores: 366 días.** En `SimulacionServicio.promocion` y `campana`, antes de `diasQueRige` y de `SimuladorCampana.simular`, si el período tiene más de 366 días se responde 400 (`promocion.hasta` o `campanaId`). Es el mismo tope del período base.
- No se toca `PromocionesServicio.validar`: una promoción puede durar más (por ejemplo, un precio de oferta todo el año siguiente). Solo su simulación tiene el tope.

**2. Campañas: 366 días al guardar**, en `CampanasServicio.validar`. Las campañas guardadas más largas siguen existiendo; su simulación responde 400 por la decisión 1.

**3. Sesiones y reportes diarios: 92 días.** Son listados con consultas por fila: un trimestre cubre el uso de la pantalla y acota el trabajo. El 400 va en `hasta`, como en asistencia. `ReportesDiariosServicio.listar` además rechaza un fin anterior al inicio.
- Alternativa descartada: 366 días, como los resúmenes. Un resumen agrega en la base de datos; estos listados arman una vista por fila.

**4. Inventario: contar primero.** `ingresarMasivo` revisa `lineas.size()` contra `MAX_LINEAS` antes de `convertir`, y `ajustar` revisa `conteos.size()` antes de bloquear o aplicar nada. El mensaje es el mismo del tope actual.

**5. Tributos: 2000-01 a 12 meses adelante.**
- `TributosServicio.mes` sigue validando el formato. Cuando el campo es el inicio de un régimen, además exige el rango.
- `CalendarioTributario` empieza en 2000-01 como mínimo, para los perfiles ya guardados con un inicio anterior. 2000-01 es anterior a cualquier empresa que se registre en el sistema.

**6. Adjuntos de WhatsApp.**
- `ClienteMetaHttp.descargar` abre la conexión directamente, con los tiempos de espera del resto del cliente: 10 s para conectar y 30 s sin recibir datos. No usa `RestClient` porque su respuesta lee el cuerpo entero al cerrarse, y eso anula el corte.
- Solo acepta URLs `http` o `https`.
- Si `Content-Length` pasa de 16 MB, rechaza sin leer.
- Si no, lee el cuerpo hasta 16 MB + 1 byte y corta, con el mismo error que hoy da `Adjuntos.entrante` (`ADJUNTO_MUY_GRANDE`). Al terminar cierra la conexión sin leer el resto.
- El tope pasa a `ClienteMeta.MAX_DESCARGA`, y `Adjuntos.MAX_ENTRANTE` lo toma de ahí: el paquete `servicio` ya depende de `canales`, no al revés.

**7. Reportes: contadores en memoria.**
- Un componente nuevo, `EjecucionesReportes`, cuenta las ejecuciones por usuario y por empresa bajo un mismo candado. `EjecucionReportes.correr` toma un lugar sin esperar y lo suelta al terminar, también con error. Cerrar dos veces el permiso no suelta otro lugar.
- Sin lugar responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After: 5`.
- Un contador que vuelve a cero se borra, para que los mapas no crezcan.
- `LimitesReportes` agrega `maxEjecucionesUsuario` (2) y `maxEjecucionesEmpresa` (4).
- Es por instancia de la aplicación: hoy se despliega como un solo jar. Si algún día hay varias instancias, el tope efectivo se multiplica por el número de instancias.

**8. Proveedor simulado: 10 000 tickets.** El mapa pasa a ser un `LinkedHashMap` sincronizado con `removeEldestEntry`. Una consulta posterior de un ticket descartado responde como inexistente, igual que hoy un ticket desconocido.

## Risks / Trade-offs

- [Un cliente de la API que pedía rangos largos de sesiones o reportes diarios recibe 400] → Pide por trimestres. Se anota como cambio incompatible en el README.
- [Una empresa grande con varios usuarios exportando a la vez recibe 429] → Reintenta a los pocos segundos. Los topes se suben por propiedad.
- [Un adjunto legítimo de más de 16 MB sigue sin guardarse] → Es el tope que ya existía; ahora se aplica sin leer todo el archivo.

## Correcciones de la revisión de seguridad (2026-12-26)

- **Aprendizaje del aumento:** el simulador solo aprende de las promociones pasadas que empezaron en los últimos 366 días (`SimulacionServicio.VENTANA_APRENDIZAJE_DIAS`). Se eligió la recomendación del revisor en lugar de acotar las fechas de cada promoción, porque recortar el inicio cambiaría el período de antes con que se compara. Consecuencia: una promoción legítima que empezó hace más de un año deja de usarse para aprender. Las promociones siguen pudiendo durar más de 366 días.
- **Exportación de reportes:** `ReportesController.exportar` toma el lugar con `EjecucionesReportes.tomarActual()` y lo mantiene hasta generar el archivo; `EjecucionReportes.ejecutarTodo` ya no toma un lugar propio, porque su único llamador es la exportación.
