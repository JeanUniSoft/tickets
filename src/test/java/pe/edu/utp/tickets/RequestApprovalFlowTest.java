package pe.edu.utp.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import pe.edu.utp.tickets.model.Priority;
import pe.edu.utp.tickets.model.RequestStatus;
import pe.edu.utp.tickets.model.RequestType;
import pe.edu.utp.tickets.model.ServiceRequest;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.model.User;

/**
 * Flujo 1 · Solicitud de requerimiento con aprobación (aplicación completa + H2).
 * Cada prueba indica entrada, salida esperada y verificación en la base de datos.
 */
@DisplayName("Flujo 1 · Solicitud de requerimiento con aprobación")
class RequestApprovalFlowTest extends BaseIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private ServiceRequest solicitudDe(User user, String costo) {
        return requestRepository.save(new ServiceRequest(RequestType.EQUIPMENT, "Laptop para diseño",
                "Mi equipo actual no soporta el software de diseño", new BigDecimal(costo), user));
    }

    private ServiceRequest enBase(Long id) {
        return requestRepository.findById(id).orElseThrow();
    }

    // Entrada:         token de ana + solicitud válida
    // Salida esperada: 201, PENDING, solicitante ana, sin ticket
    // Verificación:    la base guarda 1 solicitud PENDING
    @Test
    @DisplayName("CP-40 POST /requests registra la solicitud en estado PENDING con el solicitante del token")
    void create_savesPending() throws Exception {
        mockMvc.perform(post(API + "/requests").header("Authorization", bearer("ana")).contentType(JSON)
                        .content("""
                                {"type": "SOFTWARE", "title": "Licencia de Office",
                                 "justification": "Necesito editar los informes del área contable",
                                 "estimatedCost": 450.00}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requester").value("ana"))
                .andExpect(jsonPath("$.approvalCommentRequired").value(false))
                .andExpect(jsonPath("$.ticketId").doesNotExist());

        assertThat(requestRepository.findAll()).singleElement()
                .satisfies(r -> assertThat(r.getStatus()).isEqualTo(RequestStatus.PENDING));
    }

    // Entrada:         justificación de 5 caracteres y costo negativo
    // Salida esperada: 400 con los campos inválidos
    @Test
    @DisplayName("CP-41 POST /requests con justificación corta y costo negativo devuelve 400")
    void create_invalid_returns400() throws Exception {
        mockMvc.perform(post(API + "/requests").header("Authorization", bearer("ana")).contentType(JSON)
                        .content("""
                                {"type": "EQUIPMENT", "title": "Mouse", "justification": "Roto", "estimatedCost": -5}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.justification").exists())
                .andExpect(jsonPath("$.errors.estimatedCost").exists());

        assertThat(requestRepository.count()).isZero();
    }

    // Entrada:         admin aprueba con prioridad HIGH en Hardware (costo 800, sin comentario)
    // Salida esperada: 200, APPROVED, con ticketId
    // Verificación:    se creó un ticket OPEN de ana, HIGH, con historial CREATED hecho por admin
    @Test
    @DisplayName("CP-42 PUT /requests/{id}/approval aprueba y genera un ticket OPEN del solicitante")
    void approve_generatesTicket() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "800.00");

        mockMvc.perform(put(API + "/requests/{id}/approval", solicitud.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"priority": "HIGH", "categoryId": %d, "version": 0}
                                """.formatted(hardware.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approver").value("admin"))
                .andExpect(jsonPath("$.ticketId").isNumber());

        ServiceRequest aprobada = enBase(solicitud.getId());
        Ticket generado = ticketRepository.findById(aprobada.getTicket().getId()).orElseThrow();
        assertThat(generado.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(generado.getPriority()).isEqualTo(Priority.HIGH);
        assertThat(generado.getCreator().getUsername()).isEqualTo("ana");
        assertThat(generado.getTitle()).isEqualTo("Requerimiento: Laptop para diseño");
        var historial = historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(generado.getId());
        assertThat(historial).singleElement().satisfies(h -> {
            assertThat(h.getAction()).isEqualTo(TicketAction.CREATED);
            assertThat(h.getActor().getUsername()).isEqualTo("admin");
        });
    }

    // Entrada:         solicitud de S/ 3 500 aprobada sin comentario
    // Salida esperada: 400 explicando que debe justificar
    // Verificación:    sigue PENDING y no se generó ticket
    @Test
    @DisplayName("CP-43 Aprobar más de S/ 1 500 sin comentario devuelve 400 y no genera ticket")
    void approve_expensiveWithoutComment_returns400() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "3500.00");

        mockMvc.perform(put(API + "/requests/{id}/approval", solicitud.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"priority": "MEDIUM", "categoryId": %d, "comment": "  ", "version": 0}
                                """.formatted(hardware.getId())))
                .andExpect(status().isBadRequest());

        assertThat(enBase(solicitud.getId()).getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(ticketRepository.count()).isEqualTo(1);   // solo el ticket inicial de ana
    }

    // Entrada:         admin intenta aprobar su propia solicitud
    // Salida esperada: 403
    @Test
    @DisplayName("CP-44 Nadie puede aprobar su propia solicitud (403)")
    void approve_ownRequest_returns403() throws Exception {
        ServiceRequest propia = solicitudDe(admin, "100.00");

        mockMvc.perform(put(API + "/requests/{id}/approval", propia.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"priority": "LOW", "categoryId": %d, "version": 0}
                                """.formatted(hardware.getId())))
                .andExpect(status().isForbidden());

        assertThat(enBase(propia.getId()).getStatus()).isEqualTo(RequestStatus.PENDING);
    }

    // Entrada:         ana (no es ADMIN) intenta aprobar
    // Salida esperada: 403 por @PreAuthorize
    @Test
    @DisplayName("CP-45 Un usuario sin rol ADMIN no puede aprobar (403)")
    void approve_asUser_returns403() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "100.00");

        mockMvc.perform(put(API + "/requests/{id}/approval", solicitud.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON)
                        .content("""
                                {"priority": "LOW", "categoryId": %d, "version": 0}
                                """.formatted(hardware.getId())))
                .andExpect(status().isForbidden());
    }

    // Entrada:         admin rechaza con motivo
    // Salida esperada: 200, REJECTED, con el motivo
    // Verificación:    no se generó ticket
    @Test
    @DisplayName("CP-46 PUT /requests/{id}/rejection rechaza con motivo y no genera ticket")
    void reject_withReason() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "800.00");

        mockMvc.perform(put(API + "/requests/{id}/rejection", solicitud.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"reason": "Ya hay laptops disponibles en el almacén", "version": 0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decisionComment").value("Ya hay laptops disponibles en el almacén"))
                .andExpect(jsonPath("$.ticketId").doesNotExist());

        assertThat(ticketRepository.count()).isEqualTo(1);
    }

    // Entrada:         rechazo sin motivo
    // Salida esperada: 400 (campo reason obligatorio)
    @Test
    @DisplayName("CP-47 Rechazar sin motivo devuelve 400")
    void reject_withoutReason_returns400() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "800.00");

        mockMvc.perform(put(API + "/requests/{id}/rejection", solicitud.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"reason": "", "version": 0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    // Entrada:         aprobar una solicitud que ya fue rechazada (versión correcta)
    // Salida esperada: 409 (regla: solo se decide una vez)
    @Test
    @DisplayName("CP-48 Una solicitud ya decidida no se puede volver a decidir (409)")
    void approve_alreadyRejected_returns409() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "800.00");
        solicitud.reject(admin, "No corresponde al área", java.time.Instant.now());
        solicitud = requestRepository.saveAndFlush(solicitud);

        mockMvc.perform(put(API + "/requests/{id}/approval", solicitud.getId())
                        .header("Authorization", bearer("admin")).contentType(JSON)
                        .content("""
                                {"priority": "LOW", "categoryId": %d, "version": %d}
                                """.formatted(hardware.getId(), solicitud.getVersion())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Regla de negocio"));
    }

    // Entrada:         ana cancela su solicitud; carlos intenta cancelar la de ana
    // Salida esperada: carlos 403; ana 200 CANCELLED
    @Test
    @DisplayName("CP-49 Solo el solicitante puede cancelar su solicitud PENDING")
    void cancel_onlyRequester() throws Exception {
        ServiceRequest solicitud = solicitudDe(ana, "800.00");

        mockMvc.perform(put(API + "/requests/{id}/cancellation", solicitud.getId())
                        .header("Authorization", bearer("carlos")).contentType(JSON)
                        .content("{\"version\": 0}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(API + "/requests/{id}/cancellation", solicitud.getId())
                        .header("Authorization", bearer("ana")).contentType(JSON)
                        .content("{\"version\": 0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    // Entrada:         una solicitud de ana y otra de carlos
    // Salida esperada: ana ve 1 (la suya); admin ve 2; carlos no puede abrir la de ana
    @Test
    @DisplayName("CP-50 GET /requests: ADMIN ve todas, cada usuario solo las suyas")
    void list_byRole() throws Exception {
        ServiceRequest deAna = solicitudDe(ana, "800.00");
        solicitudDe(carlos, "200.00");

        mockMvc.perform(get(API + "/requests").header("Authorization", bearer("ana")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].requester").value("ana"));
        mockMvc.perform(get(API + "/requests?status=PENDING").header("Authorization", bearer("admin")))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(API + "/requests/{id}", deAna.getId()).header("Authorization", bearer("carlos")))
                .andExpect(status().isForbidden());
    }

    // Entrada:         3 solicitudes pendientes; el admin pide páginas de 2
    // Salida esperada: página 0 con las 2 más antiguas, página 1 con la tercera; totales 3 y 2 páginas;
    //                  ?sort= se rechaza con 400 porque el orden (por llegada) lo fija el negocio
    @Test
    @DisplayName("CP-59 GET /requests está paginado y respeta el orden de llegada entre páginas")
    void list_isPaginated() throws Exception {
        ServiceRequest primera = solicitudDe(ana, "100.00");
        ServiceRequest segunda = solicitudDe(ana, "200.00");
        ServiceRequest tercera = solicitudDe(carlos, "300.00");

        mockMvc.perform(get(API + "/requests?status=PENDING&page=0&size=2").header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(primera.getId()))
                .andExpect(jsonPath("$.content[1].id").value(segunda.getId()));
        mockMvc.perform(get(API + "/requests?status=PENDING&page=1&size=2").header("Authorization", bearer("admin")))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(tercera.getId()));
        mockMvc.perform(get(API + "/requests?sort=estimatedCost,desc").header("Authorization", bearer("admin")))
                .andExpect(status().isBadRequest());
    }
}
