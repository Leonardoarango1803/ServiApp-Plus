# plataforma/direccion-cliente Specification

## Purpose
Define cómo determina la plataforma la dirección IP del cliente de cada solicitud, detrás de un proxy confiable o sin él, y cómo la agrupa para los límites por dirección.

## Requirements

### Requirement: Dirección del cliente
La plataforma SHALL tomar como dirección del cliente la de la conexión, salvo cuando la conexión venga de un proxy confiable. La configuración de proxies confiables es una lista de direcciones o redes, vacía por defecto. Todos los límites por dirección IP, la verificación del captcha y la huella de IP de los pedidos MUST usar la dirección del cliente.

#### Scenario: Sin proxies confiables
- **WHEN** la lista de proxies confiables está vacía y llega una solicitud desde 203.0.113.7 con `X-Forwarded-For: 198.51.100.1`
- **THEN** la dirección del cliente es 203.0.113.7 y la cabecera no se usa

#### Scenario: Límites separados por cliente detrás del proxy
- **WHEN** detrás del proxy confiable, el cliente 198.51.100.1 agota el límite por IP del inicio de sesión
- **THEN** el cliente 198.51.100.2 sigue pudiendo iniciar sesión a través del mismo proxy

### Requirement: Cabecera reenviada solo desde proxies confiables
Cuando la conexión viene de un proxy confiable, la plataforma SHALL tomar de la cabecera `X-Forwarded-For` la última dirección que no sea un proxy confiable. La cabecera MUST ignorarse cuando la conexión no viene de un proxy confiable.

#### Scenario: Detrás del proxy confiable
- **WHEN** la lista de proxies confiables es `10.0.0.0/8` y llega una solicitud desde 10.0.0.5 con `X-Forwarded-For: 198.51.100.1`
- **THEN** la dirección del cliente es 198.51.100.1

#### Scenario: Cabecera falsificada por el cliente
- **WHEN** la lista de proxies confiables es `10.0.0.5` y el proxy recibe una solicitud de 198.51.100.1 que ya trae `X-Forwarded-For: 192.0.2.99`, de modo que llega `X-Forwarded-For: 192.0.2.99, 198.51.100.1`
- **THEN** la dirección del cliente es 198.51.100.1, la última que no es un proxy confiable

#### Scenario: Conexión directa con cabecera
- **WHEN** la lista de proxies confiables es `10.0.0.5` y una conexión directa desde 203.0.113.7 envía `X-Forwarded-For: 192.0.2.99`
- **THEN** la dirección del cliente es 203.0.113.7

### Requirement: Agrupación de direcciones IPv6 en los límites
Los límites por dirección IP SHALL contar juntas todas las direcciones IPv6 del mismo prefijo /64. Las direcciones IPv4 SHALL contarse una por una.

#### Scenario: Cambio de dirección dentro del mismo /64
- **WHEN** un cliente agota el límite de consultas de la tienda pública desde 2001:db8:1:2::10 y sigue desde 2001:db8:1:2::11
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` a la segunda dirección

#### Scenario: Otro prefijo IPv6
- **WHEN** ese cliente agotó su límite y llega una consulta desde 2001:db8:1:3::10
- **THEN** la consulta se atiende
