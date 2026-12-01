package pe.edu.utp.tickets.model;

import java.util.Set;

// Ciclo de vida del ticket. Cada estado sabe a cuáles puede pasar:
//   OPEN -> IN_PROGRESS -> RESOLVED -> CLOSED
//                  ^            |
//                  +------------+  (el solicitante rechaza la solución: se reabre)
public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    CLOSED;

    public Set<TicketStatus> next() {
        return switch (this) {
            case OPEN -> Set.of(IN_PROGRESS);
            case IN_PROGRESS -> Set.of(RESOLVED);
            case RESOLVED -> Set.of(CLOSED, IN_PROGRESS);
            case CLOSED -> Set.of();
        };
    }

    public boolean canMoveTo(TicketStatus target) {
        return next().contains(target);
    }

    // OPEN e IN_PROGRESS: el reloj del SLA sigue corriendo
    public boolean isPending() {
        return this == OPEN || this == IN_PROGRESS;
    }
}
