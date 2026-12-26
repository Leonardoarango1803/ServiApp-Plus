# Registro de auditorías de seguridad

Este registro lleva la cuenta de cada auditoría hecha con la skill `security-audit` y de qué cambio de OpenSpec corrigió cada hallazgo. No repite cómo se explota cada falla. Los informes completos se guardan en privado, fuera del repositorio.

Reglas:

- Cada auditoría nueva agrega una sección con su fecha, su alcance, lo que no cubrió y sus hallazgos.
- Un hallazgo pasa a **Corregido** solo cuando su cambio está archivado y tiene una prueba que reproduce el ataque.
- Un hallazgo que no se corrige queda como **Aceptado**, con el motivo, o como **Abierto**, con su issue.
- Cada cambio con impacto en seguridad pasa por una revisión del diff con la skill antes de archivarse. Se anota en la tabla de revisiones de cambios.

## Corrida 1 — revisión por unidades (diciembre de 2026)

- **Herramienta:** skill `security-audit`, modo revisión por unidades, con revisores por la CLI de Claude Code (sin consumo de API).
- **Alcance:** `backend/auth`, `backend/plataforma`, `backend/compartido`, `backend/tienda/tiendaweb` y `backend/tienda/pagos`. 30 unidades de 30 revisadas.
- **Pasos que corrieron:** revisión por unidades, segunda comprobación de cada hallazgo y paso entre unidades (ronda 1).
- **Pasos que no corrieron:** ronda 2 del paso entre unidades, ciclo de vida, puntos de entrada, búsqueda de variantes, historia, alcanzabilidad y parsers de dependencias, y consulta de vulnerabilidades conocidas de dependencias. Por eso el informe quedó marcado como incompleto.
- **Resultado:** 41 hallazgos: 0 críticos, 4 altos, 14 medios y 23 bajos. Además, 1 debilidad que necesita otra falla para explotarse, 12 hechos para que los verifique el dueño y 2 candidatos descartados.
- **Estado:** los 41 hallazgos están corregidos.

| # | Severidad | Área | Hallazgo | Cambio que lo corrigió | Estado |
|---|---|---|---|---|---|
| 1 | Alta | auth | Una cuenta creada por invitación con clave elegida por otra empresa se unía después a otras empresas sin verificación | `corregir-hallazgos-altos-seguridad` | Corregido |
| 2 | Alta | auth | El registro público servía para adivinar claves sin bloqueo ni límite | `corregir-hallazgos-altos-seguridad` | Corregido |
| 3 | Alta | auth | Los roles de empresa aceptaban autoridades de plataforma | `corregir-hallazgos-altos-seguridad` | Corregido |
| 4 | Alta | plataforma | Un operador de soporte desactivado conservaba sus accesos de soporte abiertos | `corregir-hallazgos-altos-seguridad` | Corregido |
| 5 | Media | auth | Un operador desactivado conservaba la autoridad de plataforma hasta que vencía su token | `corregir-hallazgos-medios-seguridad` | Corregido |
| 6 | Media | auth | La ruta de registro quedaba fuera del límite por IP | `corregir-hallazgos-altos-seguridad` | Corregido |
| 7 | Media | compartido | La exportación de datos escribía texto del visitante en CSV con prefijos de fórmula activos | `corregir-hallazgos-medios-seguridad` | Corregido |
| 8 | Media | plataforma | El registro anónimo creaba una base de datos por solicitud sin límite | `corregir-hallazgos-medios-seguridad` | Corregido |
| 9 | Media | plataforma | Un acceso de soporte completo podía crear usuarios y roles que sobrevivían al acceso | `corregir-hallazgos-medios-seguridad` | Corregido |
| 10 | Media | plataforma | El registro público no tenía límite ni captcha | `corregir-hallazgos-medios-seguridad` | Corregido |
| 11 | Media | tiendaweb | La configuración de entrega y recojo cambiaba cualquier sede sin revisar el acceso | `corregir-hallazgos-medios-seguridad` | Corregido |
| 12 | Media | tiendaweb | El detalle y los cambios de estado de un pedido web no revisaban la sede | `corregir-hallazgos-medios-seguridad` | Corregido |
| 13 | Media | auth | Crear un operador promovía una cuenta cuya clave podía controlar otro | `corregir-hallazgos-medios-seguridad` | Corregido |
| 14 | Media | auth | El límite de login y renovación compartía un solo contador detrás del proxy | `corregir-hallazgos-medios-seguridad` | Corregido |
| 15 | Media | auth | El limitador decidía sobre la URI sin decodificar y se podía saltar | `corregir-hallazgos-altos-seguridad` | Corregido |
| 16 | Media | auth | El contador de bloqueo por intentos perdía incrementos en paralelo | `corregir-hallazgos-altos-seguridad` | Corregido |
| 17 | Media | tiendaweb | Los límites de la tienda pública compartían un contador detrás del proxy | `corregir-hallazgos-medios-seguridad` | Corregido |
| 18 | Media | tiendaweb | Los límites de la tienda y del chat se agotaban para todos con un solo visitante | `corregir-hallazgos-medios-seguridad` | Corregido |
| 19 | Baja | auth | El login revelaba si un correo tenía cuenta | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 20 | Baja | auth | Invitar un correo existente revelaba el nombre de la cuenta | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 21 | Baja | auth | Desactivar una membresía o cambiar roles no cortaba los tokens ya emitidos | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 22 | Baja | auth | Los topes del plan (usuarios y sedes) se podían pasar en paralelo | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 23 | Baja | plataforma | El filtro de empresa no volvía a revisar la membresía en cada solicitud | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 24 | Baja | plataforma | Cualquiera podía registrar el RUC de un negocio real y bloquear a su dueño | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 25 | Baja | plataforma | El estado del registro se podía consultar para cualquier empresa | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 26 | Baja | plataforma | La lectura de parámetros no revisaba la sede | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 27 | Baja | tiendaweb | El límite de intentos de seguimiento se podía pasar en paralelo | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 28 | Baja | tiendaweb | El conteo de pedidos pendientes ignoraba las sedes del usuario | `corregir-hallazgos-medios-seguridad` | Corregido |
| 29 | Baja | tiendaweb | La ruta de retorno de pago no tenía límite y llamaba a la pasarela en cada solicitud | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 30 | Baja | tiendaweb | Las imágenes públicas no tenían el límite por IP del resto del catálogo | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 31 | Baja | auth | El contador de intentos fallidos se actualizaba sin bloqueo | `corregir-hallazgos-altos-seguridad` | Corregido |
| 32 | Baja | compartido | Las exportaciones y archivos usaban una carpeta temporal compartida y predecible | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 33 | Baja | compartido | El error de solicitud mal formada devolvía el mensaje interno del parser | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 34 | Baja | compartido | La exportación CSV no neutralizaba fórmulas en el texto guardado | `corregir-hallazgos-medios-seguridad` | Corregido |
| 35 | Baja | plataforma | Un administrador de empresa podía quitar los límites de la tienda pública y el captcha | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 36 | Baja | plataforma | `usuarios.csv` de la exportación no neutralizaba fórmulas | `corregir-hallazgos-medios-seguridad` | Corregido |
| 37 | Baja | plataforma | La caché de sedes se limpiaba antes del commit y solo en un nodo | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 38 | Baja | plataforma | Revocar un acceso de soporte dejaba el token válido 10 s más | `corregir-hallazgos-altos-seguridad` | Corregido |
| 39 | Baja | plataforma | Un acceso de soporte de solo lectura podía descargar la exportación completa | `corregir-hallazgos-medios-seguridad` | Corregido |
| 40 | Baja | plataforma | Los límites de la tienda pública no estaban protegidos frente al administrador de empresa | `corregir-hallazgos-bajos-seguridad` | Corregido |
| 41 | Baja | tiendaweb | En IPv6 cada dirección tenía su propio contador de límite | `corregir-hallazgos-medios-seguridad` | Corregido |

Los cambios están en `openspec/changes/archive/2026-12-22-corregir-hallazgos-*`. Cada uno tiene en su `design.md` las decisiones y lo que quedó fuera.

### Riesgos aceptados al corregir

- El correo no se verifica antes de aprovisionar una empresa: se eligió captcha y un tope de registros. La verificación llega con la primera invitación aceptada.
- Las cachés de acceso no se sincronizan entre nodos: el retraso máximo entre nodos queda en 10 s.
- El RUC no se verifica contra SUNAT.

### Pendiente de esta corrida

Seguimiento en [#8](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/8).

- Hecho en la corrida 2: los módulos que quedaron fuera y los pasos de puntos de entrada, historia y variantes.
- Sigue pendiente la consulta de vulnerabilidades conocidas de dependencias, que necesita la aprobación del dueño.

## Corrida 2 — revisión por unidades de los módulos de tienda (diciembre de 2026)

- **Herramienta:** skill `security-audit`, modo revisión por unidades, con revisores por la CLI de Claude Code (sin consumo de API). Commit revisado: `1ec3174`.
- **Alcance:** los 14 módulos de `backend/tienda` que quedaron fuera de la corrida 1: almacenes, caja, catálogo, compras, facturación, finanzas, inventario, mesa de ayuda, notificaciones, personal, precios, reportes, simuladores y ventas. 50 unidades de 50 revisadas.
- **Pasos que corrieron:** revisión por unidades, segunda comprobación de cada hallazgo, paso entre unidades (ronda 1), puntos de entrada, historia de correcciones y búsqueda de variantes (10 de 38 hallazgos que la pedían; el resto comparte causa con los 10). El paso de cadenas no tuvo nada que hacer.
- **Pasos que no corrieron:** ronda 2 del paso entre unidades, ciclo de vida, alcanzabilidad y parsers de dependencias, y consulta de vulnerabilidades conocidas de dependencias (no aprobada).
- **Resultado:** 68 hallazgos: 0 críticos, 2 altos, 37 medios y 29 bajos. Además, 6 hechos para que los verifique el dueño y 9 candidatos descartados por la segunda comprobación.
- **Estado:** todos **Abiertos**, con un issue por grupo de corrección. Los archivos y líneas de cada hallazgo están en el informe privado.

| Grupo | Altos | Medios | Bajos | Estado |
|---|---|---|---|---|
| Operaciones por id, listados y sumas que no revisan la sede del usuario (compras, finanzas, personal, caja, almacenes, inventario, ventas, precios, simuladores, mesa de ayuda) | 0 | 33 | 18 | Abierto: [#12](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/12) (corregido en `limitar-compras-por-sede`, por comparar con el informe), [#13](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/13) (corregido en `limitar-finanzas-por-sede`, por comparar con el informe), [#14](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/14) (corregido en `limitar-personal-por-sede`, por comparar con el informe), [#15](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/15) (corregido en `limitar-caja-e-inventario-por-sede`, por comparar con el informe), [#16](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/16) (corregido en `limitar-ventas-por-sede`, por comparar con el informe) |
| Límites de recursos: combinaciones de variantes y matriz de stock sin tope previo, rangos de fechas y tamaños sin límite | 2 | 2 | 7 | Abierto: [#11](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/11), [#18](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/18) |
| Otros: escalada de permisos en personal, token del chat web, reversión de movimientos ajenos, datos del visitante en avisos y topes con carrera | 0 | 2 | 4 | Abierto: [#17](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/17), [#19](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/19) |

Hechos para el dueño: cómo genera la tienda web la clave de idempotencia del chat, si la API de WhatsApp rechaza saltos de línea en las plantillas, y si hay un límite de solicitudes por usuario delante de la API.

## Revisiones de cambios (modo diff)

| Fecha | Cambio | Resultado |
|---|---|---|
| 2026-12-22 | `corregir-hallazgos-altos-seguridad` | Sin hallazgos |
| 2026-12-22 | `corregir-hallazgos-medios-seguridad` | 1 hallazgo bajo que no bloquea: el tope diario de registros públicos es uno solo para todos, así que una sola fuente puede agotarlo. **Abierto** ([#5](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/5)) |
| 2026-12-22 | `corregir-hallazgos-bajos-seguridad` | Sin hallazgos |
| 2026-12-22 | `auditoria-y-observabilidad` | Sin hallazgos |
| 2026-12-23 | `facturacion-electronica-sunat`, parte de configuración | Sin hallazgos |
| 2026-12-23 | `facturacion-electronica-sunat`, parte de emisión | 1 hallazgo alto (número con exponente enorme en la emisión manual). Corregido en el cambio |
| 2026-12-23 | `facturacion-electronica-sunat`, parte de resúmenes | 1 hallazgo bajo (un usuario limitado a sedes armaba el resumen de toda la empresa). Corregido en el cambio |
| 2026-12-23 | `facturacion-electronica-sunat`, parte de ventas | Incompleta: 73 líneas de `VentasServicio` no entraron al paquete del revisor. Completada el mismo día ([#7](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/7), fila siguiente) |
| 2026-12-23 | `visor-3d-ubicaciones` | Sin hallazgos. Se reordenó una comprobación de sede por recomendación del revisor |
| 2026-12-23 | `filtrar-almacenes-por-sede` ([#1](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/1)) | Sin hallazgos. El revisor pide confirmar en el modelo de amenazas que un usuario limitado vea el total por sede de las otras sedes (decisión del dueño) |
| 2026-12-23 | `revertir-finanzas-tras-devolucion` ([#2](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/2)) | Sin hallazgos. Los topes de la reversión se calculan en el servidor desde los pagos guardados; ninguna solicitud los fija |
| 2026-12-23 | `maximo-numeros-en-solicitudes` ([#3](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/3)) | Sin hallazgos. Por una observación del revisor se corrigió que un parámetro ENTERO con rango y un valor sobre el tope común lanzara una excepción sin manejar; ahora responde 400 |
| 2026-12-23 | Partes pendientes de `facturacion-electronica-sunat` (ventas) y `visor-3d-ubicaciones` (medidas) ([#7](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/7)) | Medidas: sin hallazgos. Ventas: 1 hallazgo medio (`VentasServicio.anular` no comprueba la sede de la venta: un usuario de otra sede con `VENTAS:ANULAR` puede anularla) y 1 bajo (`GET /ventas/{id}` muestra ventas de sedes no asignadas). Ambos confirmados en el código. Corregidos en `completar-filtros-por-sede` ([#9](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/9)) |
| 2026-12-23 | `limite-registro-por-fuente` ([#5](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/5)) | Sin hallazgos. El revisor anota que las huellas SHA-256 de una IPv4 se pueden revertir por fuerza bruta; solo las guarda la base de control y se borran a las 24 horas |
| 2026-12-23 | `completar-filtros-por-sede` ([#6](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/6), [#9](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/9)) | Sin hallazgos. El revisor confirma que la condición de sede va primero en el `WHERE` de datos, conteo, totales y subtotales, que la columna se valida como identificador y las sedes van como parámetro. Un usuario sin sedes asignadas solo ve las filas de toda la empresa |
| 2026-12-24 | `marca-de-empresa` | Sin hallazgos. La empresa sale solo del token, el logo se valida por contenido y las rutas de escritura exigen ADMIN o VENTAS. El revisor pide agregar al modelo de amenazas el operador VENTAS y las rutas nuevas (decisión del dueño) |
| 2026-12-24 | `ventas-por-hora` | Sin hallazgos nuevos. La hizo un revisor independiente sin la skill `security-audit`, que no estaba instalada en ese entorno. Las horas usan las ventas y devoluciones ya filtradas por sede y canal. Por su recomendación se agregó una prueba de devoluciones de otra sede y de otro canal. Observación anterior al cambio, sin reproducir y por registrar como issue: con más de 65 535 ventas en el rango, la consulta de pagos del resumen podría superar el límite de parámetros de PostgreSQL y fallar |
| 2026-12-25 | `proteger-usuarios-y-roles` | Dos revisiones independientes, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos. Corregidos en el cambio: 3 medios (conexiones pedidas en orden contrario al entrar a la empresa, cese que no cancelaba una invitación pendiente, y dar un rol que permite editar roles sin ser administradora) y 4 bajos (lecturas fuera del bloqueo al cancelar una invitación y al cambiar roles, roles que quedaban tras un cese a medias, y reactivar o reenviar la invitación a quien edita roles). La corrección de estos dos últimos no pasó por otro revisor; tiene pruebas. **Abiertos**, anteriores al cambio y por registrar como issue: restaurar un respaldo puede dejar a la empresa sin administradora activa (medio), y dos renovaciones simultáneas con el mismo token pueden servir las dos (bajo). Aceptado en el diseño: quien puede cesar empleados puede quitarle el acceso a una administradora que no sea la última |
| 2026-12-25 | `separar-bien-el-csv-de-ingreso` | Revisión independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos. Corregidos en el cambio los que tocaban el archivo: cabecera en otro orden que cruzaba cantidad y costo, punto dudoso junto a coma decimal, decimales de más que se guardaban redondeados y tope de líneas aplicado tarde. Las últimas correcciones, de severidad baja, no pasaron por otro revisor; tienen pruebas. Se deja igual: una línea con dos errores cuenta dos veces en el resumen. **Abierto**, fuera del cambio: el ingreso masivo que no usa archivo redondea sin avisar ([#34](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/34)) |
| 2026-12-25 | `margen-de-campana-sin-costo` | Misma revisión independiente que `separar-bien-el-csv-de-ingreso`. Sin hallazgos altos. Corregido en el cambio: un producto con costo y sin ventas en el período base se confundía con uno sin costo. Las últimas correcciones, de severidad baja, no pasaron por otro revisor; tienen pruebas. **Abiertos**, anteriores al cambio: resultados reales con costo cero ([#32](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/32)) y promoción con cupo agotado que infla el margen por canal ([#33](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/33)) |
| 2026-12-26 | `limitar-personal-por-sede` ([#14](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/14)) | Tres pasadas de un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos ni medios del cambio. Corregidos en él los bajos: una mudanza de sede simultánea que podía perderse, el detalle de los cargos de un empleado que se mudó visible en los periodos de su sede anterior, y la edición sin sede que lo mudaba. La última pasada no encontró defectos. **Abiertos**, anteriores al cambio y sin reproducir: 2 medios (anulaciones simultáneas de un pago de planilla, [#35](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/35), y vínculo de un empleado con un usuario de otra sede, que ya cubre [#17](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/17)) y 2 bajos (comparación de la `Idempotency-Key` de los pagos, [#36](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/36), y espera cruzada entre generar la planilla de la sede y proponer la asistencia, [#37](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/37)). **Pendiente:** comparar el cambio con los 6 hallazgos del informe privado, que tiene el dueño |
| 2026-12-26 | `limitar-caja-e-inventario-por-sede` ([#15](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/15)) | Dos pasadas de un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos. Corregidos en el cambio: 1 medio (la configuración de caja de toda la empresa se podía cambiar por la ruta general de parámetros) y los bajos (movimientos sin líneas, documentación de transferencias y compras, y pruebas que faltaban). La última pasada no encontró defectos. **Abiertos**, anteriores al cambio y sin reproducir: 2 medios (reversión manual del movimiento de un traslado, [#38](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/38), y dos reversiones simultáneas del mismo movimiento, [#39](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/39)) y 2 bajos (mudanza de un almacén mientras se usa, [#40](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/40), y respuesta del detalle de un traslado ajeno, [#41](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/41)). **Pendiente:** comparar el cambio con los 11 hallazgos del informe privado, que tiene el dueño |
| 2026-12-26 | `limitar-compras-por-sede` ([#12](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/12)) | Dos pasadas de un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos ni medios. Corregidos en el cambio: 3 bajos (orden de bloqueo en una compra pagada en parte, mensajes que distinguían un documento de otra sede de uno inexistente, y textos imprecisos) y las pruebas que faltaban. La última pasada no encontró defectos de este cambio. **Abierto**, anterior al cambio: 1 bajo (la lista de proveedores muestra la deuda a quien solo puede anotar faltantes, [#43](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/43)). **Pendiente:** comparar el cambio con los 11 hallazgos del informe privado, que tiene el dueño |
| 2026-12-26 | `limitar-finanzas-por-sede` ([#13](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/13)) | Dos pasadas de un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin hallazgos altos. Corregidos en el cambio: 1 medio (desactivar una cuenta propia quitaba medios de pago de otras sedes o de toda la empresa) y los bajos dentro del alcance (reparto de un gasto de otra sede, nombre de cuentas de otra sede, textos y pruebas). La última pasada no encontró defectos de este cambio. **Abiertos**, anteriores al cambio y sin reproducir: 1 medio (operaciones simultáneas que podrían contarse dos veces, [#45](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/45)) y varios bajos (otros choques entre operaciones simultáneas y cuenta de abono desactivada, [#46](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/46)). **Pendiente:** comparar el cambio con los 11 hallazgos del informe privado, que tiene el dueño |
| 2026-12-26 | `limitar-ventas-por-sede` ([#16](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/16)) | Dos pasadas de un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Corregidos en el cambio: 1 alto que introducía (anular un cobro mientras se registraba otro dejaba mal el saldo del documento), 1 medio anterior (el mismo caso al anular la venta) y 2 bajos (anular dos veces a la vez un consumo del personal y una consulta repetida por cada escenario). La última pasada no encontró defectos de este cambio. Quedan como están, documentados en `backend/README.md`: el cupo de una promoción y los usos de un cupón muestran totales de la empresa (bajo), y quien maneje las promociones sin sede necesita el permiso de todas las sedes aunque la empresa tenga una sola (bajo). **Corregidos después** en `corregir-ventas-simultaneas` ([#50](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/50)), anteriores al cambio: 2 medios (operaciones simultáneas al editar un cliente y al anular un consumo que una planilla está descontando) y varios bajos (otros choques entre operaciones simultáneas). **Pendiente:** comparar el cambio con los 12 hallazgos del informe privado, que tiene el dueño |
| 2026-12-26 | `corregir-ventas-simultaneas` ([#50](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/50)) | Un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin defectos en el código del cambio. Corregido: 1 bajo de documentación (el README daba por general un orden de bloqueos que otros módulos aún no siguen). **Abiertos**, anteriores al cambio, sin reproducir, en [#52](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/52) y [#46](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/46): 1 medio (los depósitos y retiros entre caja y cuenta pueden bloquearse con una venta) y 2 bajos (choques de pedidos web con cupo o cupón, y de ventas con varias cuentas de dinero). **Corregido después** en `no-mover-dinero-en-caja-cerrada` ([#51](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/51)): 1 medio (una operación que coincide con el cierre de su caja quedaba fuera del arqueo) |
| 2026-12-26 | `no-mover-dinero-en-caja-cerrada` ([#51](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/51)) | Un revisor independiente, sin la skill `security-audit`, que no estaba instalada en ese entorno. Sin defectos en el código del cambio. Corregidos: 2 bajos (el README repartía mal los códigos del 409 y faltaba una prueba al anular una compra). Confirmó leyendo el código dos medios anteriores, ya registrados: [#52](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/52) y [#35](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/35) |

Observación anotada por los revisores, anterior a estos cambios: las fuentes de los reportes personalizados no filtraban por sede. Corregido en `completar-filtros-por-sede` ([#6](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/6)).
