package pe.edu.utp.tickets.model;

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
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import pe.edu.utp.tickets.exception.BusinessRuleException;

/**
 * Ticket de la mesa de ayuda. Las reglas de los procesos de negocio viven aquí (modelo rico):
 * el servicio orquesta (busca, valida permisos, guarda) y la entidad decide si el cambio es válido.
 */
@Entity
@Table(name = "tickets")
public class Ticket extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creator_id", nullable = false, updatable = false)
    private User creator;

    // Flujo 2 (asignación): técnico responsable (null mientras nadie lo atiende)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    // Flujo 2 (registro): fecha límite según el SLA de la prioridad
    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    // Flujo 2 (resolución): solución registrada por el técnico y fechas del cierre
    @Column(length = 1000)
    private String resolution;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount;

    // Bloqueo optimista: Hibernate suma 1 en cada UPDATE y rechaza el cambio si el número no coincide
    @Version
    @Column(nullable = false)
    private Long version;

    protected Ticket() {
    }

    public Ticket(String title, String description, Priority priority, Category category, User creator) {
        this(title, description, priority, category, creator, Instant.now());
    }

    // Todo ticket nace OPEN y con su fecha límite calculada: el cliente no decide ninguna de las dos
    public Ticket(String title, String description, Priority priority, Category category, User creator,
            Instant registeredAt) {
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.category = category;
        this.creator = creator;
        this.status = TicketStatus.OPEN;
        this.dueAt = registeredAt.plus(priority.sla());
    }

    // ───────── Flujo 2 (asignación): asignación y atención ─────────

    /** Asigna (o reasigna) el técnico. Si el ticket estaba OPEN, pasa a IN_PROGRESS. */
    public void assignTo(User agent) {
        if (!status.isPending()) {
            throw new BusinessRuleException("Solo se pueden asignar tickets OPEN o IN_PROGRESS; el ticket "
                    + id + " está " + status);
        }
        if (assignee != null && assignee.getUsername().equals(agent.getUsername())) {
            throw new BusinessRuleException("El ticket " + id + " ya está asignado a " + agent.getUsername());
        }
        this.assignee = agent;
        if (status == TicketStatus.OPEN) {
            moveTo(TicketStatus.IN_PROGRESS);
        }
    }

    // ───────── Flujo 2 (resolución): resolución y cierre con conformidad ─────────

    /** El técnico registra la solución: IN_PROGRESS -> RESOLVED. */
    public void resolve(String resolution, Instant now) {
        moveTo(TicketStatus.RESOLVED);
        this.resolution = resolution;
        this.resolvedAt = now;
    }

    /** El solicitante acepta la solución: RESOLVED -> CLOSED. */
    public void close(Instant now) {
        moveTo(TicketStatus.CLOSED);
        this.closedAt = now;
    }

    /** El solicitante rechaza la solución: RESOLVED -> IN_PROGRESS, vuelve al mismo técnico. */
    public void reopen() {
        moveTo(TicketStatus.IN_PROGRESS);
        this.resolvedAt = null;
        this.reopenCount++;
    }

    // Cambio directo de estado (operación del administrador). También respeta el ciclo de vida.
    public void changeStatus(TicketStatus newStatus, Instant now) {
        moveTo(newStatus);
        if (newStatus == TicketStatus.RESOLVED) {
            this.resolvedAt = now;
        } else if (newStatus == TicketStatus.CLOSED) {
            this.closedAt = now;
        }
    }

    private void moveTo(TicketStatus target) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleException("El ticket " + id + " no puede pasar de " + status + " a " + target
                    + ". Desde " + status + " solo se permite: " + (status.next().isEmpty() ? "ninguno (es final)" : status.next()));
        }
        this.status = target;
    }

    // ───────── Consultas ─────────

    public SlaStatus slaStatus(Instant now) {
        if (status.isPending()) {
            return now.isAfter(dueAt) ? SlaStatus.OVERDUE : SlaStatus.ON_TIME;
        }
        Instant finishedAt = resolvedAt != null ? resolvedAt : closedAt;
        return finishedAt != null && finishedAt.isAfter(dueAt) ? SlaStatus.BREACHED : SlaStatus.MET;
    }

    public boolean isAssignedTo(String username) {
        return assignee != null && assignee.getUsername().equals(username);
    }

    public boolean isCreatedBy(String username) {
        return creator.getUsername().equals(username);
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public Category getCategory() {
        return category;
    }

    public User getCreator() {
        return creator;
    }

    public User getAssignee() {
        return assignee;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public String getResolution() {
        return resolution;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public int getReopenCount() {
        return reopenCount;
    }

    public Long getVersion() {
        return version;
    }
}
