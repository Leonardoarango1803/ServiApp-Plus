# Gestión de empresas

Sitio interno donde el equipo de ServiApp Plus maneja empresas, planes, pagos y marca. Abrir `index.html` en el navegador. Los datos son inventados, la fecha está fija en el 24 de diciembre de 2026 y nada se guarda al recargar.

El botón **Prototipo** cambia el rol y muestra la vista de celular. No es parte del producto.

## Decisiones

- **Mismo estilo que el inicio:** vidrio sobre paisaje, fondo según la hora y modo noche. No lleva la carga con logo porque es una herramienta interna.
- **La calle son los clientes.** Hay un local por empresa: el alto indica el plan, y las luces, el estado (abierta si está al día, ventanas apagadas en gracia, oscura si está detenida). Al tocar un local se abre su ficha.
- **Hoy** muestra primero lo que hay que atender, con la acción al lado.
- **Empresas** tiene tres vistas del mismo listado: tablero, lista y línea de tiempo. Las tarjetas del tablero no se arrastran porque el estado sale de los pagos y las fechas.
- **Registrar pago** calcula el monto y muestra qué fechas cubre antes de guardar. Si el monto es distinto, pide explicar por qué.
- **Marca:** el logo y el nombre comercial se ven en una vista previa de la carga y la cabecera. En prueba queda bloqueada y se ve ServiApp Plus.
- **Planes:** cada tarjeta dice cuántas empresas lo usan. Un cambio vale desde el siguiente período de cada una.
- **Primer acceso:** al registrar una empresa o sumar a alguien al equipo se elige entre enviar un enlace por correo, que nadie del equipo ve, o mostrar una clave temporal una sola vez. En ambos casos la persona crea su propia contraseña. Vence a las 72 horas.
- **Contraseña olvidada:** un administrador puede enviar un enlace para restablecerla al correo registrado. No ve el enlace.
- **Puesta en marcha:** cada empresa tiene un responsable. Un paso se puede omitir con motivo y retomar después.
- **Módulos aparte del plan:** cada uno tiene un precio al mes, que el administrador cambia en Planes. Al registrar un pago se suma al del plan, un precio por cada mes en que esté vigente, y se ve el detalle. Un módulo agregado a mitad del período se cobra desde el siguiente pago. La ficha separa lo que trae el plan de lo que se agregó. Si un módulo necesita otro, se agregan los dos y se avisa antes. Con fecha de fin se apaga solo ese día y sus datos se conservan. No se quita un módulo que otro necesita, y ninguno dura más que el que necesita.
- **Al pasar a un plan que ya trae el módulo,** deja de ser aparte. Si luego baja de plan, hay que agregarlo otra vez.
- **Módulo encendido sin contratar:** la ficha lo avisa a quien puede actuar, Administrador y Soporte.
- **Reglas:** son las que usa una empresa hasta que pone la suya. No es una copia al registrarse: un cambio rige en el momento para todas las que no tienen la propia, y la ventana dice cuántas son. El valor de cada una se ve igual en los Ajustes de la empresa.
- **Vencimientos de impuestos:** una fila por mes con sus fechas agrupadas por último dígito del RUC. Los meses que faltan, hasta dos después de hoy, salen también en Hoy. Se completan a mano o con un archivo CSV que se revisa entero: con una fila mal no se carga nada, y se dice qué fila y por qué.
- **Proveedores:** pasarelas de pago y facturación electrónica. Solo se encienden o se apagan. Al apagar, la ventana dice qué empresas lo usan y que lo ya iniciado sigue hasta terminar. Los simulados avisan que solo sirven para demostraciones.
- **Quién cambió cada parámetro** se ve en la misma ventana donde se cambia.
- **Ajustes** reúne equipo, parámetros, reglas, vencimientos, proveedores y respaldos. Soporte solo ve respaldos y Ventas no ve la sección.
- **Restaurar** pide motivo y escribir el RUC, y avisa que la empresa se detiene mientras dura.
- **Dar de baja** explica el plazo para retirar los datos y se puede revertir durante ese plazo. Una empresa eliminada solo aparece en la lista, con su registro mínimo.

## Roles

| Acción | Administrador | Ventas | Soporte |
|---|---|---|---|
| Ver empresas, pagos y planes | Sí | Sí | Sí |
| Registrar empresas y pagos, suspender, extender prueba, marca | Sí | Sí | No |
| Anular el último pago, crear y editar planes | Sí | No | No |
| Reintentar la creación de una empresa | Sí | No | Sí |
| Notas, capacitación y omitir pasos | Sí | Sí | Sí |
| Asignar responsable | Sí | Sí | No |
| Generar otro acceso y enviar enlace para restablecer | Sí | No | No |
| Ver y pedir respaldos | Sí | No | Sí |
| Restaurar y eliminar respaldos, dar de baja y revertir | Sí | No | No |
| Ver los módulos de una empresa | Sí | Sí | Sí |
| Agregar, quitar y poner fechas a módulos aparte del plan | Sí | No | No |
| Ver el aviso de módulo encendido sin contratar | Sí | No | Sí |
| Equipo, parámetros, reglas, vencimientos y proveedores | Sí | No | No |

El acceso de soporte solo se muestra con el rol Soporte.

## Referencias

- [Backoffice de plataforma](../../escritorio/backoffice-plataforma/REFERENCIAS.md), n.º 1: cambio fluido entre tablero, lista y línea de tiempo.
- [Planes y precios](../../web-publica/planes-y-precios/REFERENCIAS.md), n.º 1: tres tarjetas de plan. No se usa el plan señuelo.

## Por definir

- **En la aplicación web** ya funcionan la entrada, el menú según el rol y el cambio a una empresa (`openspec/changes/archive/2026-12-31-entrada-a-gestion-de-empresas`). Las secciones, y el contenido de Hoy, van en la etapa 4 del [plan](../../../docs/PLAN-FRONTEND.md).
- **Accesos en el backend:** el primer acceso ya existe (`openspec/changes/archive/2026-12-30-clave-temporal/`). La recuperación también (`openspec/changes/archive/2026-12-30-recuperar-contrasena`).
- La pantalla "Olvidé mi contraseña" está en [Inicio de sesión](../03-inicio-de-sesion/DISENO.md).
- Las rutas de marca dependen del cambio `marca-de-empresa` de OpenSpec.

## Falta en el backend

Módulos por empresa, vencimientos, pasarelas, proveedores y parámetros globales ya tienen sus rutas. Falta:

- **Historial de los parámetros globales:** se guarda, pero ninguna ruta lo entrega.
- **Cuántas empresas tienen su propia regla,** y qué empresas usan cada pasarela o proveedor, con lo que tienen en curso.
- **Precio de los módulos aparte:** no existe. Hay que guardarlo, sumarlo al monto esperado del pago y conservar en cada pago cuánto fue por el plan y cuánto por cada módulo.
- **Agregar juntos un módulo y los que necesita:** hoy se agregan de uno en uno.
- **Fechas entre módulos:** el servidor deja que un módulo termine antes que otro que lo necesita.
- **Mínimo y máximo** de la mayoría de las reglas.

## Datos inventados

"Pasarela de ejemplo", "Proveedor de ejemplo" todas las fechas de vencimiento y los precios de los módulos aparte son inventados. En el catálogo real solo existen la pasarela y el proveedor simulados.

## Fuera de alcance

Las propuestas originales dejaron fuera:

- Las pasarelas y los proveedores reales: cada uno se agrega programando su conexión, no desde esta pantalla.
- Que ServiApp Plus cobre por las empresas y les liquide, o cobre su mensualidad en línea.
- Enviar los comprobantes directo a SUNAT.
