package pe.edu.utp.tickets.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pe.edu.utp.tickets.exception.BusinessRuleException;

/** Pruebas unitarias de las reglas de los flujos 1 y 3 que viven en las entidades (sin Spring ni base). */
class RequestAndSurveyRulesTest {

    private static final Instant T0 = Instant.parse("2026-12-01T13:00:00Z");

    private final User ana = new User("ana", "HASH", "Ana Torres", "ana@tickets.pe");
    private final User admin = new User("admin", "HASH", "Administrador", "admin@tickets.pe");
    private final User carlos = new User("carlos", "HASH", "Carlos Ríos", "carlos@tickets.pe");

    private ServiceRequest solicitud(String costo) {
        return new ServiceRequest(RequestType.EQUIPMENT, "Monitor", "Necesito un segundo monitor",
                new BigDecimal(costo), ana);
    }

    private Ticket cerradoEn(Instant closedAt) {
        Ticket ticket = new Ticket("Sin red", "No hay internet", Priority.HIGH,
                new Category("Redes", "Red"), ana, T0);
        ticket.assignTo(carlos);
        ticket.resolve("Se cambió el cable de red", closedAt);
        ticket.close(closedAt);
        return ticket;
    }

    @Test
    @DisplayName("UT-17 Flujo 1: la solicitud nace PENDING y pide comentario solo por encima de S/ 1 500")
    void newRequest_pendingAndCommentRule() {
        assertThat(solicitud("1500.00").getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(solicitud("1500.00").requiresApprovalComment()).isFalse();
        assertThat(solicitud("1500.01").requiresApprovalComment()).isTrue();
    }

    @Test
    @DisplayName("UT-18 Flujo 1: una solicitud decidida no se vuelve a decidir")
    void decidedRequest_cannotChange() {
        ServiceRequest request = solicitud("100.00");
        request.approve(admin, null, T0);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThatThrownBy(() -> request.reject(admin, "Ya no", T0)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> request.cancel(T0)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("UT-19 Flujo 1: solo una solicitud aprobada se enlaza a un ticket")
    void onlyApproved_linksTicket() {
        ServiceRequest request = solicitud("100.00");
        assertThatThrownBy(() -> request.linkTicket(cerradoEn(T0))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("UT-20 Flujo 3: la encuesta evalúa al técnico asignado y una nota 2 pide seguimiento")
    void survey_lowRating_requiresFollowUp() {
        SatisfactionSurvey survey = new SatisfactionSurvey(cerradoEn(T0), ana, 2, "Lento", T0.plusSeconds(60));

        assertThat(survey.getAgent()).isSameAs(carlos);
        assertThat(survey.isFollowUpPending()).isTrue();
        survey.registerFollowUp(admin, "Se habló con el técnico", T0.plusSeconds(120));
        assertThat(survey.isFollowUpPending()).isFalse();
    }

    @Test
    @DisplayName("UT-21 Flujo 3: una nota 4 no admite seguimiento")
    void survey_goodRating_noFollowUp() {
        SatisfactionSurvey survey = new SatisfactionSurvey(cerradoEn(T0), ana, 4, null, T0);
        assertThatThrownBy(() -> survey.registerFollowUp(admin, "Nada que hacer", T0))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("UT-22 Flujo 3: pasados 7 días del cierre ya no se puede calificar")
    void survey_afterWindow_isRejected() {
        Ticket ticket = cerradoEn(T0);
        assertThatThrownBy(() -> new SatisfactionSurvey(ticket, ana, 5, null, T0.plus(Duration.ofDays(8))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("7 días");
    }
}
