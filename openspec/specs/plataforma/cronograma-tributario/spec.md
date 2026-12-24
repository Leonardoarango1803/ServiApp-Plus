# plataforma/cronograma-tributario Specification

## Purpose

Guarda el cronograma de vencimientos que SUNAT publica cada año, mensual y anual, por último dígito del RUC y para buenos contribuyentes, para que todas las empresas calculen sus obligaciones tributarias con las mismas fechas.

## Requirements

### Requirement: Registro del cronograma de un período
Un operador de la plataforma SHALL registrar las fechas de vencimiento de un período con tipo MENSUAL (período YYYY-MM) o ANUAL (ejercicio YYYY). Cada período MUST traer una fecha para cada último dígito del RUC (0 a 9) y otra para los buenos contribuyentes, todas posteriores al cierre del período. Registrar otra vez un período reemplaza sus fechas y guarda quién y cuándo lo cambió.

#### Scenario: Período de enero
- **WHEN** el operador registra el período MENSUAL 2027-01 con fechas del 2027-02-12 (dígito 0) al 2027-02-25 (dígito 9) y el 2027-02-26 para buenos contribuyentes
- **THEN** el cronograma de 2027-01 queda con las once fechas

#### Scenario: Dígito faltante
- **WHEN** el operador registra el período MENSUAL 2027-02 sin la fecha del dígito 7
- **THEN** el sistema rechaza el registro con un error de validación que indica el dígito 7

#### Scenario: Fecha antes del cierre
- **WHEN** el operador registra para el período MENSUAL 2027-03 una fecha 2027-03-20
- **THEN** el sistema rechaza el registro con un error de validación

#### Scenario: Corrección de una fecha publicada
- **WHEN** SUNAT prorroga el dígito 3 de 2027-01 y el operador registra otra vez el período con la nueva fecha
- **THEN** el período queda con la fecha nueva y las empresas con RUC terminado en 3 ven ese vencimiento

### Requirement: Importación del cronograma anual
Un operador de la plataforma SHALL importar el cronograma de un año desde un archivo CSV con una fila por período (tipo, período y once fechas). La importación MUST validar todas las filas y registrar todo o nada, informando cada fila con error.

#### Scenario: Cronograma 2027 completo
- **WHEN** el operador importa un CSV con los doce períodos MENSUALES de 2027 y el ejercicio ANUAL 2026
- **THEN** el cronograma registra los trece períodos

#### Scenario: Fila con fecha inválida
- **WHEN** el CSV tiene una fecha "2027-13-01" en la fila 5
- **THEN** el sistema rechaza la importación sin registrar nada e indica la fila 5

### Requirement: Consulta del cronograma
Un operador de la plataforma SHALL consultar el cronograma por año, y los períodos MENSUALES y ANUALES aún sin cronograma hasta dos meses después de la fecha de consulta. Las empresas MUST leer el cronograma solo a través de su calendario tributario.

#### Scenario: Períodos por cargar
- **WHEN** el 2027-11-20 están cargados los períodos MENSUALES hasta 2027-10 y el ANUAL 2026
- **THEN** la consulta de pendientes lista los MENSUALES 2027-11, 2027-12 y 2028-01 y el ANUAL 2027

#### Scenario: Usuario de empresa
- **WHEN** un usuario de una empresa intenta registrar o consultar el cronograma de la plataforma
- **THEN** el sistema rechaza la solicitud con acceso denegado
