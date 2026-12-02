package pe.edu.utp.tickets.service;

import java.time.Instant;
import java.util.Objects;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.utp.tickets.dto.ApprovalRequest;
import pe.edu.utp.tickets.dto.PageResponse;
import pe.edu.utp.tickets.dto.RejectionRequest;
import pe.edu.utp.tickets.dto.ServiceRequestCreate;
import pe.edu.utp.tickets.dto.ServiceRequestResponse;
import pe.edu.utp.tickets.dto.VersionRequest;
import pe.edu.utp.tickets.exception.ConflictException;
import pe.edu.utp.tickets.exception.ForbiddenOperationException;
import pe.edu.utp.tickets.exception.InvalidRequestException;
import pe.edu.utp.tickets.exception.ResourceNotFoundException;
import pe.edu.utp.tickets.model.Category;
import pe.edu.utp.tickets.model.RequestStatus;
import pe.edu.utp.tickets.model.ServiceRequest;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketHistory;
import pe.edu.utp.tickets.model.User;
import pe.edu.utp.tickets.repository.CategoryRepository;
import pe.edu.utp.tickets.repository.ServiceRequestRepository;
import pe.edu.utp.tickets.repository.TicketHistoryRepository;
import pe.edu.utp.tickets.repository.TicketRepository;
import pe.edu.utp.tickets.repository.UserRepository;

/**
 * Flujo 1 · Solicitud de requerimiento con aprobación.
 *
 * <pre>
 *  solicitante --registra--> [PENDING] --aprueba (ADMIN)--> [APPROVED] --genera--> ticket OPEN (flujo 2)
 *                                |
 *                                +--rechaza con motivo (ADMIN)--> [REJECTED]
 *                                +--retira (solicitante)--------> [CANCELLED]
 * </pre>
 */
@Service
@Transactional(readOnly = true)
public class ServiceRequestService {

    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final TicketRepository ticketRepository;
    private final TicketHistoryRepository historyRepository;

    public ServiceRequestService(ServiceRequestRepository requestRepository, UserRepository userRepository,
            CategoryRepository categoryRepository, TicketRepository ticketRepository,
            TicketHistoryRepository historyRepository) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.ticketRepository = ticketRepository;
        this.historyRepository = historyRepository;
    }

    /** Paso 1: el usuario registra su solicitud. Nace PENDING y el solicitante sale del token. */
    @Transactional
    public ServiceRequestResponse create(ServiceRequestCreate request, String username) {
        User requester = findUser(username);
        ServiceRequest saved = requestRepository.save(new ServiceRequest(request.type(), request.title().strip(),
                request.justification().strip(), request.estimatedCost(), requester));
        return ServiceRequestResponse.from(saved);
    }

    /** ADMIN ve todas (bandeja de aprobaciones); los demás, solo las suyas. Paginado, en orden de llegada. */
    public PageResponse<ServiceRequestResponse> findAll(RequestStatus status, String username, boolean admin,
            Pageable pageable) {
        return PageResponse.from(requestRepository
                .search(admin ? null : username, status, Paging.withFixedOrder(pageable))
                .map(ServiceRequestResponse::from));
    }

    public ServiceRequestResponse findById(Long id, String username, boolean admin) {
        ServiceRequest request = findRequest(id);
        if (!admin && !request.isRequestedBy(username)) {
            throw new ForbiddenOperationException("La solicitud " + id + " es de otro usuario");
        }
        return ServiceRequestResponse.from(request);
    }

    /**
     * Paso 2a: la mesa de ayuda aprueba. Reglas: nadie aprueba su propia solicitud; si el costo supera
     * S/ 1 500 el comentario es obligatorio; la categoría debe estar activa. Al aprobar se genera un ticket
     * del solicitante con la prioridad elegida (entra al flujo 2) y queda enlazado a la solicitud.
     */
    @Transactional
    public ServiceRequestResponse approve(Long id, ApprovalRequest body, String adminUsername) {
        ServiceRequest request = findRequest(id);
        checkVersion(request, body.version());
        if (request.isRequestedBy(adminUsername)) {
            throw new ForbiddenOperationException("Nadie puede aprobar su propia solicitud: debe aprobarla otro"
                    + " administrador");
        }
        String comment = body.comment() == null ? "" : body.comment().strip();
        if (request.requiresApprovalComment() && comment.isEmpty()) {
            throw new InvalidRequestException("La solicitud cuesta S/ " + request.getEstimatedCost()
                    + ": por encima de S/ " + ServiceRequest.COMMENT_REQUIRED_ABOVE
                    + " el aprobador debe justificar la aprobación en el comentario");
        }
        Category category = categoryRepository.findById(body.categoryId())
                .orElseThrow(() -> new InvalidRequestException("No existe la categoría " + body.categoryId()));
        if (!category.isActive()) {
            throw new InvalidRequestException("La categoría " + category.getName() + " está desactivada");
        }
        User admin = findUser(adminUsername);
        Instant now = Instant.now();

        request.approve(admin, comment.isEmpty() ? null : comment, now);    // PENDING -> APPROVED (o 409)

        Ticket ticket = ticketRepository.save(new Ticket(
                ticketTitle(request),
                request.getJustification() + "\n\nCosto estimado: S/ " + request.getEstimatedCost()
                        + " · Solicitud #" + request.getId(),
                body.priority(),
                category,
                request.getRequester(),
                now));
        historyRepository.save(new TicketHistory(ticket, TicketAction.CREATED, null, admin,
                "Generado al aprobar la solicitud #" + request.getId() + " · SLA " + body.priority() + ": "
                        + body.priority().slaHours() + " h"));

        request.linkTicket(ticket);
        return ServiceRequestResponse.from(requestRepository.saveAndFlush(request));
    }

    /** Paso 2b: la mesa de ayuda rechaza con motivo. Nadie rechaza su propia solicitud. */
    @Transactional
    public ServiceRequestResponse reject(Long id, RejectionRequest body, String adminUsername) {
        ServiceRequest request = findRequest(id);
        checkVersion(request, body.version());
        if (request.isRequestedBy(adminUsername)) {
            throw new ForbiddenOperationException("Nadie puede decidir su propia solicitud");
        }
        request.reject(findUser(adminUsername), body.reason().strip(), Instant.now());
        return ServiceRequestResponse.from(requestRepository.saveAndFlush(request));
    }

    /** Paso 2c: el solicitante retira su solicitud mientras siga PENDING. */
    @Transactional
    public ServiceRequestResponse cancel(Long id, VersionRequest body, String username) {
        ServiceRequest request = findRequest(id);
        checkVersion(request, body.version());
        if (!request.isRequestedBy(username)) {
            throw new ForbiddenOperationException("Solo quien registró la solicitud " + id + " puede cancelarla");
        }
        request.cancel(Instant.now());
        return ServiceRequestResponse.from(requestRepository.saveAndFlush(request));
    }

    private static String ticketTitle(ServiceRequest request) {
        String title = "Requerimiento: " + request.getTitle();
        return title.length() > 150 ? title.substring(0, 150) : title;
    }

    private static void checkVersion(ServiceRequest request, Long version) {
        if (!Objects.equals(request.getVersion(), version)) {
            throw new ConflictException("La solicitud " + request.getId()
                    + " fue modificada por otra persona. Vuelve a cargarla e inténtalo de nuevo");
        }
    }

    private ServiceRequest findRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la solicitud " + id));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));
    }
}
