package pe.gestion.pagos.pasarelas;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/** Implementaciones de {@link PasarelaPago} registradas como beans, por código. */
@Component
public class RegistroPasarelas {

    private final Map<String, PasarelaPago> porCodigo;

    RegistroPasarelas(List<PasarelaPago> pasarelas) {
        this.porCodigo = pasarelas.stream().collect(Collectors.toUnmodifiableMap(PasarelaPago::codigo,
                Function.identity()));
    }

    public Optional<PasarelaPago> pasarela(String codigo) {
        return Optional.ofNullable(codigo).map(porCodigo::get);
    }
}
