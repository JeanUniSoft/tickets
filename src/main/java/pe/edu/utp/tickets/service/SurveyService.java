package pe.edu.utp.tickets.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.utp.tickets.dto.AgentSatisfactionResponse;
import pe.edu.utp.tickets.dto.FollowUpRequest;
import pe.edu.utp.tickets.dto.PageResponse;
import pe.edu.utp.tickets.dto.SurveyRequest;
import pe.edu.utp.tickets.dto.SurveyResponse;
import pe.edu.utp.tickets.exception.ConflictException;
import pe.edu.utp.tickets.exception.ForbiddenOperationException;
import pe.edu.utp.tickets.exception.InvalidRequestException;
import pe.edu.utp.tickets.exception.ResourceNotFoundException;
import pe.edu.utp.tickets.model.SatisfactionSurvey;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketHistory;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.model.User;
import pe.edu.utp.tickets.repository.SatisfactionSurveyRepository;
import pe.edu.utp.tickets.repository.TicketHistoryRepository;
import pe.edu.utp.tickets.repository.TicketRepository;
import pe.edu.utp.tickets.repository.UserRepository;

/**
 * Flujo 3 · Encuesta de satisfacción y seguimiento.
 *
 * <pre>
 *  ticket CLOSED --solicitante califica 1..5--> encuesta
 *                                                  | nota 3..5 -> fin
 *                                                  | nota 1..2 -> seguimiento pendiente
 *                                                                   --ADMIN registra la acción--> seguimiento hecho
 * </pre>
 */
@Service
@Transactional(readOnly = true)
public class SurveyService {

    private final SatisfactionSurveyRepository surveyRepository;
    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketHistoryRepository historyRepository;

    public SurveyService(SatisfactionSurveyRepository surveyRepository, TicketRepository ticketRepository,
            UserRepository userRepository, TicketHistoryRepository historyRepository) {
        this.surveyRepository = surveyRepository;
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
    }

    /**
     * Paso 1: el solicitante califica su ticket cerrado. Reglas: solo el creador, una sola vez,
     * con 1 o 2 el comentario es obligatorio. (Ticket CLOSED y plazo de 7 días: los valida la entidad.)
     */
    @Transactional
    public SurveyResponse answer(Long ticketId, SurveyRequest body, String username) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el ticket " + ticketId));
        if (!ticket.isCreatedBy(username)) {
            throw new ForbiddenOperationException("Solo quien registró el ticket " + ticketId
                    + " puede calificar la atención");
        }
        if (surveyRepository.existsByTicketId(ticketId)) {
            throw new ConflictException("El ticket " + ticketId + " ya fue calificado: la encuesta se responde una"
                    + " sola vez");
        }
        String comment = body.comment() == null ? "" : body.comment().strip();
        if (body.rating() <= SatisfactionSurvey.LOW_RATING && comment.length() < 10) {
            throw new InvalidRequestException("Con una nota de " + body.rating()
                    + " cuéntanos qué salió mal (mínimo 10 caracteres en el comentario)");
        }
        User respondent = findUser(username);

        SatisfactionSurvey survey = surveyRepository.save(new SatisfactionSurvey(ticket, respondent, body.rating(),
                comment.isEmpty() ? null : comment, Instant.now()));
        historyRepository.save(new TicketHistory(ticket, TicketAction.RATED, TicketStatus.CLOSED, respondent,
                "Calificó la atención de " + survey.getAgent().getUsername() + " con " + body.rating() + "/5"
                        + (survey.isFollowUpRequired() ? " · requiere seguimiento" : "")));
        return SurveyResponse.from(survey);
    }

    public Optional<SurveyResponse> findByTicket(Long ticketId) {
        return surveyRepository.findByTicketId(ticketId).map(SurveyResponse::from);
    }

    /** ADMIN ve todas; un técnico solo las suyas. pendingOnly = las que esperan seguimiento. Paginado. */
    public PageResponse<SurveyResponse> findAll(boolean pendingOnly, String username, boolean admin,
            Pageable pageable) {
        return PageResponse.from(surveyRepository
                .search(admin ? null : username, pendingOnly, Paging.withFixedOrder(pageable))
                .map(SurveyResponse::from));
    }

    public List<AgentSatisfactionResponse> summary() {
        return surveyRepository.summaryByAgent();
    }

    /** Paso 2: la mesa de ayuda registra qué hizo con una calificación baja (una sola vez). */
    @Transactional
    public SurveyResponse followUp(Long surveyId, FollowUpRequest body, String adminUsername) {
        SatisfactionSurvey survey = surveyRepository.findById(surveyId)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la encuesta " + surveyId));
        User admin = findUser(adminUsername);

        survey.registerFollowUp(admin, body.note().strip(), Instant.now());   // reglas de la entidad (409)

        SatisfactionSurvey saved = surveyRepository.saveAndFlush(survey);
        historyRepository.save(new TicketHistory(saved.getTicket(), TicketAction.FOLLOWED_UP, TicketStatus.CLOSED,
                admin, body.note().strip()));
        return SurveyResponse.from(saved);
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));
    }
}
