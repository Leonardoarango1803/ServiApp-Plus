# Plan de integración del frontend

> Borrador, 2026-12-27. El dueño aprobó el 2026-12-29 la tecnología y el primer cambio, `entrar-a-la-aplicacion`. El orden del resto todavía es una propuesta.

## De dónde partimos

- **Backend:** 605 rutas, con descripción automática en `/v3/api-docs`. Los permisos, los módulos contratados y el acceso por sede ya se controlan ahí.
- **Prototipos:** 17 diseños navegables, para escritorio y celular. Usan datos de ejemplo y no llaman al backend.
- **Aplicación real:** no existe todavía.

Los prototipos definen cómo se ve y se comporta cada pantalla, pero no se conectan tal cual: cada uno es una página suelta, sin sesión, sin manejo de errores y sin pruebas. Se vuelven a construir con piezas compartidas.

## Decisiones propuestas

| Tema | Propuesta | Por qué |
|---|---|---|
| Tecnología | React con TypeScript y Vite, en `frontend/` de este repositorio | Un cambio del backend y su pantalla se revisan juntos |
| Celular | La misma web, instalable en el teléfono | Los diseños ya cubren celular. Una app aparte duplicaría el trabajo |
| Conexión con el backend | Código generado desde `/v3/api-docs` | Si una ruta cambia, la pantalla deja de compilar en vez de fallar en la tienda. Unas pocas respuestas no tienen tipo y habrá que dárselo |
| Dirección | Web y API bajo el mismo dominio | El backend no acepta llamadas desde otro dominio, y así no hace falta abrirlo |
| Sesión | Mover el token de renovación a una cookie que la página no pueda leer | Hoy viaja en el cuerpo. Guardarlo en el navegador permitiría robarlo con un script malicioso. Requiere un cambio pequeño en el backend |
| Web pública y tienda | Aplicación separada de la interna, con las mismas piezas | Deben abrir rápido y aparecer en buscadores |

Vender sin internet queda fuera. Sin conexión, la pantalla lo avisa y conserva lo escrito.

## Etapas

Cada etapa termina en algo que se puede usar. Los cambios del backend van antes que la pantalla que los necesita.

| Etapa | Backend antes | Pantallas | Al terminar se puede |
|---|---|---|---|
| 1. Entrar | Sesión con cookie, `clave-temporal`, `recuperar-contrasena`, ver la invitación y logo en la lista de empresas | Base común, inicio de sesión | Entrar, elegir empresa y recuperar la contraseña |
| 2. Vender | `listar-ventas-y-buscar-para-vender`, `permisos-ventas-y-aviso-deuda`, `proteger-arqueo-y-fondo`, `crear-productos-sin-precio`, `permiso-costos-y-ganancia`, `ocultar-costo-en-inventario` | Inicio y menú, Productos y almacén, Ventas y caja | Abrir caja, vender, cobrar y cerrar. **Primera prueba en una tienda** |
| 3. Administrar | `exigir-finanzas-al-pagar-desde-cuenta`, `ocultar-deuda-de-proveedores`, `limitar-casos-por-responsable`, `cobrar-ultimo-mes-alquiler`, `inicio-por-rol-y-persona`, `tareas-y-agenda-del-inicio` | Facturación, Compras, Clientes y mesa de ayuda, Finanzas, Ajustes | Llevar el negocio completo |
| 4. Crecer | `margen-ventas-sin-costo`, `margen-reportes-sin-costo`, `cuadrar-stock-al-revertir-y-mudar`, `no-redondear-cantidades-del-inventario`, `separar-cese-y-acceso` | Personal, Reportes, Promociones, Simuladores, Tienda web, Pagos en línea, Gestión de empresas, Web pública | Vender por internet y ofrecer el sistema a otras empresas |

Las pantallas de Ventas y caja van en tres cambios:

1. `vender-y-cerrar-caja`: vender, cobrar, ver y anular ventas, abrir, mover dinero y cerrar.
2. Devoluciones, por cobrar, compras del personal, descuento a mano y cupones.
3. Fondo guardado, administrar cajas, total del día, cámara y ticket impreso.

Las de Productos y almacén también:

1. `crear-e-ingresar-productos`: lista, ficha, crear, fotos, precio, ingresar, pasar a la tienda, contar y movimientos.
2. Precios por lote, metas, traslados entre sedes, bajas y carga desde un archivo.
3. Plano del almacén, etiquetas, pérdidas y cámara.

Queda para después de la primera prueba: la venta en espera, que no tiene propuesta, y el cambio de productos, que espera la respuesta del contador.

## Tiempos

Son horas de trabajo del asistente, con pruebas incluidas. No cuentan tus revisiones ni la espera de terceros.

| Etapa | Backend | Pantallas | Total |
|---|---|---|---|
| 1. Entrar | | | **Terminada: unas 5 a 6 h**, de las 4,5 a 10 h estimadas |
| 2. Vender, hasta la **primera prueba en una tienda** | 3,5 a 6 h | 4,5 a 9 h | 8 a 15 h |
| 3. Administrar | 4 a 7 h | 5 a 12,5 h | 9 a 19,5 h |
| 4. Crecer | 3,5 a 6 h | 8 a 20 h | 11,5 a 26 h |
| **Lo que falta** | **11 a 19 h** | **17,5 a 41,5 h** | **28,5 a 60,5 h** |

Recalculado el 2026-12-31, al terminar la etapa 1.

- **Etapa 1, medida:** los cambios con hora de inicio y de subida tomaron entre 38 y 70 minutos cada uno, con pruebas, revisión de seguridad y correcciones. `pantallas-de-contrasena` no tiene medida completa y se cuenta como los demás.
- **Backend:** de 40 a 70 minutos por cambio. Antes se calculaba de 30 a 75. La etapa 4 ya no cuenta `corregir-planilla-simultanea`, que ya está hecho.
- **Pantallas, todavía supuesto:** de 1 a 2,5 horas por módulo, y hasta 4 para Ventas y caja. La etapa 1 tuvo pantallas pequeñas y no confirma lo que toma un módulo completo. Se vuelve a calcular al terminar Ventas y caja.
- **Fuera de la cuenta:** los fallos abiertos en GitHub que no figuran en las etapas, y los que aparezcan al conectar.

### Cómo se mide

Al cerrar cada cambio se anota una fila. Al terminar cada etapa se recalculan las demás con lo medido.

| Cambio | Etapa | Estimado | Trabajo real | Espera de aprobación | Fallos encontrados |
|---|---|---|---|---|---|
| `entrar-a-la-aplicacion` | 1. Entrar | 2,5 a 5 h de pantallas | Unos 45 min hasta lanzar la suite completa; falta la revisión de seguridad | Mismo día | 1 del contrato (83 nombres de datos se pisaban), corregido |
| `pantallas-de-contrasena` | 1. Entrar | Sin estimar aparte | Unos 10 min hasta las pruebas en verde, más la revisión de seguridad | Mismo día | 1: con la tienda en preparación, un cliente nuevo leía que no tenía acceso a ninguna empresa; corregido |
| `pantalla-de-invitacion` | 1. Entrar | Sin estimar aparte | Unos 20 min hasta las pruebas del navegador en verde, más la suite del backend | Mismo día | 1: la hora de los correos salía en UTC; corregido |
| `marca-en-lista-de-empresas` | 1. Entrar | Sin estimar aparte | Unos 15 min hasta las pruebas del navegador en verde, más la suite del backend | Mismo día | 0 |
| `entrada-a-gestion-de-empresas` | 1. Entrar | Sin estimar aparte | Unos 20 min hasta las pruebas del navegador en verde | Mismo día | 1: con la base de la tienda caída no se podía abrir Gestión ni salir; ahora se puede salir |
| `permisos-ventas-y-aviso-deuda` | 2. Vender | Sin estimar aparte | Unos 25 min hasta la suite del backend en verde, más la revisión de seguridad | Aprobada el 25; programada el 31 | 1: el aviso de deuda permitía averiguar un sueldo; corregido en `avisar-deuda-solo-al-registrar` |
| `proteger-arqueo-y-fondo` | 2. Vender | Sin estimar aparte | Sin medida completa | Aprobada el 25; programada el 31 | 2 de la revisión: un error permitía averiguar el efectivo esperado y el conteo de la encargada se lo mostraba al cajero; corregidos |
| `crear-productos-sin-precio` | 2. Vender | Sin estimar aparte | Sin medida completa | Aprobada el 25; programada el 31 | 1 de la revisión: revertir un ingreso sin costo inflaba el costo promedio; corregido |
| `permiso-costos-y-ganancia` | 2. Vender | Sin estimar aparte | Sin medida completa | Aprobada el 25; programada el 31 | 1 bajo de la revisión: un reporte dañado impedía ver la lista; corregido |
| `ocultar-costo-en-inventario` | 2. Vender | Sin estimar aparte | Sin medida completa | Aprobada y programada el 31 | 1 bajo de la revisión, de documentación; corregido |
| `listar-ventas-y-buscar-para-vender` | 2. Vender | Sin estimar aparte | Sin medida completa | Aprobada y programada el 1 de enero | 2 medios y 6 bajos de la revisión; 6 corregidos y 2 aceptados |
| `vender-y-cerrar-caja` | 2. Vender | Hasta 4 h para todo Ventas y caja, que ahora son tres cambios | Sin medida completa | Mismo día | 2 de las pruebas y 13 de la revisión (4 medios y 9 bajos); corregidos |
| `crear-e-ingresar-productos` | 2. Vender | De 1 a 2,5 h para todo Productos, que ahora son tres cambios | Sin medida completa | Aprobada y programada el 1 de enero | Las pruebas encontraron que las ventanas no enfocaban el campo correcto ni devolvían el foco; corregido. La revisión encontró 9 medios y 6 bajos; corregidos |

## Cuándo se da por terminada una pantalla

- Usa datos reales y respeta permisos, módulos y sedes.
- Muestra qué pasa al cargar, sin datos, sin internet, y con los errores del backend, incluidos `OPERACION_OCUPADA` y `EMPRESA_OCUPADA`.
- No repite un cobro ni una venta si se toca dos veces o se corta la conexión.
- Funciona en celular, escritorio, con teclado y con lector de códigos donde corresponda.
- Tiene una prueba de su recorrido principal en un navegador, contra el backend real.
- Se compara con su prototipo y pasa la revisión de seguridad.

## Qué depende de otros

| Qué | Quién | Se necesita en |
|---|---|---|
| Servidor, dominio y correo saliente | Dueño | Etapa 1 para recuperar contraseñas; etapa 2 para la prueba en tienda |
| Impresora de tickets y etiquetas | Dueño | Etapa 2 |
| Comprobante de un cambio de producto | Contador | Antes de programar los cambios |
| Cuenta con el proveedor de facturación | Dueño | Etapa 3 |
| Cuenta con la pasarela de pago y WhatsApp | Dueño | Etapas 3 y 4 |
| Términos y privacidad | Abogado | Etapa 4 |
