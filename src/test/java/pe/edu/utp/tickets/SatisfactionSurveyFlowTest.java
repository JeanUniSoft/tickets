package pe.edu.utp.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import pe.edu.utp.tickets.model.SatisfactionSurvey;
import pe.edu.utp.tickets.model.TicketAction;

/**
 * Flujo 3 · Encuesta de satisfacción y seguimiento (aplicación completa + H2).
 * Cada prueba indica entrada, salida esperada y verificación en la base de datos.
 */
@DisplayName("Flujo 3 · Encuesta de satisfacción y seguimiento")
class SatisfactionSurveyFlowTest extends BaseIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    // Lleva el ticket de ana hasta CLOSED, atendido por carlos
    private void cerrarTicket() {
        ticket.assignTo(carlos);
        ticket.resolve("Se reemplazó la fuente de poder", Instant.now());
        ticket.close(Instant.now());
        ticket = ticketRepository.saveAndFlush(ticket);
    }

    private SatisfactionSurvey encuestaBaja() {
        cerrarTicket();
        return surveyRepository.save(new SatisfactionSurvey(ticket, ana, 1, "Tardaron demasiado en venir",
                Instant.now()));
    }

    // Entrada:         ana califica con 5 su ticket cerrado
    // Salida esperada: 201, técnico evaluado carlos, sin seguimiento
    // Verificación:    la base guarda la encuesta y el historial tiene RATED
    @Test
    @DisplayName("CP-51 POST /tickets/{id}/survey califica un ticket cerrado y evalúa al técnico que lo atendió")
    void answer_closedTicket() throws Exception {
        cerrarTicket();

        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON)
                        .content("""
                                {"rating": 5, "comment": "Muy rápido"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.agent").value("carlos"))
                .andExpect(jsonPath("$.followUpRequired").value(false));

        assertThat(surveyRepository.existsByTicketId(ticket.getId())).isTrue();
        assertThat(historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()))
                .extracting(h -> h.getAction()).contains(TicketAction.RATED);
    }

    // Entrada:         ana intenta calificar su ticket OPEN
    // Salida esperada: 409 (solo tickets cerrados)
    @Test
    @DisplayName("CP-52 Calificar un ticket que no está cerrado devuelve 409")
    void answer_openTicket_returns409() throws Exception {
        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON)
                        .content("{\"rating\": 4}"))
                .andExpect(status().isConflict());

        assertThat(surveyRepository.count()).isZero();
    }

    // Entrada:         carlos (no es el solicitante) intenta calificar
    // Salida esperada: 403
    @Test
    @DisplayName("CP-53 Solo el solicitante califica (403 para otro usuario)")
    void answer_notCreator_returns403() throws Exception {
        cerrarTicket();

        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("carlos")).contentType(JSON)
                        .content("{\"rating\": 5}"))
                .andExpect(status().isForbidden());
    }

    // Entrada:         ana califica dos veces el mismo ticket
    // Salida esperada: la segunda vez 409
    // Verificación:    sigue habiendo 1 encuesta
    @Test
    @DisplayName("CP-54 La encuesta se responde una sola vez (409 la segunda)")
    void answer_twice_returns409() throws Exception {
        cerrarTicket();
        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON).content("{\"rating\": 4}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON).content("{\"rating\": 5}"))
                .andExpect(status().isConflict());

        assertThat(surveyRepository.count()).isEqualTo(1);
    }

    // Entrada:         nota 2 sin comentario; nota 7
    // Salida esperada: 400 en ambos casos
    @Test
    @DisplayName("CP-55 Nota baja sin comentario o nota fuera de 1..5 devuelve 400")
    void answer_invalid_returns400() throws Exception {
        cerrarTicket();

        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON).content("{\"rating\": 2}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON).content("{\"rating\": 7}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.rating").exists());

        assertThat(surveyRepository.count()).isZero();
    }

    // Entrada:         nota 1 con comentario
    // Salida esperada: 201 con seguimiento pendiente; aparece en GET /surveys?pending=true del admin
    @Test
    @DisplayName("CP-56 Una nota de 1 o 2 abre un seguimiento pendiente para la mesa de ayuda")
    void lowRating_opensFollowUp() throws Exception {
        cerrarTicket();

        mockMvc.perform(post(API + "/tickets/{id}/survey", ticket.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON)
                        .content("""
                                {"rating": 1, "comment": "Nadie me avisó que ya estaba listo"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.followUpRequired").value(true))
                .andExpect(jsonPath("$.followUpPending").value(true));

        mockMvc.perform(get(API + "/surveys?pending=true").header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rating").value(1));
    }

    // Entrada:         admin registra el seguimiento; luego intenta registrarlo otra vez
    // Salida esperada: 200 la primera; 409 la segunda
    // Verificación:    la base guarda nota, autor y fecha; el historial tiene FOLLOWED_UP
    @Test
    @DisplayName("CP-57 PUT /surveys/{id}/follow-up registra el seguimiento una sola vez")
    void followUp_once() throws Exception {
        SatisfactionSurvey encuesta = encuestaBaja();

        mockMvc.perform(put(API + "/surveys/{id}/follow-up", encuesta.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"note": "Llamé a Ana y se acordó avisar por correo al resolver"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followUpPending").value(false))
                .andExpect(jsonPath("$.followUpBy").value("admin"));

        mockMvc.perform(put(API + "/surveys/{id}/follow-up", encuesta.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"note": "Segundo intento de seguimiento"}
                                """))
                .andExpect(status().isConflict());

        SatisfactionSurvey guardada = surveyRepository.findById(encuesta.getId()).orElseThrow();
        assertThat(guardada.getFollowUpAt()).isNotNull();
        assertThat(historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()))
                .extracting(h -> h.getAction()).contains(TicketAction.FOLLOWED_UP);
    }

    // Entrada:         encuesta con nota 1 de carlos
    // Salida esperada: resumen: carlos, 1 encuesta, promedio 1.0, 1 nota baja; ana (USER) recibe 403
    @Test
    @DisplayName("CP-58 GET /surveys/summary calcula el promedio por técnico con JPQL")
    void summary_byAgent() throws Exception {
        encuestaBaja();

        mockMvc.perform(get(API + "/surveys/summary").header("Authorization", bearer("carlos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].agent").value("carlos"))
                .andExpect(jsonPath("$[0].surveys").value(1))
                .andExpect(jsonPath("$[0].average").value(1.0))
                .andExpect(jsonPath("$[0].lowRatings").value(1));
        mockMvc.perform(get(API + "/surveys/summary").header("Authorization", bearer("ana")))
                .andExpect(status().isForbidden());
    }

    // Entrada:         una encuesta; se pide size=500 y luego ?sort=rating
    // Salida esperada: el tamaño se limita a 100 (máximo global); el sort se rechaza con 400
    @Test
    @DisplayName("CP-60 GET /surveys está paginado: tamaño máximo 100 y orden fijo")
    void list_isPaginated() throws Exception {
        encuestaBaja();

        mockMvc.perform(get(API + "/surveys?page=0&size=500").header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get(API + "/surveys?sort=rating").header("Authorization", bearer("admin")))
                .andExpect(status().isBadRequest());
    }
}
