package pe.edu.utp.tickets.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.utp.tickets.dto.AssignRequest;
import pe.edu.utp.tickets.dto.ConfirmRequest;
import pe.edu.utp.tickets.dto.ResolveRequest;
import pe.edu.utp.tickets.dto.TicketHistoryResponse;
import pe.edu.utp.tickets.dto.TicketResponse;
import pe.edu.utp.tickets.exception.ForbiddenOperationException;
import pe.edu.utp.tickets.exception.InvalidRequestException;
import pe.edu.utp.tickets.exception.ResourceNotFoundException;
import pe.edu.utp.tickets.model.RoleName;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketHistory;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.model.User;
import pe.edu.utp.tickets.repository.TicketHistoryRepository;
import pe.edu.utp.tickets.repository.TicketRepository;
import pe.edu.utp.tickets.repository.UserRepository;

/**
 * Flujo 1 de la mesa de ayuda: atención de un ticket ya registrado:
 *
 * <pre>
 *  [OPEN] --asignar (ADMIN)--> [IN_PROGRESS] --resolver (técnico asignado)--> [RESOLVED]
 *                                     ^                                           |
 *                                     +---- rechazar con motivo (solicitante) ----+
 *                                                                                 |
 *                                               aceptar (solicitante) --> [CLOSED]
 * </pre>
 *
 * Cada método: 1) busca el ticket, 2) comprueba la versión (bloqueo optimista), 3) comprueba que al usuario
 * le toque ese paso, 4) deja que la entidad aplique la regla y 5) guarda el ticket y una fila de historial,
 * todo en una sola transacción: o se hace todo, o nada.
 */
@Service
@Transactional(readOnly = true)
public class TicketWorkflowService {

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketHistoryRepository historyRepository;

    public TicketWorkflowService(TicketRepository ticketRepository, UserRepository userRepository,
            TicketHistoryRepository historyRepository) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
    }

    /** Flujo 1 (asignación): el administrador asigna (o reasigna) un técnico. OPEN pasa a IN_PROGRESS. */
    @Transactional
    public TicketResponse assign(Long ticketId, AssignRequest request, String adminUsername) {
        Ticket ticket = findTicket(ticketId);
        TicketService.checkVersion(ticket, request.version());
        User admin = findUser(adminUsername);
        User agent = userRepository.findWithRolesById(request.assigneeId())
                .orElseThrow(() -> new InvalidRequestException("No existe el usuario " + request.assigneeId()));
        if (!hasRole(agent, RoleName.AGENT) && !hasRole(agent, RoleName.ADMIN)) {
            throw new InvalidRequestException(agent.getUsername() + " no es técnico: solo se asigna a usuarios"
                    + " con rol AGENT o ADMIN");
        }

        TicketStatus before = ticket.getStatus();
        TicketAction action = ticket.getAssignee() == null ? TicketAction.ASSIGNED : TicketAction.REASSIGNED;
        String previous = ticket.getAssignee() == null ? null : ticket.getAssignee().getUsername();
        ticket.assignTo(agent);

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        historyRepository.save(new TicketHistory(saved, action, before, admin,
                previous == null ? "Asignado a " + agent.getUsername()
                        : "Reasignado de " + previous + " a " + agent.getUsername()));
        return TicketResponse.from(saved);
    }

    /** Flujo 1 (solución): el técnico asignado (o un ADMIN) registra la solución. IN_PROGRESS -> RESOLVED. */
    @Transactional
    public TicketResponse resolve(Long ticketId, ResolveRequest request, String username) {
        Ticket ticket = findTicket(ticketId);
        TicketService.checkVersion(ticket, request.version());
        User actor = findUserWithRoles(username);
        if (!ticket.isAssignedTo(username) && !hasRole(actor, RoleName.ADMIN)) {
            throw new ForbiddenOperationException("Solo el técnico asignado al ticket " + ticketId
                    + " o un administrador pueden registrar la solución");
        }

        TicketStatus before = ticket.getStatus();
        ticket.resolve(request.resolution().strip(), Instant.now());

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        historyRepository.save(new TicketHistory(saved, TicketAction.RESOLVED, before, actor,
                request.resolution().strip()));
        return TicketResponse.from(saved);
    }

    /**
     * Flujo 1 (conformidad): el solicitante da su conformidad.
     * Acepta -> CLOSED. Rechaza (con motivo obligatorio) -> IN_PROGRESS con el mismo técnico.
     */
    @Transactional
    public TicketResponse confirm(Long ticketId, ConfirmRequest request, String username) {
        Ticket ticket = findTicket(ticketId);
        TicketService.checkVersion(ticket, request.version());
        if (!ticket.isCreatedBy(username)) {
            throw new ForbiddenOperationException("Solo quien registró el ticket " + ticketId
                    + " puede aceptar o rechazar la solución");
        }
        String comment = request.comment() == null ? "" : request.comment().strip();
        if (!request.accepted() && comment.isEmpty()) {
            throw new InvalidRequestException("Para rechazar la solución indica el motivo en el comentario");
        }
        User actor = findUser(username);

        TicketStatus before = ticket.getStatus();
        TicketAction action;
        if (request.accepted()) {
            ticket.close(Instant.now());
            action = TicketAction.CLOSED;
        } else {
            ticket.reopen();
            action = TicketAction.REOPENED;
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        historyRepository.save(new TicketHistory(saved, action, before, actor,
                comment.isEmpty() ? "Solución aceptada por el solicitante" : comment));
        return TicketResponse.from(saved);
    }

    public List<TicketHistoryResponse> history(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResourceNotFoundException("No existe el ticket " + ticketId);
        }
        return historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream()
                .map(TicketHistoryResponse::from)
                .toList();
    }

    private Ticket findTicket(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el ticket " + id));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));
    }

    private User findUserWithRoles(String username) {
        return userRepository.findWithRolesByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));
    }

    private static boolean hasRole(User user, RoleName role) {
        return user.getRoles().stream().anyMatch(r -> r.getName().equals(role.authority()));
    }
}
