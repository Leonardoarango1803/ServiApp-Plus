## ADDED Requirements

### Requirement: Descarga acotada de adjuntos entrantes
La descarga de un adjunto entrante desde el proveedor SHALL usar un tiempo de espera de 10 segundos para conectar y de 30 segundos sin recibir datos. El sistema MUST dejar de leerla al pasar de 16 MB, aunque el proveedor no informe el tamaño, y tratarla como hoy trata un adjunto de más de 16 MB.

#### Scenario: Documento de 80 MB
- **WHEN** un cliente envía por WhatsApp un documento de 80 MB
- **THEN** el sistema deja de leerlo al pasar los 16 MB, no lo guarda y el mensaje queda en la conversación como cuando un adjunto pasa el tope

#### Scenario: Proveedor que no responde
- **WHEN** la descarga de un adjunto no recibe datos en 30 segundos
- **THEN** el sistema la corta y la trata como una descarga fallida
