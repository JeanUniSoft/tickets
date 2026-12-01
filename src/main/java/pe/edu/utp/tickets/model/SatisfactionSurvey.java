package pe.edu.utp.tickets.model;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import pe.edu.utp.tickets.exception.BusinessRuleException;

/**
 * Flujo 3 · Encuesta de satisfacción y seguimiento.
 * Cuando un ticket se cierra, su solicitante califica la atención (1 a 5). Una nota baja (1 o 2)
 * abre un seguimiento que la mesa de ayuda debe registrar.
 */
@Entity
@Table(name = "satisfaction_surveys")
public class SatisfactionSurvey extends AuditableEntity {

    public static final int LOW_RATING = 2;                       // 1 o 2: requiere seguimiento
    public static final Duration ANSWER_WINDOW = Duration.ofDays(7); // plazo para calificar tras el cierre

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Una encuesta por ticket (unique): no se puede calificar dos veces
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, unique = true, updatable = false)
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "respondent_id", nullable = false, updatable = false)
    private User respondent;

    // Técnico evaluado: el que atendió el ticket
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false, updatable = false)
    private User agent;

    @Column(nullable = false, updatable = false)
    private int rating;

    @Column(length = 1000, updatable = false)
    private String comment;

    @Column(name = "follow_up_required", nullable = false, updatable = false)
    private boolean followUpRequired;

    @Column(name = "follow_up_note", length = 1000)
    private String followUpNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "follow_up_by_id")
    private User followUpBy;

    @Column(name = "follow_up_at")
    private Instant followUpAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected SatisfactionSurvey() {
    }

    /**
     * El solicitante califica un ticket cerrado. Reglas de la entidad:
     * el ticket debe estar CLOSED y dentro de los 7 días posteriores al cierre.
     * (Que sea el creador y que no exista otra encuesta lo comprueba el servicio.)
     */
    public SatisfactionSurvey(Ticket ticket, User respondent, int rating, String comment, Instant now) {
        if (ticket.getStatus() != TicketStatus.CLOSED) {
            throw new BusinessRuleException("Solo se califican tickets cerrados; el ticket " + ticket.getId()
                    + " está " + ticket.getStatus());
        }
        if (ticket.getClosedAt() != null && now.isAfter(ticket.getClosedAt().plus(ANSWER_WINDOW))) {
            throw new BusinessRuleException("El plazo para calificar el ticket " + ticket.getId()
                    + " venció: se califica dentro de los 7 días posteriores al cierre");
        }
        this.ticket = ticket;
        this.respondent = respondent;
        this.agent = ticket.getAssignee();
        this.rating = rating;
        this.comment = comment;
        this.followUpRequired = rating <= LOW_RATING;
    }

    /** La mesa de ayuda registra el seguimiento de una calificación baja (una sola vez). */
    public void registerFollowUp(User admin, String note, Instant now) {
        if (!followUpRequired) {
            throw new BusinessRuleException("La encuesta " + id + " tiene nota " + rating
                    + ": solo las notas de 1 o 2 requieren seguimiento");
        }
        if (followUpAt != null) {
            throw new BusinessRuleException("La encuesta " + id + " ya tiene su seguimiento registrado");
        }
        this.followUpNote = note;
        this.followUpBy = admin;
        this.followUpAt = now;
    }

    public boolean isFollowUpPending() {
        return followUpRequired && followUpAt == null;
    }

    public Long getId() {
        return id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public User getRespondent() {
        return respondent;
    }

    public User getAgent() {
        return agent;
    }

    public int getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }

    public boolean isFollowUpRequired() {
        return followUpRequired;
    }

    public String getFollowUpNote() {
        return followUpNote;
    }

    public User getFollowUpBy() {
        return followUpBy;
    }

    public Instant getFollowUpAt() {
        return followUpAt;
    }

    public Long getVersion() {
        return version;
    }
}
