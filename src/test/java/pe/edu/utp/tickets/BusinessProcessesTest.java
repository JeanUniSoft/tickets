package pe.edu.utp.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import pe.edu.utp.tickets.model.Category;
import pe.edu.utp.tickets.model.Role;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.model.User;

/**
 * Pruebas de integración de los pasos del flujo 1 (atención del ticket) (aplicación completa + H2).
 * Cada prueba indica entrada, salida esperada y verificación en la base de datos.
 */
class BusinessProcessesTest extends BaseIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    // ───────── utilidades: llevan el ticket de ana al estado que necesita cada prueba ─────────

    private Ticket enAtencionPorCarlos() {
        ticket.assignTo(carlos);
        ticket = ticketRepository.saveAndFlush(ticket);       // versión 1
        return ticket;
    }

    private Ticket resueltoPorCarlos() {
        enAtencionPorCarlos();
        ticket.resolve("Se reemplazó la fuente de poder", Instant.now());
        ticket = ticketRepository.saveAndFlush(ticket);       // versión 2
        return ticket;
    }

    private Ticket enBase() {
        return ticketRepository.findById(ticket.getId()).orElseThrow();
    }

    private User otroTecnico() {
        Role agent = roleRepository.findByName("ROLE_AGENT").orElseThrow();
        User luis = new User("luis", passwordEncoder.encode("luis123"), "Luis Paz", "luis@tickets.pe");
        luis.addRole(agent);
        return userRepository.save(luis);
    }

    // ═════════════════ Flujo 1 (registro): registro de ticket con SLA ═════════════════
    @Nested
    @DisplayName("Flujo 1 · Registro de ticket con SLA")
    class Registro {

        // Entrada:         token de ana + ticket HIGH válido
        // Salida esperada: 201, OPEN, fecha límite = registro + 4 h, SLA ON_TIME
        // Verificación:    la base guarda dueAt a 4 h y el historial tiene la fila CREATED de ana
        @Test
        @DisplayName("CP-22 POST /tickets HIGH calcula la fecha límite (4 h) y registra el historial")
        void create_high_setsDueDateAndHistory() throws Exception {
            String body = mockMvc.perform(post(API + "/tickets").header("Authorization", bearer("ana"))
                            .contentType(JSON)
                            .content("""
                                    {"title": "Servidor caído", "description": "No responde el ERP",
                                     "priority": "HIGH", "categoryId": %d}
                                    """.formatted(hardware.getId())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("OPEN"))
                    .andExpect(jsonPath("$.dueAt").isNotEmpty())
                    .andExpect(jsonPath("$.slaStatus").value("ON_TIME"))
                    .andExpect(jsonPath("$.assignee").doesNotExist())
                    .andReturn().getResponse().getContentAsString();

            long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
            Ticket creado = ticketRepository.findById(id).orElseThrow();
            Duration plazo = Duration.between(creado.getCreatedAt(), creado.getDueAt());
            assertThat(plazo).isBetween(Duration.ofMinutes(239), Duration.ofMinutes(241));

            var historial = historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(id);
            assertThat(historial).hasSize(1);
            assertThat(historial.get(0).getAction()).isEqualTo(TicketAction.CREATED);
            assertThat(historial.get(0).getActor().getUsername()).isEqualTo("ana");
        }

        // Entrada:         token de ana + categoría desactivada
        // Salida esperada: 400 con el motivo
        // Verificación:    la base sigue con 1 ticket
        @Test
        @DisplayName("CP-23 POST /tickets con una categoría desactivada devuelve 400 y no guarda nada")
        void create_inactiveCategory_returns400() throws Exception {
            Category antigua = new Category("Fax", "Equipos de fax");
            antigua.deactivate();
            antigua = categoryRepository.save(antigua);

            mockMvc.perform(post(API + "/tickets").header("Authorization", bearer("ana"))
                            .contentType(JSON)
                            .content("""
                                    {"title": "Fax sin papel", "description": "No imprime",
                                     "priority": "LOW", "categoryId": %d}
                                    """.formatted(antigua.getId())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("La categoría Fax está desactivada y ya no recibe tickets"));

            assertThat(ticketRepository.count()).isEqualTo(1);
        }
    }

    // ═════════════════ Flujo 1 (asignación): asignación y atención ═════════════════
    @Nested
    @DisplayName("Flujo 1 · Asignación y atención")
    class Asignacion {

        // Entrada:         token de admin + técnico carlos + versión 0
        // Salida esperada: 200, IN_PROGRESS, asignado a carlos, versión 1
        // Verificación:    la base lo guarda así y el historial tiene ASSIGNED hecho por admin
        @Test
        @DisplayName("CP-24 PUT /tickets/{id}/assignment como ADMIN asigna al técnico y pasa a IN_PROGRESS")
        void assign_asAdmin_movesToInProgress() throws Exception {
            mockMvc.perform(put(API + "/tickets/{id}/assignment", ticket.getId())
                            .header("Authorization", bearer("admin")).contentType(JSON)
                            .content("""
                                    {"assigneeId": %d, "version": 0}
                                    """.formatted(carlos.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.assignee").value("carlos"))
                    .andExpect(jsonPath("$.version").value(1));

            assertThat(enBase().isAssignedTo("carlos")).isTrue();
            var historial = historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
            assertThat(historial).extracting(h -> h.getAction()).containsExactly(TicketAction.ASSIGNED);
            assertThat(historial.get(0).getActor().getUsername()).isEqualTo("admin");
        }

        // Entrada:         token de admin + ana (solicitante, no técnico)
        // Salida esperada: 400
        // Verificación:    el ticket sigue OPEN y sin técnico
        @Test
        @DisplayName("CP-25 PUT /tickets/{id}/assignment a un usuario que no es técnico devuelve 400")
        void assign_toNonAgent_returns400() throws Exception {
            mockMvc.perform(put(API + "/tickets/{id}/assignment", ticket.getId())
                            .header("Authorization", bearer("admin")).contentType(JSON)
                            .content("""
                                    {"assigneeId": %d, "version": 0}
                                    """.formatted(ana.getId())))
                    .andExpect(status().isBadRequest());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.OPEN);
            assertThat(enBase().getAssignee()).isNull();
        }

        // Entrada:         token de ana (USER)
        // Salida esperada: 403: solo la mesa de ayuda asigna
        // Verificación:    el ticket sigue OPEN
        @Test
        @DisplayName("CP-26 PUT /tickets/{id}/assignment como USER devuelve 403")
        void assign_asUser_returns403() throws Exception {
            mockMvc.perform(put(API + "/tickets/{id}/assignment", ticket.getId())
                            .header("Authorization", bearer("ana")).contentType(JSON)
                            .content("""
                                    {"assigneeId": %d, "version": 0}
                                    """.formatted(carlos.getId())))
                    .andExpect(status().isForbidden());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.OPEN);
        }

        // Entrada:         token de carlos + mine=true (hay 1 ticket suyo y 1 sin asignar)
        // Salida esperada: 200 y solo su ticket
        // Verificación:    totalElements = 1 y el asignado es carlos
        @Test
        @DisplayName("CP-27 GET /tickets?mine=true devuelve solo la bandeja del técnico")
        void myQueue_onlyAssignedTickets() throws Exception {
            enAtencionPorCarlos();
            ticketRepository.save(new Ticket("Mouse roto", "No hace clic",
                    pe.edu.utp.tickets.model.Priority.LOW, hardware, ana));

            mockMvc.perform(get(API + "/tickets").param("mine", "true").header("Authorization", bearer("carlos")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].assignee").value("carlos"));
        }

        // Entrada:         token de admin + ticket ya CLOSED
        // Salida esperada: 409 (regla de negocio): un ticket cerrado no se asigna
        // Verificación:    sigue CLOSED
        @Test
        @DisplayName("CP-28 PUT /tickets/{id}/assignment sobre un ticket CLOSED devuelve 409")
        void assign_closedTicket_returns409() throws Exception {
            resueltoPorCarlos();
            ticket.close(Instant.now());
            ticket = ticketRepository.saveAndFlush(ticket);
            User luis = otroTecnico();

            mockMvc.perform(put(API + "/tickets/{id}/assignment", ticket.getId())
                            .header("Authorization", bearer("admin")).contentType(JSON)
                            .content("""
                                    {"assigneeId": %d, "version": %d}
                                    """.formatted(luis.getId(), ticket.getVersion())))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value("Regla de negocio"));

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.CLOSED);
        }
    }

    // ═════════════════ Flujo 1 (resolución): resolución y cierre con conformidad ═════════════════
    @Nested
    @DisplayName("Flujo 1 · Resolución y cierre con conformidad")
    class Resolucion {

        // Entrada:         token de carlos (técnico asignado) + solución + versión 1
        // Salida esperada: 200, RESOLVED, con la solución y la fecha de resolución
        // Verificación:    la base guarda la solución
        @Test
        @DisplayName("CP-29 PUT /tickets/{id}/resolution del técnico asignado deja el ticket RESOLVED")
        void resolve_byAssignedAgent_returns200() throws Exception {
            enAtencionPorCarlos();

            mockMvc.perform(put(API + "/tickets/{id}/resolution", ticket.getId())
                            .header("Authorization", bearer("carlos")).contentType(JSON)
                            .content("""
                                    {"resolution": "Se reemplazó la fuente de poder", "version": 1}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("RESOLVED"))
                    .andExpect(jsonPath("$.resolution").value("Se reemplazó la fuente de poder"))
                    .andExpect(jsonPath("$.resolvedAt").isNotEmpty())
                    .andExpect(jsonPath("$.slaStatus").value("MET"));

            assertThat(enBase().getResolution()).isEqualTo("Se reemplazó la fuente de poder");
        }

        // Entrada:         token de luis (técnico, pero NO asignado)
        // Salida esperada: 403
        // Verificación:    el ticket sigue IN_PROGRESS
        @Test
        @DisplayName("CP-30 PUT /tickets/{id}/resolution de otro técnico devuelve 403")
        void resolve_byOtherAgent_returns403() throws Exception {
            enAtencionPorCarlos();
            otroTecnico();

            mockMvc.perform(put(API + "/tickets/{id}/resolution", ticket.getId())
                            .header("Authorization", bearer("luis")).contentType(JSON)
                            .content("""
                                    {"resolution": "Lo arreglé yo sin estar asignado", "version": 1}
                                    """))
                    .andExpect(status().isForbidden());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        }

        // Entrada:         token de admin + ticket OPEN (nadie lo atiende)
        // Salida esperada: 409: primero hay que asignarlo
        // Verificación:    sigue OPEN
        @Test
        @DisplayName("CP-31 PUT /tickets/{id}/resolution de un ticket OPEN devuelve 409")
        void resolve_openTicket_returns409() throws Exception {
            mockMvc.perform(put(API + "/tickets/{id}/resolution", ticket.getId())
                            .header("Authorization", bearer("admin")).contentType(JSON)
                            .content("""
                                    {"resolution": "Intento resolver sin asignar", "version": 0}
                                    """))
                    .andExpect(status().isConflict());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.OPEN);
        }

        // Entrada:         token de ana (creadora) + accepted=true
        // Salida esperada: 200, CLOSED y fecha de cierre
        // Verificación:    la base lo guarda CLOSED
        @Test
        @DisplayName("CP-32 PUT /tickets/{id}/confirmation aceptada por el solicitante cierra el ticket")
        void confirm_accepted_closes() throws Exception {
            resueltoPorCarlos();

            mockMvc.perform(put(API + "/tickets/{id}/confirmation", ticket.getId())
                            .header("Authorization", bearer("ana")).contentType(JSON)
                            .content("""
                                    {"accepted": true, "version": 2}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CLOSED"))
                    .andExpect(jsonPath("$.closedAt").isNotEmpty());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.CLOSED);
        }

        // Entrada:         token de ana + accepted=false sin motivo
        // Salida esperada: 400: el motivo es obligatorio al rechazar
        // Verificación:    sigue RESOLVED
        @Test
        @DisplayName("CP-33 PUT /tickets/{id}/confirmation rechazada sin motivo devuelve 400")
        void confirm_rejectedWithoutReason_returns400() throws Exception {
            resueltoPorCarlos();

            mockMvc.perform(put(API + "/tickets/{id}/confirmation", ticket.getId())
                            .header("Authorization", bearer("ana")).contentType(JSON)
                            .content("""
                                    {"accepted": false, "comment": "  ", "version": 2}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Para rechazar la solución indica el motivo en el comentario"));

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.RESOLVED);
        }

        // Entrada:         token de ana + accepted=false + motivo
        // Salida esperada: 200, IN_PROGRESS con el mismo técnico y reopenCount 1
        // Verificación:    el historial guarda el motivo en la fila REOPENED
        @Test
        @DisplayName("CP-34 PUT /tickets/{id}/confirmation rechazada con motivo reabre el ticket")
        void confirm_rejectedWithReason_reopens() throws Exception {
            resueltoPorCarlos();

            mockMvc.perform(put(API + "/tickets/{id}/confirmation", ticket.getId())
                            .header("Authorization", bearer("ana")).contentType(JSON)
                            .content("""
                                    {"accepted": false, "comment": "Sigue sin encender", "version": 2}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.assignee").value("carlos"))
                    .andExpect(jsonPath("$.reopenCount").value(1));

            var historial = historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
            assertThat(historial.get(historial.size() - 1).getAction()).isEqualTo(TicketAction.REOPENED);
            assertThat(historial.get(historial.size() - 1).getNote()).isEqualTo("Sigue sin encender");
        }

        // Entrada:         token de carlos (no es el creador) + accepted=true
        // Salida esperada: 403: solo el solicitante da la conformidad
        // Verificación:    sigue RESOLVED
        @Test
        @DisplayName("CP-35 PUT /tickets/{id}/confirmation de alguien que no es el solicitante devuelve 403")
        void confirm_byNonCreator_returns403() throws Exception {
            resueltoPorCarlos();

            mockMvc.perform(put(API + "/tickets/{id}/confirmation", ticket.getId())
                            .header("Authorization", bearer("carlos")).contentType(JSON)
                            .content("""
                                    {"accepted": true, "version": 2}
                                    """))
                    .andExpect(status().isForbidden());

            assertThat(enBase().getStatus()).isEqualTo(TicketStatus.RESOLVED);
        }

        // Entrada:         el flujo completo por la API: asignar -> resolver -> aceptar
        // Salida esperada: GET /history devuelve los 3 pasos en orden y con su actor
        // Verificación:    acciones ASSIGNED, RESOLVED, CLOSED hechas por admin, carlos y ana
        @Test
        @DisplayName("CP-36 Flujo completo por la API y GET /tickets/{id}/history con los 3 pasos")
        void fullFlow_history() throws Exception {
            mockMvc.perform(put(API + "/tickets/{id}/assignment", ticket.getId())
                    .header("Authorization", bearer("admin")).contentType(JSON)
                    .content("{\"assigneeId\": %d, \"version\": 0}".formatted(carlos.getId())))
                    .andExpect(status().isOk());
            mockMvc.perform(put(API + "/tickets/{id}/resolution", ticket.getId())
                    .header("Authorization", bearer("carlos")).contentType(JSON)
                    .content("{\"resolution\": \"Se cambió el cable de poder\", \"version\": 1}"))
                    .andExpect(status().isOk());
            mockMvc.perform(put(API + "/tickets/{id}/confirmation", ticket.getId())
                    .header("Authorization", bearer("ana")).contentType(JSON)
                    .content("{\"accepted\": true, \"version\": 2}"))
                    .andExpect(status().isOk());

            mockMvc.perform(get(API + "/tickets/{id}/history", ticket.getId()).header("Authorization", bearer("ana")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].action").value("ASSIGNED"))
                    .andExpect(jsonPath("$[0].actor").value("admin"))
                    .andExpect(jsonPath("$[1].action").value("RESOLVED"))
                    .andExpect(jsonPath("$[1].actor").value("carlos"))
                    .andExpect(jsonPath("$[2].action").value("CLOSED"))
                    .andExpect(jsonPath("$[2].fromStatus").value("RESOLVED"))
                    .andExpect(jsonPath("$[2].toStatus").value("CLOSED"));
        }
    }

    // ═════════════════ Soporte de los procesos ═════════════════

    // Entrada:         login de carlos
    // Salida esperada: 200 con token, usuario y rol ROLE_AGENT (el frontend decide qué acciones mostrar)
    @Test
    @DisplayName("CP-37 POST /auth/login devuelve también el usuario y sus roles")
    void login_returnsRoles() throws Exception {
        mockMvc.perform(post(API + "/auth/login").contentType(JSON)
                        .content("{\"username\": \"carlos\", \"password\": \"carlos123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value("carlos"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_AGENT"));
    }

    // Entrada:         token de admin + salto OPEN -> CLOSED con el cambio directo de estado
    // Salida esperada: 409: el cambio directo también respeta el ciclo de vida
    @Test
    @DisplayName("CP-38 PUT /tickets/{id}/status que se salta pasos (OPEN -> CLOSED) devuelve 409")
    void changeStatus_skippingSteps_returns409() throws Exception {
        mockMvc.perform(put(API + "/tickets/{id}/status", ticket.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("{\"status\": \"CLOSED\", \"version\": 0}"))
                .andExpect(status().isConflict());

        assertThat(enBase().getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    // Entrada:         token de admin
    // Salida esperada: 200 y solo los técnicos (carlos), para el combo de asignación
    @Test
    @DisplayName("CP-39 GET /users/agents como ADMIN lista solo a los técnicos")
    void agents_asAdmin() throws Exception {
        mockMvc.perform(get(API + "/users/agents").header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].username").value("carlos"));
    }
}
