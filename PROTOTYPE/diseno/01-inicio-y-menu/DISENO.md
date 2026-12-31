# Inicio y menú

Prototipo navegable: abrir [index.html](index.html) en el navegador. Es un solo archivo, con datos de ejemplo. El botón "Prototipo" no es parte del producto: cambia el rol, el plan, el nombre y el logo, y repite la carga.

La primera propuesta ([version-1.html](version-1.html)) está **descartada**: los fondos neutros de color entero no van. Se conserva solo como historial.

## Idea

Interfaz espacial y minimalista: paneles de vidrio que flotan sobre un paisaje. El paisaje muestra el lugar de cada rol, con seis partes, y cada tarea hecha enciende una.

| Decisión | Referencia |
|---|---|
| Paisaje según la hora. El atardecer usa los colores del mediodía y solo baja el sol; de noche pasa a oscuro | [Planificador que cambia con el día](../../compartido/base-visual/REFERENCIAS.md) |
| Barra flotante con el avance y los accesos rápidos | [Planificador que cambia con el día](../../compartido/base-visual/REFERENCIAS.md) |
| Tarjetas que se agregan, quitan, ordenan y cambian de ancho | [Tablero configurable](../../escritorio/inicio/REFERENCIAS.md) |
| Menú flotante por áreas; los módulos salen en un panel al costado | [Barra lateral de cristal](../../compartido/navegacion/REFERENCIAS.md) |
| Aviso de mejora de plan, dentro de Ajustes | [Aviso de mejora de plan](../../escritorio/backoffice-plataforma/REFERENCIAS.md) |
| En celular, la acción habitual con botón grande | [Lo habitual primero](../../movil/inicio/REFERENCIAS.md) |
| Cada rol ve solo sus módulos | [Módulos según rol](../../escritorio/usuarios-y-roles/REFERENCIAS.md) |

## Inicio según el rol

Cada rol entra viendo lo que le toca hacer, no solo cifras. Debajo del saludo, "Empezar" abre la pantalla de la siguiente tarea.

| Rol | Paisaje | Lo primero que ve | Accesos |
|---|---|---|---|
| Administrador | Una calle con seis locales | Ventas de todas las sedes, cómo va cada una y lo que espera su visto bueno | Nueva venta, Recibir pedido, Registrar gasto |
| Cajero | Un mostrador con seis bolsas | Desde qué hora está abierta su caja, y los pedidos y mensajes que lo esperan | Nueva venta, Registrar cobro, Cerrar caja |
| Almacenero | Un estante con seis espacios | Lo que llega, lo que sale y lo que falta reponer | Recibir pedido, Nuevo traslado, Agregar producto |
| Encargado de sede | Su local, con seis ventanas y puertas | Las ventas de su sede, quién vino hoy y lo que falta reponer | Nueva venta, Marcar asistencia, Cerrar caja |
| Encargado de personal | Seis personas del equipo | Quién vino hoy y lo que falta resolver con el equipo | Marcar asistencia, Ver turnos, Invitar persona |
| Contadora | Seis archivadores | Los comprobantes por resolver, con su vencimiento, y el registro del mes | Registro del mes, Ver comprobantes, Ver reportes |
| Dos roles, como cajero y almacenero | El del primer rol que se le dio | El inicio de ese primer rol, con las tareas y los módulos de los dos | Los del primer rol |
| Rol propio de la empresa | La calle con seis locales | El resumen, las tareas y la agenda, con lo que permiten sus módulos | Los que permitan sus módulos |

**Quién lo arma:** hay tres capas.

1. El inicio original, que trae el sistema.
2. El de cada rol. Lo arma quien administra desde su perfil, en "Inicio de cada rol", viendo la pantalla y el menú de ese rol.
3. El de cada persona. Lo cambia con "Personalizar" y puede volver al de su rol.

El backend guarda las tres capas y el orden en que se dieron los roles (`GET /api/v1/inicio` y `/api/v1/roles/{rolId}/inicio`). Trae dos originales: el del Administrador y uno para los demás roles, con el resumen, las tareas, la agenda y los primeros accesos que permitan. Los inicios de cajero, almacenero, encargados y contadora de la tabla son ejemplos de lo que la empresa puede armar para cada rol: el sistema no los adivina por el nombre.

Cambiar el inicio de un rol no toca el de quien ya lo personalizó.

Quien tiene varios roles puede agregar a su inicio las tarjetas de todos.

## Marca según el plan (propuesta)

| Lugar | Plan pagado | Plan de prueba |
|---|---|---|
| Carga inicial | Logo y nombre de la empresa | Logo y nombre de ServiApp Plus |
| Cabecera, al centro | Nombre de la empresa | ServiApp Plus |
| Pie de página, a la derecha | Nada | "Hecho para usted por ServiApp Plus" |

- El logo solo sale en la carga. En la cabecera queda el nombre, para no competir con el menú y porque los logos tienen formas muy distintas.
- Una empresa que paga y no subió su logo ve solo su nombre.
- El nombre y el logo se configuran desde el sitio de [gestión de empresas](../02-gestion-de-empresas/DISENO.md).

## Avisos

La campana reúne lo que vence: por cobrar, proveedores, gastos fijos, alquileres, préstamos e impuestos. El servidor ya tiene todo esto en el módulo Notificaciones.

- Lo vencido va primero. Se filtra por tipo y cada aviso abre la pantalla donde se resuelve.
- Un aviso se marca como leído al abrirlo, o todos juntos. Quitarlo vale solo para esa persona, y vuelve si cambia su fecha o su monto.
- Cada quien ve los tipos que su rol permite y solo sus sedes. Quien no tiene ninguno, como la encargada de personal, no ve la campana.
- **Resumen de avisos**, en los ajustes de cada persona: por correo y por WhatsApp. Empiezan apagados. WhatsApp pide el número y aceptar los mensajes. Si no hay nada que avisar, no se envía.
- Quien administra elige la hora y con cuántos días avisa cada tipo, de 0 a 30. También ve los envíos de toda la empresa; los demás, solo los suyos.
- Sin el módulo Notificaciones no hay campana ni resumen. El prototipo no tiene ese plan.
- Los pedidos por llegar, los turnos y los comprobantes por enviar están en la Agenda y en las tarjetas, no en la campana.

## Carga inicial

1. Aparecen el logo y el nombre, al centro.
2. El logo se va y el nombre viaja a la cabecera.
3. La vista se descubre en círculo, las tarjetas entran en cascada y los números suben.

- Dura cerca de 2.7 segundos y se salta con un clic o una tecla.
- En el producto debe salir una vez, al iniciar sesión. El prototipo la repite cada vez que se abre.
- Al cambiar de sección solo entran las tarjetas, sin el logo.
- Si la persona pidió menos animación, el logo aparece quieto un momento y no hay movimiento.
- Referencia: [Apertura de vista](../../compartido/animaciones/REFERENCIAS.md).

## Qué se quitó de la primera propuesta

- El menú con todos los módulos a la vista: ahora son áreas.
- Las cuatro tarjetas de cifras: ahora es un panel con una cifra principal y tres secundarias.
- Los gráficos de ventas y de medios de pago: son tarjetas opcionales.
- El botón de modo oscuro: la noche es el tema oscuro.

## Reglas

- En Ajustes se decide si el paisaje cambia con la hora del equipo o queda fijo en un tema.
- Horas: mañana de 5 a 12, mediodía de 12 a 17, atardecer de 17 a 19 y noche el resto.
- El inicio se edita solo al tocar "Personalizar". Nada cambia hasta guardar.
- Cada tarjeta y cada acceso pertenece a un módulo: si la persona no tiene ese módulo, no los ve ni puede agregarlos.
- Hasta seis accesos rápidos. El primero es el principal y también el botón central en celular.
- Todo lo que se arrastra también se puede hacer con botones o con las flechas del teclado.
- El alto de la tarjeta depende de su contenido, para no cortar datos.
- El menú muestra solo los módulos con acceso efectivo. El backend los da en `modulos/disponibles`. Un área con un solo módulo entra directo.
- Una tarjeta nueva se ofrece solo a quien le sirve. "Esperan tu visto bueno", por ejemplo, es para quien administra.
- Quien trabaja en una sola sede ve esa sede y no la puede cambiar.
- Las tareas y la agenda se calculan de los otros módulos. No hay una lista aparte (`GET /api/v1/inicio/tareas` y `/api/v1/inicio/agenda`).
- Tocar una tarea abre su pantalla; no la marca. La tarea queda hecha cuando se hace el trabajo: la de abrir la caja, al abrirla. Una tarea cuyo módulo no guarda cuándo se terminó desaparece al terminarla en vez de quedar hecha.
- Cada persona ve las tareas que sus permisos le dejan hacer, en sus sedes. El paisaje se enciende en proporción a las hechas sobre el total.
- La agenda va de lunes a domingo. Lo vencido aparece hoy, marcado como vencido.
- El cajero no ve cuánto debe haber en su cajón. La encargada de sede sí.
- Todos los roles, menos Administrador, son ejemplos: el sistema solo crea el rol Administrador, y cada empresa define los demás.
- El menú flotante pasa a barra inferior desde 860 px de ancho.
- El vidrio se vuelve casi opaco si la persona pidió menos transparencia, y el movimiento se apaga si pidió menos animación.

## Por definir

- **Logo y nombre de la empresa:** el backend ya los guarda (`GET /api/v1/marca` y `GET /api/v1/marca/logo`). Falta conectarlos al construir la aplicación.
- **Pantallas de cada módulo:** Ventas y Caja abren [su diseño](../04-ventas-y-caja/DISENO.md); Inventario, Almacenes y Precios, [el suyo](../05-productos-y-almacen/DISENO.md); Compras, [el suyo](../06-compras/DISENO.md); Mesa de ayuda, [el suyo](../07-clientes-y-mesa-de-ayuda/DISENO.md); Finanzas, [el suyo](../08-finanzas/DISENO.md); Personal y Planilla, [el suyo](../09-personal-y-planilla/DISENO.md); Reportes, [el suyo](../10-reportes/DISENO.md); Facturación, [el suyo](../11-facturacion/DISENO.md); Tienda web, [el suyo](../13-tienda-web/DISENO.md); Simuladores, [el suyo](../14-simuladores/DISENO.md); Promociones, [el suyo](../15-promociones/DISENO.md); Pagos en línea, [el suyo](../16-pagos-en-linea/DISENO.md); y Ajustes, [el suyo](../12-ajustes/DISENO.md), que abre quien administra. El círculo del perfil abre los ajustes personales: el paisaje y las tarjetas del inicio. Quien está en Personal también ve ahí sus turnos, días y pagos. En los demás aparece un aviso de que aún no están diseñados.
