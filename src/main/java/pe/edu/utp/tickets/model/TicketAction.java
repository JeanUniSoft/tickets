package pe.edu.utp.tickets.model;

// Qué paso del proceso generó cada fila del historial
public enum TicketAction {
    CREATED,        // Flujo 2 (registro): registro
    ASSIGNED,       // Flujo 2 (asignación): asignación a un técnico
    REASSIGNED,     // Flujo 2 (asignación): cambio de técnico
    RESOLVED,       // Flujo 2 (resolución): el técnico registra la solución
    CLOSED,         // Flujo 2 (resolución): el solicitante acepta
    REOPENED,       // Flujo 2 (resolución): el solicitante rechaza
    STATUS_CHANGED, // cambio directo hecho por un administrador
    RATED,          // Flujo 3: el solicitante calificó la atención
    FOLLOWED_UP     // Flujo 3: la mesa de ayuda registró el seguimiento de una nota baja
}
