package pe.edu.utp.tickets.model;

import java.time.Duration;

// Cada prioridad tiene su acuerdo de nivel de servicio (SLA): el plazo máximo para resolver el ticket
public enum Priority {
    LOW(72),
    MEDIUM(24),
    HIGH(4);

    private final int slaHours;

    Priority(int slaHours) {
        this.slaHours = slaHours;
    }

    public int slaHours() {
        return slaHours;
    }

    public Duration sla() {
        return Duration.ofHours(slaHours);
    }
}
