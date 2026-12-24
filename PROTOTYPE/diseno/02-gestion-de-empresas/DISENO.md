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
- **Ajustes** reúne equipo, parámetros y respaldos. Soporte solo ve respaldos y Ventas no ve la sección.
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
| Equipo y parámetros | Sí | No | No |

El acceso de soporte solo se muestra con el rol Soporte.

## Referencias

- [Backoffice de plataforma](../../escritorio/backoffice-plataforma/REFERENCIAS.md), n.º 1: cambio fluido entre tablero, lista y línea de tiempo.
- [Planes y precios](../../web-publica/planes-y-precios/REFERENCIAS.md), n.º 1: tres tarjetas de plan. No se usa el plan señuelo.

## Por definir

- **Accesos en el backend:** todavía no existen. Las propuestas están en `openspec/changes/clave-temporal/` y `openspec/changes/recuperar-contrasena/`, aprobadas y sin programar.
- La pantalla "Olvidé mi contraseña" está en [Inicio de sesión](../03-inicio-de-sesion/DISENO.md).
- Los parámetros que solo sirven como valor inicial de cada empresa (caja, precios, avisos) no están en Ajustes.
- Sin diseñar: módulos sueltos por empresa, cronograma tributario, pasarelas de pago y proveedores de facturación.
- Las rutas de marca dependen del cambio `marca-de-empresa` de OpenSpec.
