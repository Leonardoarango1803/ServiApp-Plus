# Design

## Context

La convención está en `backend/README.md` (sección "Convención de rutas de la API"). Las rutas se declaran solo en los controladores (`@RequestMapping` y `@GetMapping`/`@PostMapping`/…), así que los servicios no cambian. Las pruebas de integración llaman a las rutas por texto. El inicio de sesión de todas ellas pasa por `PruebaIntegracion.login` y `token`.

Hoy hay tres formas de cambiar el estado:
- `PATCH /{id}/estado {activo}` en productos, almacenes, usuarios, modelos de producto y módulos;
- `POST /{id}/activacion {activo}` en proveedores, cuentas de dinero y gastos fijos;
- un par `POST /activacion` y `POST /desactivacion` sin cuerpo en operadores y planes, `POST /desactivacion` en cupones, y `POST /pausa` y `POST /reanudacion` en promociones.

## Goals / Non-Goals

**Goals:**
- Que cada ruta renombrada haga exactamente lo mismo que la anterior: mismo cuerpo, misma respuesta, mismos permisos y los mismos errores.
- Que las pruebas dejen de usar rutas antiguas y que una prueba compruebe que las antiguas responden 404.

**Non-Goals:**
- Cambiar los cuerpos JSON, los códigos de error o los permisos.
- Quitar el prefijo `/api/v1`.
- Renombrar las consultas calculadas que ya dicen lo que devuelven: `bajo-minimo`, `margen-bajo`, `por-vencer`, `por-hacer`, `pendientes`, `desistidos`, `sin-cuenta`, `antiguedad`, `estado-cuenta`. Cada una tiene su propia regla de cálculo, así que no es un filtro simple de su colección.
- Renombrar `/registro`, el alta pública de empresas. Es una operación sin recurso padre y su nombre ya es un sustantivo.

## Decisions

### D1. Sin alias de las rutas antiguas
Las rutas antiguas se eliminan y responden 404. Hay dos excepciones naturales. Sin sesión, una ruta que ya no es pública responde 401 antes de buscarse. Y una ruta anterior que hoy coincide con la consulta de un recurso por su identificador responde 400 por identificador inválido, como `GET /promociones/reporte` frente a `GET /promociones/{id}`. También se quita el alias `/empresas/{empresaId}/suspender` de `/suspension`. Todavía no hay frontend ni integraciones fuera de las pruebas, así que mantener alias solo agregaría código para nadie.

*Alternativa descartada:* alias con un aviso `Deprecation` durante una versión. Tiene sentido cuando hay clientes, y aquí no los hay.

### D2. Autenticación como recurso `sesiones`
| Antes | Después |
|---|---|
| `POST /auth/login` | `POST /auth/sesiones` |
| `POST /auth/seleccionar-empresa` | `PUT /auth/sesiones/actual/empresa` |
| `POST /auth/renovar` | `POST /auth/sesiones/renovacion` |
| `POST /auth/salir` | `POST /auth/sesiones/cierre` |
| `GET /auth/yo` | `GET /auth/sesiones/actual` |

El cierre es un `POST` y no un `DELETE` porque lleva el token de renovación en el cuerpo, y un `DELETE` con cuerpo no es fiable en clientes y proxies. El limitador por IP sigue cubriendo todo `/api/v1/auth/`.

### D3. Estado con `PATCH /estado`
| Recurso | Cuerpo |
|---|---|
| Proveedores, cuentas de dinero, gastos fijos | `{"activo": true\|false}`, como hoy en `/activacion` |
| Operadores y planes de la plataforma | `{"activo": true\|false}` |
| Cupones | `{"activo": false}`. Hoy no existe forma de reactivar un cupón, y se conserva: `true` responde 422 |
| Promociones | `{"estado": "PAUSADA"\|"ACTIVA"}` |

Cada controlador usa el `EstadoSolicitud` que ya existe en otros módulos y llama a los mismos métodos de servicio que hoy.

### D4. Operaciones de la plataforma
| Antes | Después |
|---|---|
| `POST /plataforma/aprovisionamiento/procesar` | `POST /plataforma/aprovisionamiento/ejecucion` |
| `POST /plataforma/empresas/{id}/reintentar` | `POST /plataforma/empresas/{empresaId}/reintento-aprovisionamiento` |
| `POST /plataforma/empresas/{id}/prueba/extension` | `POST /plataforma/empresas/{empresaId}/extension-prueba` |
| `POST /plataforma/vencimientos` | `POST /plataforma/vencimientos/ejecucion` |
| `POST /plataforma/migraciones` | `POST /plataforma/migraciones/ejecucion` |
| `POST /plataforma/notificaciones/prueba` | `POST /plataforma/notificaciones/envio-prueba` |
| `PUT /plataforma/cronograma-tributario/{tipo}/{periodo}` | `PUT /plataforma/cronograma-tributario/{tipo}/periodos/{periodo}` |
| `POST /plataforma/operadores/{id}/activacion` y `/desactivacion` | `PATCH /plataforma/operadores/{operadorId}/estado` |
| `POST /plataforma/planes/{codigo}/activacion` y `/desactivacion` | `PATCH /plataforma/planes/{codigo}/estado` |

### D5. Identificadores detrás de su colección y nombres que dicen lo que devuelven
| Antes | Después |
|---|---|
| `/listas/{lista}/{codigo}` | `/listas/{lista}/items/{codigo}` |
| `/asistencia/empleados/{empleadoId}/{fecha}` | `/asistencia/empleados/{empleadoId}/dias/{fecha}` |
| `/inventario/kardex/{productoId}` | `/inventario/productos/{productoId}/kardex` |
| `/inventario/stock/{productoId}` | `/inventario/productos/{productoId}/stock` |
| `/inventario/disponibilidad/{productoId}` | `/inventario/productos/{productoId}/disponibilidad` |
| `/proveedores/costos/{productoId}` | `/proveedores/costos?productoId=` |
| `/compras/{tipo}/{id}/adjuntos/**` | `/compras/pedidos/{pedidoId}/adjuntos/**`, `/compras/recepciones/{recepcionId}/adjuntos/**`, `/compras/{compraId}/adjuntos/**` |
| `POST /simuladores/precio` | `POST /simuladores/simulacion-precio` |
| `POST /simuladores/promocion` | `POST /simuladores/simulacion-promocion` |
| `GET /promociones/reporte` | `GET /promociones/uso` |
| `GET /avisos/no-leidos` | `GET /avisos/cantidad-no-leidos` |

Las rutas de adjuntos las atiende un solo controlador con dos patrones: `/compras/{tipo:pedidos|recepciones}/{documentoId}/adjuntos` y `/compras/{documentoId}/adjuntos`, que es el de una compra. Por eso su parámetro se llama `{documentoId}` y no `{pedidoId}`, `{recepcionId}` o `{compraId}`. `AdjuntosServicio.entidad(tipo)` deja de aceptar las formas singulares.

### D6. Nombres de los parámetros
En las rutas anidadas, `{id}` pasa a `{empresaId}`, `{periodoId}`, `{recepcionId}` y similares. Solo cambia la documentación OpenAPI y el código: la URL que ve el cliente es la misma. En las rutas de un solo nivel (`/clientes/{id}`) se deja `{id}`.

### D7. Cómo se verifica
Las pruebas se actualizan con buscar y reemplazar guiado por las tablas de arriba. Al final, una búsqueda en `app/src/test` de cada ruta antigua no debe encontrar nada. Una prueba nueva recorre las rutas antiguas y espera 404. Otra recorre las nuevas y espera la misma respuesta que daban las antiguas.

## Risks / Trade-offs

- **[Ruta olvidada en una prueba]** → La suite completa falla con 404 en esa prueba, y la búsqueda de rutas antiguas lo detecta antes de correrla.
- **[Conflicto entre `/compras/{compraId}/adjuntos` y las rutas literales de compras]** → Spring da prioridad a los tramos literales (`pedidos`, `recepciones`), y una prueba lo cubre.
- **[El README desactualizado]** → La tarea de documentación revisa cada sección contra las tablas.

## Migration Plan

No hay migraciones de base de datos. Se despliega en una sola versión. Los tokens emitidos siguen siendo válidos porque solo cambian las rutas.

## Open Questions

Ninguna.
