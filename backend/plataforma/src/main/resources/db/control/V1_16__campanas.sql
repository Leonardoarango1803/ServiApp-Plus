-- Campañas de fechas especiales: días de anticipación del aviso de una fecha especial sin campaña.
INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('DIAS_AVISO_FECHA_ESPECIAL', 'ENTERO', '21', FALSE,
     'Días antes de una fecha especial sin campaña en que aparece el aviso en la bandeja de pendientes');
