package pe.edu.utp.tickets.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pe.edu.utp.tickets.exception.BusinessRuleException;

/** Pruebas unitarias de las reglas de negocio que viven en la entidad (sin Spring ni base de datos). */
class TicketTest {

    private static final Instant T0 = Instant.parse("2026-12-01T13:00:00Z");

    private final Category hardware = new Category("Hardware", "Equipos");
    private final User ana = new User("ana", "HASH", "Ana Torres", "ana@tickets.pe");
    private final User carlos = new User("carlos", "HASH", "Carlos Ríos", "carlos@tickets.pe");
    private final User luis = new User("luis", "HASH", "Luis Paz", "luis@tickets.pe");

    private Ticket nuevo(Priority priority) {
        return new Ticket("Sin red", "No hay internet", priority, hardware, ana, T0);
    }

    @Test
    @DisplayName("UT-10 Flujo 2 (registro): la fecha límite depende de la prioridad (HIGH 4 h, MEDIUM 24 h, LOW 72 h)")
    void newTicket_dueDateFollowsSla() {
        assertThat(nuevo(Priority.HIGH).getDueAt()).isEqualTo(T0.plus(Duration.ofHours(4)));
        assertThat(nuevo(Priority.MEDIUM).getDueAt()).isEqualTo(T0.plus(Duration.ofHours(24)));
        assertThat(nuevo(Priority.LOW).getDueAt()).isEqualTo(T0.plus(Duration.ofHours(72)));
        assertThat(nuevo(Priority.LOW).getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    @DisplayName("UT-11 Flujo 2 (asignación): asignar un ticket OPEN lo pasa a IN_PROGRESS con su técnico")
    void assign_openTicket_movesToInProgress() {
        Ticket ticket = nuevo(Priority.HIGH);

        ticket.assignTo(carlos);

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.isAssignedTo("carlos")).isTrue();
    }

    @Test
    @DisplayName("UT-12 Flujo 2 (asignación): reasignar mantiene IN_PROGRESS; repetir el mismo técnico se rechaza")
    void reassign_keepsInProgress_sameAgentRejected() {
        Ticket ticket = nuevo(Priority.HIGH);
        ticket.assignTo(carlos);

        ticket.assignTo(luis);

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.isAssignedTo("luis")).isTrue();
        assertThatThrownBy(() -> ticket.assignTo(luis)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("UT-13 Flujo 2 (resolución): no se puede resolver un ticket que nadie está atendiendo (OPEN)")
    void resolve_openTicket_isRejected() {
        Ticket ticket = nuevo(Priority.HIGH);

        assertThatThrownBy(() -> ticket.resolve("Se cambió el cable", T0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("OPEN a RESOLVED");
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    @DisplayName("UT-14 Flujo 2 (resolución): rechazar la solución reabre el ticket y cuenta la reapertura")
    void reopen_resolvedTicket_backToInProgress() {
        Ticket ticket = nuevo(Priority.HIGH);
        ticket.assignTo(carlos);
        ticket.resolve("Se cambió el cable", T0.plusSeconds(60));

        ticket.reopen();

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.getReopenCount()).isEqualTo(1);
        assertThat(ticket.getResolvedAt()).isNull();
        assertThat(ticket.isAssignedTo("carlos")).isTrue();
    }

    @Test
    @DisplayName("UT-15 Un ticket CLOSED es final: no se reasigna ni se reabre")
    void closedTicket_isFinal() {
        Ticket ticket = nuevo(Priority.HIGH);
        ticket.assignTo(carlos);
        ticket.resolve("Se cambió el cable", T0.plusSeconds(60));
        ticket.close(T0.plusSeconds(120));

        assertThatThrownBy(() -> ticket.assignTo(luis)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(ticket::reopen).isInstanceOf(BusinessRuleException.class);
        assertThat(ticket.getClosedAt()).isEqualTo(T0.plusSeconds(120));
    }

    @Test
    @DisplayName("UT-16 SLA: pendiente y vencido = OVERDUE; resuelto a tiempo = MET; tarde = BREACHED")
    void slaStatus_dependsOnDueDate() {
        Ticket pendiente = nuevo(Priority.HIGH);
        assertThat(pendiente.slaStatus(T0.plus(Duration.ofHours(3)))).isEqualTo(SlaStatus.ON_TIME);
        assertThat(pendiente.slaStatus(T0.plus(Duration.ofHours(5)))).isEqualTo(SlaStatus.OVERDUE);

        Ticket aTiempo = nuevo(Priority.HIGH);
        aTiempo.assignTo(carlos);
        aTiempo.resolve("Listo", T0.plus(Duration.ofHours(2)));
        assertThat(aTiempo.slaStatus(T0.plus(Duration.ofDays(10)))).isEqualTo(SlaStatus.MET);

        Ticket tarde = nuevo(Priority.HIGH);
        tarde.assignTo(carlos);
        tarde.resolve("Listo", T0.plus(Duration.ofHours(6)));
        assertThat(tarde.slaStatus(T0.plus(Duration.ofDays(10)))).isEqualTo(SlaStatus.BREACHED);
    }
}
