package pe.gestion.compartido.api;

import java.util.UUID;

/** Datos de identificación de la empresa actual, para documentos internos. Lo implementa plataforma. */
public interface EmpresaActual {

    record Datos(UUID id, String ruc, String razonSocial, boolean rucVerificado) {
        public Datos(UUID id, String ruc, String razonSocial) {
            this(id, ruc, razonSocial, false);
        }
    }

    Datos datos();
}
