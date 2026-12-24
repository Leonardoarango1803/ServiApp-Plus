package pe.gestion.compartido.persistencia;

import java.util.UUID;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

import pe.gestion.compartido.contexto.ContextoEmpresa;

/** Le dice a Hibernate qué empresa (base de datos) usar según el contexto del hilo. */
public class ResolutorEmpresaActual implements CurrentTenantIdentifierResolver<String> {

    public static final String NINGUNA = "NINGUNA";

    @Override
    public String resolveCurrentTenantIdentifier() {
        return ContextoEmpresa.actual().map(UUID::toString).orElse(NINGUNA);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }
}
