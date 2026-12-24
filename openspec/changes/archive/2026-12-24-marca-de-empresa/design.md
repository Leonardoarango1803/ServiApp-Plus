# Design

## Context

- `plataforma.empresa` guarda la razón social y el plan. `plan.es_prueba` dice si el plan es de prueba.
- `AlmacenArchivos` guarda los archivos por empresa. `Imagenes.validar` comprueba formato, peso y medidas. `RespuestaImagen` arma la respuesta con `nosniff` y huella. La tienda web ya los usa para su logo.
- Los respaldos copian la base de la empresa y su carpeta de archivos. La restauración reemplaza ambas.
- `SincronizadorModulos` ya escribe en la base de una empresa desde la plataforma, con `ContextoEmpresa.ejecutarComo`.

## Goals / Non-Goals

**Goals:**
- Que la interfaz sepa con una sola consulta qué nombre, qué logo y qué pie mostrar.
- Que la regla del plan la decida el backend y no la interfaz.

**Non-Goals:**
- Que la empresa edite su propia marca, el logo antes del inicio de sesión, la marca en documentos y la tienda web.

## Decisions

### D1. La marca se guarda en la base de la empresa

Tabla `marca_empresa`, de una sola fila, con `nombre_comercial`, `logo_ruta`, `logo_tipo`, `logo_sha256` y `modificado_en`. La migración crea la fila vacía, y cada cambio la bloquea: dos operadores a la vez no se pisan ni dejan archivos sueltos.

El archivo del logo vive en la carpeta de la empresa, y la restauración reemplaza esa carpeta. Si la ruta quedara en la base de control, restaurar un respaldo antiguo la dejaría apuntando a un archivo que ya no existe. En la base de la empresa, la ruta y el archivo viajan juntos, y la exportación y la baja no necesitan cambios.

*Alternativa descartada:* columnas en `plataforma.empresa`. Es más simple de leer para los operadores, pero rompe la restauración.

### D2. El plan se lee al consultar

`GET /api/v1/marca` lee la suscripción vigente en la base de control y decide. No se copia el plan ni se borra la marca al cambiar de plan.

*Alternativa descartada:* un permiso o un módulo `MARCA` en los planes. Permitiría venderlo por separado, pero hoy la regla es solo pagado o de prueba.

### D3. El backend entrega el nombre del producto, no su logo

En la prueba responde "ServiApp Plus" y `propia` falso. El logo del producto es parte de la interfaz, igual que el texto del pie. El nombre es una constante en un solo lugar.

### D4. Rutas

| Ruta | Quién |
|---|---|
| `GET /api/v1/marca` y `/marca/logo` | Cualquier usuario de la empresa |
| `GET /api/v1/plataforma/empresas/{empresaId}/marca` y `/marca/logo` | Cualquier operador |
| `PUT /api/v1/plataforma/empresas/{empresaId}/marca` | ADMIN y VENTAS |
| `PUT` y `DELETE /api/v1/plataforma/empresas/{empresaId}/marca/logo` | ADMIN y VENTAS |

Las rutas de la empresa no exigen un módulo ni un permiso, porque la cabecera la ven todos.

### D5. Orden al guardar el logo

1. Comprobar la empresa, su plan y que su base esté disponible.
2. Validar la imagen.
3. Escribir el archivo y guardar la fila en una transacción de la empresa. Si falla, se borra el archivo nuevo.
4. Tras confirmar, borrar el archivo anterior y registrar el evento `MARCA`.

El historial está en otra base, así que no comparte la transacción. Si falla su registro, el cambio queda guardado, y el error va al log.

### D6. Sin SVG

Un SVG puede llevar código que se ejecuta en el navegador. Se aceptan los mismos formatos que en la tienda web. El prototipo acepta SVG solo para probar en local.

### D7. El logo se confirma en cada uso

`GET /api/v1/marca/logo` es la misma dirección para todas las empresas. Con una caché de una hora, un usuario de dos empresas vería el logo de la primera al cambiar a la segunda. Por eso la respuesta es privada y `no-cache`, con la huella como `ETag`: el navegador guarda la imagen y pregunta si sigue vigente.

## Risks / Trade-offs

- **[Restaurar devuelve la marca antigua]** → Es lo esperado de una restauración. El operador puede volver a subir el logo.
- **[Un nombre comercial que imite a otra empresa]** → Solo lo ponen operadores, queda en el historial y no aparece en documentos.
- **[Dos bases en cada consulta]** → Son dos lecturas por clave, y la interfaz pide la marca una vez por sesión. No se agrega caché.

## Migration Plan

- `V1_64__marca.sql` solo agrega una tabla con su fila sin marca. Las empresas existentes ven su razón social hasta que se configure su marca.
- Para volver atrás basta el código anterior: la tabla sobrante no estorba.

## Open Questions

- ¿La propia empresa podrá cambiar su marca más adelante? Si es así, basta agregar rutas con un permiso nuevo. La tabla no cambia.
