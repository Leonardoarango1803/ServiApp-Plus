## Why

Ya se puede entrar a la aplicación, pero ningún módulo tiene pantalla. Ventas y Caja son los que una tienda usa todo el día. Este cambio construye el recorrido completo de una jornada: abrir la caja, vender, cobrar y cerrar. Es lo que falta para probar en una tienda real, junto con Productos y almacén.

El prototipo de Ventas y caja tiene doce pantallas. Hacerlas todas de una vez atrasaría la prueba, y algunas esperan al backend. Se divide en tres cambios, y este es el primero.

## What Changes

**Vender**
- Buscar por nombre, código o categoría, y leer códigos con un lector conectado. Elegir talla y color en una tabla.
- Armar la venta con las promociones y el precio que calcula el backend.
- Elegir un cliente o registrar uno nuevo.
- Cobrar con los medios de pago de la empresa, dividir el pago y dejar una parte a cuenta. El vuelto se calcula en la pantalla.
- Pedir boleta o factura si la empresa factura.

**Ventas**
- Ver las ventas de hoy, filtrarlas, buscar una por su número y abrirla.
- Anular una venta, con motivo, si la persona tiene el permiso.

**Caja**
- Abrir la caja, registrar ingresos y egresos, y guardar dinero en el fondo.
- Cerrar: contar por billetes o escribir el total, comparar y decidir cuánto se guarda.

**En toda la aplicación**
- Elegir la sede, si la persona trabaja en más de una.

**Sin cambios en el backend.** Se usan las rutas que ya existen.

### Queda para el segundo cambio
- devolver productos;
- Por cobrar: cobrar deudas y anular cobros;
- vender a alguien del equipo, con su descuento o a su sueldo. Falta una ruta que dé al cajero solo los nombres;
- descuento a mano y cupones.

### Queda para el tercero
- el fondo guardado: sacar dinero, pasarlo entre apartados y ver adónde fue;
- agregar y renombrar cajas, y ver cierres anteriores;
- el formulario del total del día. Una sede que solo registra el total ya puede abrir y cerrar la caja, y el cierre arma su reporte;
- leer códigos con la cámara;
- imprimir el ticket, cuando se sepa qué impresora usa la tienda.

### Espera al backend o a una decisión
- ventas en espera, cambio de productos y efectivo fuera de caja.

## Capabilities

### New Capabilities
- `aplicacion/ventas`: vender, cobrar, ver las ventas del día y anularlas.
- `aplicacion/caja`: abrir, mover dinero, contar y cerrar.

### Modified Capabilities
- `aplicacion/marco`: elegir la sede en la que se trabaja.

## Impact

- `frontend/`: carpetas nuevas `modulos/ventas` y `modulos/caja`, selector de sede en la cabecera y pestañas del módulo. Sin dependencias nuevas.
- Backend: ninguno. La otra sesión trabaja ahí y no hay archivos en común.
- Documentación: `frontend/README.md`, `docs/PLAN-FRONTEND.md` y `DISENO.md` de Ventas y caja.
- Issues relacionados, que no se resuelven aquí: #72 (reenvíos en caja) y #78 (cantidades con decimales).
