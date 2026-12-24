# Proposal

## Why

Hoy la plataforma se opera con una sola cuenta de operador y endpoints sueltos: no hay forma de listar ni buscar empresas, los planes no se pueden editar, los cobros no quedan registrados y los planes pagados nunca vencen. Para vender y sostener el SaaS hace falta un backoffice (API de operador) que cubra el ciclo comercial completo: encontrar la empresa, cobrarle, renovarla o suspenderla, acompañar su puesta en marcha y darle soporte sin pedirle su clave.

## What Changes

- **Administración de empresas.** Listado paginado con búsqueda (RUC, razón social, correo) y filtros por estado, plan, vencimiento y estado de implementación. Ficha de la empresa con suscripción, uso de recursos frente a los límites, módulos, pagos e implementación. Extensión de la prueba, suspensión y reactivación con motivo, notas internas e historial de todo lo que hicieron los operadores.
- **Suscripciones y cobros.** Cada empresa tiene una suscripción con plan, ciclo (`MENSUAL` o `ANUAL`), precio y condiciones (módulos y límites) congeladas al iniciar cada período. El operador registra pagos manuales (transferencia, Yape, Plin, efectivo, tarjeta u otro) que extienden el período, y puede anular el último. La empresa consulta su suscripción y recibe avisos de vencimiento en la bandeja y en su resumen diario.
- **BREAKING — vencimiento de planes pagados.** Todos los planes vencen al fin del período pagado. Los planes pagados tienen un período de gracia (parámetro global `DIAS_GRACIA`, 7 por defecto) en el que la empresa sigue operando con aviso; pasado ese plazo queda `VENCIDA` en solo lectura. Las empresas con plan pagado que hoy no vencen reciben un primer período que termina 30 días después de la migración.
- **Gestión de planes.** Editar nombre, precio mensual, precio anual, módulos y límites; desactivar y reactivar un plan; nuevo límite `SEDES`. Las empresas existentes conservan sus condiciones hasta que empieza su siguiente período o cambian de plan.
- **Implementación.** Checklist de puesta en marcha por empresa, con pasos que se completan solos según los datos de la empresa (sede, almacén, productos, usuarios, caja, primera venta) y pasos manuales (capacitación), responsable y porcentaje de avance.
- **Operadores.** Cuentas de operador con rol `ADMIN`, `SOPORTE` o `VENTAS`, y lo que cada rol puede hacer en la API de plataforma. El operador inicial queda como `ADMIN`.
- **Acceso de soporte.** Un operador de soporte abre un acceso temporal (de 15 a 240 minutos) a una empresa con motivo, en modo lectura o, si la empresa lo permite, completo. Cada solicitud queda auditada; la empresa ve y puede revocar los accesos.

## Capabilities

### New Capabilities
- `plataforma/administracion-empresas`: listado y búsqueda de empresas, ficha con uso frente a límites, extensión de la prueba, suspensión y reactivación con motivo, notas e historial de acciones de operador.
- `plataforma/suscripciones-cobros`: suscripción por empresa con ciclo y condiciones congeladas, registro y anulación de pagos manuales, renovación, período de gracia, vencimiento y avisos a la empresa.
- `plataforma/implementacion-empresas`: checklist de puesta en marcha por empresa con pasos automáticos y manuales, responsable y avance.
- `plataforma/operadores`: cuentas de operador con roles y permisos de la API de plataforma.
- `plataforma/acceso-soporte`: acceso temporal, auditado y revocable de un operador a una empresa.

### Modified Capabilities
- `plataforma/planes-modulos`: los planes se pueden editar y desactivar y tienen precio anual; los límites se toman de las condiciones del período vigente de la empresa e incluyen `SEDES`.
- `plataforma/aprovisionamiento-empresas`: el ciclo de vida incluye el vencimiento de planes pagados con período de gracia, la reactivación por pago o extensión de la prueba y el motivo obligatorio al suspender.

## Impact

- **Base de control**: migración nueva en `plataforma` (`suscripcion`, `periodo_suscripcion`, `pago_suscripcion`, `empresa_evento`, `empresa_nota`, `implementacion_paso`, `acceso_soporte`, `acceso_soporte_registro`, `precio_anual` y `activo` en `plan`, parámetro `DIAS_GRACIA`, límite `SEDES` en los planes semilla) y migración en `auth` (`rol_operador` y `nombre` en `usuario`).
- **Parámetros**: globales `DIAS_GRACIA` (7) y `SOPORTE_ESCRITURA` (falso, la empresa lo cambia en su propio valor).
- **Código**: `plataforma` (`CicloVidaEmpresas`, `LimitesPlan`, `FiltroContextoEmpresa`, `PlataformaController` y servicios nuevos), `auth` (emisión de tokens de operador y de soporte, roles de operador), `tienda/almacenes`, `tienda/catalogo`, `tienda/caja` y `tienda/ventas` (contadores de recursos para uso e implementación), `tienda/notificaciones` (fuente de avisos `SUSCRIPCION`) y `compartido.api` (contrato `ContadorRecursos`).
- **API**: rutas nuevas bajo `/api/v1/plataforma/**` y `GET /api/v1/suscripcion` y `/api/v1/soporte/accesos` para la empresa. Las rutas de plataforma existentes pasan a exigir un rol de operador.
- **Comportamiento**: las empresas con plan pagado empiezan a vencer; el plan de prueba no tiene gracia.
- Sin dependencias Maven nuevas. El portal gráfico sigue fuera de alcance.
