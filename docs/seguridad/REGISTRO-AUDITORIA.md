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

- Correr los pasos que no corrieron, en especial la búsqueda de variantes (18 hallazgos la piden) y la consulta de dependencias.
- Auditar los módulos que quedaron fuera del alcance: catálogo, almacenes, inventario, ventas, personal, caja, compras, finanzas, notificaciones, precios, simuladores, reportes, mesa de ayuda y facturación.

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

Observación anotada por los revisores, anterior a estos cambios: las fuentes de los reportes personalizados no filtraban por sede. Corregido en `completar-filtros-por-sede` ([#6](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/6)).
