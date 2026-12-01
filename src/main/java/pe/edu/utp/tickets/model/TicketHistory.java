package pe.edu.utp.tickets.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

// Trazabilidad: cada paso de los procesos deja una fila (quién, qué cambió y por qué).
// Es de solo inserción: nunca se edita ni se borra.
@Entity
@Table(name = "ticket_history")
public class TicketHistory extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private Ticket ticket;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TicketAction action;

    // null en el registro (el ticket no tenía estado antes)
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20, updatable = false)
    private TicketStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20, updatable = false)
    private TicketStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private User actor;

    @Column(length = 1000, updatable = false)
    private String note;

    protected TicketHistory() {
    }

    public TicketHistory(Ticket ticket, TicketAction action, TicketStatus fromStatus, User actor, String note) {
        this.ticket = ticket;
        this.action = action;
        this.fromStatus = fromStatus;
        this.toStatus = ticket.getStatus();
        this.actor = actor;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public TicketAction getAction() {
        return action;
    }

    public TicketStatus getFromStatus() {
        return fromStatus;
    }

    public TicketStatus getToStatus() {
        return toStatus;
    }

    public User getActor() {
        return actor;
    }

    public String getNote() {
        return note;
    }
}
