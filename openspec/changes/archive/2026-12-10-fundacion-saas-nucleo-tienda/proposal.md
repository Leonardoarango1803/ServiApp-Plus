# Proposal

## Why

Las pequeñas y medianas empresas comerciales en Perú (bodegas, ferreterías, tiendas multirubro, minimarkets) gestionan personal, inventario, almacenes y ventas con cuadernos, hojas de cálculo o sistemas aislados que no se adaptan a su tamaño ni a su forma de trabajar. Queremos ofrecer un producto SaaS con prueba gratuita, donde cada empresa reciba automáticamente su propia base de datos y solo los módulos que su plan incluye. Antes de construir los ~20 módulos del producto necesitamos una base de plataforma sólida (multi-empresa, autenticación, planes y módulos, parámetros) y un núcleo de tienda usable desde el primer día.

## What Changes

- Nueva **plataforma multi-empresa**: una base de datos de control central y una base de datos independiente por empresa, creada y migrada automáticamente al registrar la empresa.
- **Registro de empresas con plan de prueba** por tiempo limitado, cola de aprovisionamiento con prioridad y ciclo de vida de la empresa (pendiente, activa, suspendida, vencida).
- **Catálogo de módulos y planes** con modelo híbrido: la base de control define qué módulos tiene contratados cada empresa y la base de cada empresa guarda el estado ACTIVO (visible y funcional) de cada módulo. Un módulo solo funciona si está contratado y activo.
- **Autenticación** como componente propio (subcarpeta independiente) dentro del mismo despliegue del backend, preparada para separarse como servicio en el futuro; roles y permisos por empresa.
- **Parámetros reutilizables** con herencia global → empresa → sede (tasa de IGV, UIT, medios de pago, unidades de medida, etc.).
- **Núcleo de tienda**: catálogo de productos; almacenes (tienda, principal y secundarios) con ubicaciones jerárquicas configurables (zona, estante/góndola, nivel, posición) y búsqueda de dónde está un producto; movimientos de mercadería con kárdex e ingreso masivo rápido; ventas en dos modos (reporte diario total por medio de pago o venta detallada por unidad); personal con puestos y horarios.
- Todo se expone como servicio web (API REST). El frontend queda fuera de este cambio.

## Capabilities

### New Capabilities
- `plataforma/aprovisionamiento-empresas`: registro de empresas (RUC 10/20, rubro), plan de prueba, creación automática de la base de datos de cada empresa y su ciclo de vida.
- `plataforma/planes-modulos`: catálogo de módulos, planes, contratación de módulos por empresa y regla de acceso efectivo (contratado en control Y activo en la empresa).
- `plataforma/autenticacion`: inicio de sesión, tokens, selección de empresa, roles, permisos y protección contra fuerza bruta.
- `plataforma/parametros`: parámetros globales y por empresa/sede con herencia y listas de valores reutilizables.
- `tienda/catalogo-productos`: productos, categorías, unidades de medida, códigos de barras, costo y precio base.
- `tienda/almacenes-ubicaciones`: almacenes, jerarquía configurable de ubicaciones, stock por ubicación y localización de productos.
- `tienda/movimientos-inventario`: ingresos, salidas, transferencias, ajustes, kárdex e ingreso masivo.
- `tienda/ventas`: registro de ventas en modo reporte diario o detallado por unidad, medios de pago y anulaciones.
- `tienda/personal`: empleados, puestos con remuneración base, horarios y turnos.

### Modified Capabilities
- Ninguna (proyecto nuevo, sin specs existentes).

## Impact

- **Código**: nuevo backend Spring Boot (Java 21, Maven multi-módulo) con módulos `auth`, `plataforma`, `tienda` y `compartido` en un solo despliegue.
- **Datos**: PostgreSQL con una base de control y una base por empresa; migraciones versionadas para ambas.
- **APIs**: nueva API REST documentada con OpenAPI; todas las rutas de negocio requieren token con empresa y verifican el módulo.
- **Operación**: el servidor de base de datos debe permitir crear bases desde la aplicación; se necesita monitoreo de aprovisionamiento y de migraciones por empresa.

## Supuestos

- Artefactos y nomenclatura de dominio en español; moneda PEN; zona horaria America/Lima.
- Un mismo usuario puede pertenecer a varias empresas y elige con cuál trabajar.
- Una empresa puede tener una o más sedes; en este cambio la sede se usa como alcance de parámetros y almacenes, sin gestión avanzada de multi-sede.

## Fuera de alcance (hoja de ruta de cambios posteriores)

- Planilla: pagos al personal según puesto, adelantos a trabajadores y clientes.
- Finanzas: deudas y préstamos (bancos y personas, con interés porcentual o montos fijos), gastos diarios, servicios básicos, alquileres cobrados y pagados (incluye subdivisión de local propio).
- Notificaciones: calendario tributario según RUC 10/20 y último dígito, recordatorios de servicios y alquileres.
- Compras: listas de compra para reventa, sugerencia de reposición, proveedores.
- Precios y promociones: precios variables, recomendación de precio sobre el costo, promociones por feriados, cupones y códigos de descuento para venta minorista.
- Simuladores de rentabilidad de productos y de propuestas de promociones.
- Reportes con formatos personalizados.
- Visor 3D de ubicaciones (este cambio deja preparadas las coordenadas).
- Tienda web con pedido por WhatsApp (correlativo único, protección antiabuso: límites por IP/teléfono, captcha, cola).
- CRM de mesa de ayuda omnicanal (WhatsApp y otros canales).
- Portal de implementación y backoffice de configuración de planes.
- Facturación electrónica SUNAT (boletas y facturas) — visión, no misión.

Recomendaciones complementarias para la hoja de ruta: clientes y cuentas por cobrar, cierre y arqueo de caja, gestión multi-sede completa, respaldo y exportación de datos por empresa, auditoría consultable y observabilidad por empresa.
