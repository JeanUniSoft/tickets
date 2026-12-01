package pe.edu.utp.tickets.model;

// Situación del ticket frente a su fecha límite (dueAt)
public enum SlaStatus {
    ON_TIME,   // pendiente y todavía dentro del plazo
    OVERDUE,   // pendiente y el plazo ya venció
    MET,       // se resolvió antes de la fecha límite
    BREACHED   // se resolvió, pero después de la fecha límite
}
