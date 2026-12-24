package pe.gestion.compartido.api;

/** Mantenimiento de los saldos de clientes de la empresa del contexto actual. */
public interface SaldosClientes {

    /** Recalcula el saldo de cada cliente desde sus documentos por cobrar; devuelve cuántos se corrigieron. */
    int recalcular();
}
