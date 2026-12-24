# plataforma/almacenamiento-archivos Specification

## Purpose

Define dónde y con qué permisos guarda la plataforma en disco los respaldos, las exportaciones y los archivos de las empresas, para que otros usuarios o procesos del mismo servidor no puedan leerlos ni reemplazarlos.

## Requirements

### Requirement: Carpetas privadas del servicio
Las carpetas raíz de respaldos, exportaciones y archivos de las empresas, y las subcarpetas que el sistema crea en ellas, SHALL crearse con permiso de acceso solo para el usuario del servicio (0700). En un sistema de archivos sin permisos POSIX, el sistema SHALL omitir los permisos y registrar un aviso al arrancar.

#### Scenario: Carpeta creada por el sistema
- **WHEN** el sistema arranca en Linux con una carpeta de respaldos que todavía no existe
- **THEN** la crea con permiso 0700 y dueño el usuario del servicio

#### Scenario: Sistema de archivos sin permisos POSIX
- **WHEN** el sistema arranca en Windows con las carpetas por defecto
- **THEN** arranca, registra un aviso de que no pudo aplicar los permisos y guarda los archivos igual

### Requirement: Archivos privados del servicio
Cada archivo que el sistema escribe en esas carpetas, incluidos los temporales mientras se escriben, SHALL crearse con permiso de lectura y escritura solo para el usuario del servicio (0600).

#### Scenario: Exportación escrita en disco
- **WHEN** el sistema genera la exportación de datos de una empresa en Linux
- **THEN** el archivo, mientras se escribe y al terminar, tiene permiso 0600

### Requirement: Carpetas raíz comprobadas al arrancar
Al arrancar, el sistema MUST negarse a iniciar si una carpeta raíz de almacenamiento es un enlace simbólico o pertenece a otro usuario, con un error que nombre la carpeta y el problema. Si la carpeta es del usuario del servicio y permite acceso al grupo o a otros, el sistema SHALL dejarla en 0700 y registrar un aviso.

#### Scenario: Carpeta creada antes por otro usuario
- **WHEN** la carpeta de respaldos ya existe y pertenece a otro usuario del servidor
- **THEN** el sistema no arranca e informa que esa carpeta pertenece a otro usuario

#### Scenario: Carpeta reemplazada por un enlace
- **WHEN** la carpeta de archivos de las empresas es un enlace simbólico a otra ruta
- **THEN** el sistema no arranca e informa que la carpeta es un enlace simbólico

#### Scenario: Carpeta propia abierta a otros
- **WHEN** la carpeta de respaldos es del usuario del servicio y tiene permiso 0755, como la dejaba la versión anterior
- **THEN** el sistema la deja en 0700, registra un aviso y arranca
