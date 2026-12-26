-- Cambio proteger-reversion-chat-y-avisos (#19): el teléfono que escribe un visitante del chat web no está
-- verificado y no identifica al contacto. Se guarda aparte, sin índice único.
ALTER TABLE contacto_atencion ADD COLUMN telefono_declarado VARCHAR(20);

-- Contactos que solo tienen conversaciones del chat web: su teléfono pasa a sin verificar, para que un WhatsApp
-- de ese número cree o use su propio contacto. El vínculo con el cliente queda como está.
UPDATE contacto_atencion ct
SET telefono_declarado = ct.telefono, telefono = NULL
WHERE ct.telefono IS NOT NULL
  AND EXISTS (SELECT 1 FROM conversacion c WHERE c.contacto_id = ct.id)
  AND NOT EXISTS (SELECT 1 FROM conversacion c JOIN canal_atencion ca ON ca.id = c.canal_id
                  WHERE c.contacto_id = ct.id AND ca.tipo <> 'CHAT_WEB');
