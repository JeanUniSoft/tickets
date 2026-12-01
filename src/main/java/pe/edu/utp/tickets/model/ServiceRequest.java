package pe.edu.utp.tickets.model;

import java.math.BigDecimal;
import java.time.Instant;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import pe.edu.utp.tickets.exception.BusinessRuleException;

/**
 * Flujo 2 · Solicitud de requerimiento con aprobación.
 * El usuario pide algo (una laptop, una licencia, un acceso); la mesa de ayuda lo aprueba o lo rechaza.
 * Al aprobarse se genera un ticket que entra al flujo 1 de atención.
 */
@Entity
@Table(name = "service_requests")
public class ServiceRequest extends AuditableEntity {

    // Por encima de este monto el aprobador debe justificar su aprobación
    public static final BigDecimal COMMENT_REQUIRED_ABOVE = new BigDecimal("1500.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 1000)
    private String justification;

    @Column(name = "estimated_cost", nullable = false, precision = 10, scale = 2)
    private BigDecimal estimatedCost;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false, updatable = false)
    private User requester;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status;

    // Quién decidió (aprobó o rechazó), cuándo y con qué comentario
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approver_id")
    private User approver;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_comment", length = 1000)
    private String decisionComment;

    // Ticket generado al aprobar (null mientras no se apruebe)
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", unique = true)
    private Ticket ticket;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ServiceRequest() {
    }

    // Toda solicitud nace PENDING: el cliente no elige el estado
    public ServiceRequest(RequestType type, String title, String justification, BigDecimal estimatedCost,
            User requester) {
        this.type = type;
        this.title = title;
        this.justification = justification;
        this.estimatedCost = estimatedCost;
        this.requester = requester;
        this.status = RequestStatus.PENDING;
    }

    /** ¿El aprobador está obligado a dejar un comentario? (montos altos) */
    public boolean requiresApprovalComment() {
        return estimatedCost.compareTo(COMMENT_REQUIRED_ABOVE) > 0;
    }

    /** La mesa de ayuda aprueba: PENDING -> APPROVED. El ticket se enlaza después con linkTicket(). */
    public void approve(User approver, String comment, Instant now) {
        decide(RequestStatus.APPROVED, approver, comment, now);
    }

    /** La mesa de ayuda rechaza con motivo: PENDING -> REJECTED. */
    public void reject(User approver, String reason, Instant now) {
        decide(RequestStatus.REJECTED, approver, reason, now);
    }

    /** El solicitante la retira: PENDING -> CANCELLED. */
    public void cancel(Instant now) {
        decide(RequestStatus.CANCELLED, null, null, now);
    }

    public void linkTicket(Ticket generated) {
        if (status != RequestStatus.APPROVED) {
            throw new BusinessRuleException("Solo una solicitud aprobada genera un ticket");
        }
        this.ticket = generated;
    }

    private void decide(RequestStatus target, User decidedBy, String comment, Instant now) {
        if (status.isFinal()) {
            throw new BusinessRuleException("La solicitud " + id + " ya fue decidida: está " + status
                    + ". Solo se puede aprobar, rechazar o cancelar una solicitud PENDING");
        }
        this.status = target;
        this.approver = decidedBy;
        this.decisionComment = comment;
        this.decidedAt = now;
    }

    public boolean isRequestedBy(String username) {
        return requester.getUsername().equals(username);
    }

    public Long getId() {
        return id;
    }

    public RequestType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getJustification() {
        return justification;
    }

    public BigDecimal getEstimatedCost() {
        return estimatedCost;
    }

    public User getRequester() {
        return requester;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public User getApprover() {
        return approver;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionComment() {
        return decisionComment;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public Long getVersion() {
        return version;
    }
}
