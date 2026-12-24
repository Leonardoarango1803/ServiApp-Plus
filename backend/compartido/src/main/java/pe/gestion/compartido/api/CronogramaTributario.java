package pe.gestion.compartido.api;

import java.time.LocalDate;
import java.util.Map;

/** Lectura del cronograma tributario de SUNAT cargado por la plataforma. Lo implementa plataforma. */
public interface CronogramaTributario {

    String MENSUAL = "MENSUAL";
    String ANUAL = "ANUAL";
    String BUEN_CONTRIBUYENTE = "BC";

    /**
     * Vencimientos de un grupo (último dígito del RUC o {@link #BUEN_CONTRIBUYENTE}) por período, entre dos períodos
     * inclusive ("YYYY-MM" en MENSUAL, "YYYY" en ANUAL). Los períodos sin cronograma no aparecen.
     */
    Map<String, LocalDate> vencimientos(String tipo, String grupo, String desde, String hasta);
}
