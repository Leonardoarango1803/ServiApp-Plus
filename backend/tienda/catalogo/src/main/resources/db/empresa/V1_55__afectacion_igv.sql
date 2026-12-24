-- Afectación al IGV de productos y modelos (los productos existentes quedan GRAVADO) y código SUNAT (catálogo 03) de
-- las unidades de medida de la empresa: por su código conocido y, si no, unidad de bienes (NIU).

ALTER TABLE producto ADD COLUMN afectacion_igv VARCHAR(10) NOT NULL DEFAULT 'GRAVADO'
    CHECK (afectacion_igv IN ('GRAVADO', 'EXONERADO', 'INAFECTO'));
ALTER TABLE modelo ADD COLUMN afectacion_igv VARCHAR(10) NOT NULL DEFAULT 'GRAVADO'
    CHECK (afectacion_igv IN ('GRAVADO', 'EXONERADO', 'INAFECTO'));

UPDATE lista_valor_item
   SET atributos = COALESCE(atributos, '{}'::jsonb) || jsonb_build_object('codigoSunat',
       CASE upper(codigo) WHEN 'UND' THEN 'NIU' WHEN 'UNIDAD' THEN 'NIU' WHEN 'KG' THEN 'KGM' WHEN 'KGM' THEN 'KGM'
                          WHEN 'LT' THEN 'LTR' WHEN 'LTR' THEN 'LTR' WHEN 'MT' THEN 'MTR' WHEN 'MTR' THEN 'MTR'
                          WHEN 'CAJA' THEN 'BX' WHEN 'PAQ' THEN 'PK' WHEN 'GR' THEN 'GRM' WHEN 'DOC' THEN 'DZN'
                          WHEN 'ZZ' THEN 'ZZ' ELSE 'NIU' END)
 WHERE lista = 'UNIDAD_MEDIDA' AND NOT (COALESCE(atributos, '{}'::jsonb) ? 'codigoSunat');
