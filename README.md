# ServiApp Plus

Sistema de gestión (ERP + CRM) para tiendas minoristas de pymes peruanas, ofrecido como servicio en la nube (SaaS). Cada empresa tiene su propia base de datos, que se crea sola al registrarse. Cada una contrata los módulos que necesita según su plan.

> Estado: backend funcional con 1300 pruebas automatizadas. La [aplicación web](frontend/README.md) ya permite entrar, aceptar una invitación, elegir empresa y ver el menú; sus módulos todavía no tienen pantalla.

## Qué resuelve

Una bodega, minimarket o tienda de ropa suele llevar sus ventas en un cuaderno, el stock de memoria y la caja en una hoja de cálculo. ServiApp Plus junta todo eso en un solo sistema:

- **Ventas y caja:**
  - reporte diario por medio de pago (efectivo, Yape, tarjeta, a cuenta) o venta detallada por producto;
  - apertura y cierre de caja con cuadre y fondo de guardado;
  - cuentas por cobrar.
- **Inventario:**
  - productos con variantes (talla, color) y almacenes con ubicaciones jerárquicas;
  - plano para un visor 3D;
  - kárdex, ingresos masivos por archivo y traslados entre sedes.
- **Compras y finanzas:**
  - proveedores, pedidos de compra y recepción de mercadería;
  - cuentas por pagar, cuentas de dinero (banco, billeteras, POS), préstamos, gastos fijos y alquileres.
- **Personal:** empleados, turnos, asistencia, adelantos y planilla.
- **Precios:** historial de precios, margen objetivo, precio sugerido, promociones por canal y cupones.
- **Facturación electrónica SUNAT:** boletas, facturas, notas de crédito, resúmenes diarios y bajas, a través de un proveedor OSE/PSE.
- **Canales digitales:**
  - tienda web pública por empresa con pedidos por WhatsApp o web;
  - pagos en línea;
  - mesa de ayuda omnicanal con tickets y métricas.
- **Decisiones:**
  - notificaciones tributarias según el cronograma de SUNAT;
  - simuladores de rentabilidad y de promociones;
  - reportes personalizados con descarga en Excel, CSV y PDF.
- **Plataforma:**
  - registro con prueba gratuita, planes y módulos contratables;
  - sedes con acceso por sede y backoffice para operadores;
  - auditoría, observabilidad, respaldos cifrados por empresa y exportación de datos.

## Arquitectura

```
                     ┌──────────────────────────────┐
  Cliente (web/app) ─┤  API REST  /api/v1/...        │  Spring Boot 3.5 · Java 21
                     │  JWT RS256 · RFC 7807         │  Spring Modulith (monolito modular)
                     └──────────────┬───────────────┘
                                    │
              ┌─────────────────────┴─────────────────────┐
              │                                           │
   ┌──────────▼──────────┐                  ┌─────────────▼─────────────┐
   │ Base de control     │                  │ Una base por empresa       │
   │ empresas, planes,   │                  │ emp_<id>: catálogo, stock, │
   │ cuentas, parámetros │                  │ ventas, caja, finanzas…    │
   └─────────────────────┘                  └───────────────────────────┘
```

- **Monolito modular.** Cada módulo Maven expone su API pública en su paquete raíz y oculta el resto. `ArquitecturaModulosTest` lo hace cumplir, así que cualquier módulo se puede separar en un servicio más adelante.
- **Una base de datos por empresa.** El aislamiento entre empresas no depende de un filtro en cada consulta. Flyway migra la base de control y cada base de empresa al arrancar y al aprovisionar.
- **Módulos contratables.** La base de control decide qué tiene contratado cada empresa. La empresa puede apagar un módulo pero no encender uno que no contrató. Un módulo apagado responde 403 y no aparece en el menú.

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| [`backend/`](backend/) | Proyecto Maven multi-módulo. Su [README](backend/README.md) detalla cada módulo, la configuración y las rutas |
| [`openspec/specs/`](openspec/specs/) | Especificación vigente del sistema: 71 capacidades con sus requisitos y escenarios |
| [`openspec/changes/archive/`](openspec/changes/archive/) | Historia de cada cambio: propuesta, diseño, tareas y deltas de spec |
| [`docs/`](docs/) | [Cómo se usa OpenSpec](docs/OPENSPEC.md) y el [registro de auditorías de seguridad](docs/seguridad/REGISTRO-AUDITORIA.md) |
| [`PROTOTYPE/`](PROTOTYPE/) | Bocetos y videos del prototipo visual |
| `THREAT-MODEL.md` | Borrador del modelo de amenazas (pendiente de revisión del dueño) |
| `CLAUDE.md` | Reglas para agentes de IA que trabajan en el repositorio |

### Módulos del backend

| Módulo | Contenido |
|---|---|
| `compartido` | Errores RFC 7807, contexto de empresa, seguridad común, límites de números, contratos entre módulos |
| `auth` | Login, JWT RS256, renovación rotativa, bloqueo por intentos, roles y usuarios por empresa |
| `plataforma` | Registro y aprovisionamiento, planes y módulos, parámetros, sedes, soporte, respaldos y auditoría |
| `tienda/catalogo` | Productos, categorías, variantes, códigos de barras, afectación al IGV |
| `tienda/almacenes` | Almacenes, ubicaciones jerárquicas y plano 3D |
| `tienda/inventario` | Movimientos, kárdex, ingreso masivo, traslados entre sedes, plano con stock |
| `tienda/ventas` | Ventas, clientes, devoluciones, anulaciones y cuentas por cobrar |
| `tienda/personal` | Puestos, empleados, turnos, asistencia, adelantos y planilla |
| `tienda/caja` | Cajas, sesiones, movimientos, cierre y fondo de guardado |
| `tienda/compras` | Proveedores, pedidos de compra, recepción y cuentas por pagar |
| `tienda/finanzas` | Cuentas de dinero, préstamos, gastos fijos y alquileres |
| `tienda/notificaciones` | Calendario tributario y avisos por correo y WhatsApp |
| `tienda/precios` | Precios, margen, promociones y cupones |
| `tienda/simuladores` | Rentabilidad, simuladores y escenarios |
| `tienda/reportes` | Reportes personalizados y exportación |
| `tienda/tiendaweb` | Tienda web pública, carrito y pedidos |
| `tienda/pagos` | Pasarelas, cobros, reembolsos y conciliación |
| `tienda/mesaayuda` | Canales, conversaciones, tickets y métricas |
| `tienda/facturacion` | Comprobantes electrónicos SUNAT vía OSE/PSE |
| `app` | Aplicación ejecutable (`gestion.jar`) y pruebas de integración |

## Cómo levantarlo

Requisitos: JDK 21+, Maven 3.9+ y PostgreSQL 15+ (o Docker).

1. Defina la clave de la base y levante PostgreSQL:

   ```powershell
   $env:BD_CLAVE = "<clave-local>"
   ```

   ```powershell
   docker compose -f backend/docker-compose.yml up -d
   ```

   Con el contenedor, defina también el usuario de la base:

   ```powershell
   $env:BD_USUARIO = "gestion"
   ```

2. Compile y arranque:

   ```powershell
   mvn -f backend/pom.xml -q -DskipTests install
   ```

   ```powershell
   java -jar backend/app/target/gestion.jar
   ```

3. Abra la documentación de la API en `http://localhost:8080/swagger-ui.html`.

Las variables de entorno opcionales (JWT, correo, WhatsApp, captcha, claves de cifrado de pagos, mesa de ayuda, facturación y respaldos) están explicadas en el [README del backend](backend/README.md). Sin ellas, el módulo correspondiente queda apagado o en modo de desarrollo.

## Pruebas

```powershell
mvn -f backend/pom.xml -o verify
```

La suite levanta un PostgreSQL embebido. Crea empresas reales con su propia base y recorre la API de punta a punta: 230 clases y 1300 pruebas, en más de una hora. Incluye pruebas de aislamiento entre empresas, de arquitectura de módulos, de convención de rutas y de documentación OpenAPI de cada ruta.

## Cómo se desarrolla

Cada cambio sigue el flujo de OpenSpec descrito en [docs/OPENSPEC.md](docs/OPENSPEC.md): propuesta, aprobación, implementación con pruebas, suite completa, revisión de seguridad, archivo y commit. Los pendientes se registran como issues.

Reglas del repositorio:

- **Sin coautoría de IA.** Ningún commit ni pull request atribuye autoría a Claude ni a otra IA. Lo hacen cumplir un hook de git y un workflow de GitHub. Para activar el hook en un clon nuevo:

  ```powershell
  git config core.hooksPath .githooks
  ```

- **Commits ordenados.** Conventional Commits en español, un commit por cambio de OpenSpec (ver [CLAUDE.md](CLAUDE.md)).

## Historia de cambios

| Fecha | Cambio | Qué agregó |
|---|---|---|
| 2026-12-10 | `fundacion-saas-nucleo-tienda` | Plataforma multi-empresa con base por empresa, autenticación, planes y módulos, parámetros, catálogo, almacenes, inventario, ventas y personal |
| 2026-12-11 | `caja-y-guardado` | Caja con apertura, cierre, cuadre y fondo de guardado |
| 2026-12-11 | `compras` | Proveedores, pedidos de compra, recepción y cuentas por pagar |
| 2026-12-11 | `cuentas-por-cobrar` | Ventas a cuenta, abonos y estado de cuenta del cliente |
| 2026-12-11 | `planilla` | Asistencia diaria, adelantos y planilla |
| 2026-12-12 | `cuentas-y-prestamos` | Cuentas de dinero, liquidación de tarjeta y préstamos |
| 2026-12-12 | `gastos-fijos-y-alquileres` | Gastos fijos programados, alquileres y subarriendos |
| 2026-12-14 | `backoffice-plataforma` | Administración de empresas, operadores, suscripciones y soporte |
| 2026-12-14 | `notificaciones-y-tributos` | Cronograma tributario SUNAT y avisos de vencimientos |
| 2026-12-14 | `precios-y-promociones` | Precios variables, precio sugerido, promociones y cupones |
| 2026-12-14 | `reportes-personalizados` | Fuentes de datos, reportes, gráficos y exportación |
| 2026-12-14 | `simuladores` | Rentabilidad, simuladores de precios y promociones |
| 2026-12-15 | `convencion-de-rutas` | Convención única de rutas REST |
| 2026-12-15 | `tienda-web` | Tienda pública, carrito y pedidos por WhatsApp y web |
| 2026-12-15 | `variantes-de-producto` | Modelos con atributos y variantes |
| 2026-12-16 | `pagos-en-linea` | Pasarelas, cobros, reembolsos y conciliación |
| 2026-12-16 | `promociones-por-canal` | Canal de la venta y promociones por canal |
| 2026-12-17 | `crm-mesa-de-ayuda` | Mesa de ayuda omnicanal con tickets |
| 2026-12-18 | `gestion-multi-sede` | Administración de sedes y acceso por sede |
| 2026-12-18 | `respaldo-y-exportacion-datos` | Respaldos cifrados, restauración, exportación y baja |
| 2026-12-22 | `auditoria-y-observabilidad` | Registro de auditoría por empresa y observabilidad |
| 2026-12-22 | `corregir-hallazgos-altos-seguridad` | Corrección de los hallazgos altos de la auditoría |
| 2026-12-22 | `corregir-hallazgos-medios-seguridad` | Corrección de los hallazgos medios |
| 2026-12-22 | `corregir-hallazgos-bajos-seguridad` | Corrección de los hallazgos bajos |
| 2026-12-23 | `acotar-numeros-en-solicitudes` | Límite común para los números decimales que llegan de un cliente |
| 2026-12-23 | `facturacion-electronica-sunat` | Comprobantes electrónicos SUNAT vía OSE/PSE |
| 2026-12-23 | `visor-3d-ubicaciones` | Plano de almacenes con stock para un visor 3D |
