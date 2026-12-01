package pe.edu.utp.tickets.service;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.utp.tickets.dto.ChangeStatusRequest;
import pe.edu.utp.tickets.dto.PageResponse;
import pe.edu.utp.tickets.dto.TicketRequest;
import pe.edu.utp.tickets.dto.TicketResponse;
import pe.edu.utp.tickets.exception.ConflictException;
import pe.edu.utp.tickets.exception.InvalidRequestException;
import pe.edu.utp.tickets.exception.ResourceNotFoundException;
import pe.edu.utp.tickets.model.Category;
import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketHistory;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.model.User;
import pe.edu.utp.tickets.repository.CategoryRepository;
import pe.edu.utp.tickets.repository.TicketHistoryRepository;
import pe.edu.utp.tickets.repository.TicketRepository;
import pe.edu.utp.tickets.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class TicketService {

    // Únicos atributos por los que el cliente puede ordenar
    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "updatedAt", "title", "status", "dueAt");

    private final TicketRepository ticketRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final TicketHistoryRepository historyRepository;

    public TicketService(TicketRepository ticketRepository, CategoryRepository categoryRepository,
            UserRepository userRepository, TicketHistoryRepository historyRepository) {
        this.ticketRepository = ticketRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
    }

    // status == null -> todos; assignedTo != null -> solo la bandeja de ese técnico
    public PageResponse<TicketResponse> findAll(TicketStatus status, String assignedTo, Pageable pageable) {
        validateSort(pageable);
        Page<Ticket> tickets;
        if (assignedTo != null) {
            tickets = ticketRepository.findAssignedTo(assignedTo, status, pageable);
        } else if (status != null) {
            tickets = ticketRepository.findByStatus(status, pageable);
        } else {
            tickets = ticketRepository.findAll(pageable);
        }
        return PageResponse.from(tickets.map(TicketResponse::from));
    }

    public PageResponse<TicketResponse> findAll(TicketStatus status, Pageable pageable) {
        return findAll(status, null, pageable);
    }

    public TicketResponse findById(Long id) {
        return TicketResponse.from(findTicket(id));
    }

    /**
     * Flujo 2 (registro): registro de un ticket.
     * Reglas: la categoría debe existir y estar activa; el creador sale del token; el ticket nace OPEN con su
     * fecha límite calculada por el SLA de la prioridad; y el registro queda en el historial.
     */
    @Transactional
    public TicketResponse create(TicketRequest request, String username) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new InvalidRequestException("No existe la categoría " + request.categoryId()));
        if (!category.isActive()) {
            throw new InvalidRequestException("La categoría " + category.getName()
                    + " está desactivada y ya no recibe tickets");
        }
        User creator = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));

        Ticket ticket = ticketRepository.save(new Ticket(
                request.title(),
                request.description(),
                request.priority(),
                category,
                creator,
                Instant.now()));

        historyRepository.save(new TicketHistory(ticket, TicketAction.CREATED, null, creator,
                "SLA " + request.priority() + ": " + request.priority().slaHours() + " h para resolverlo"));
        return TicketResponse.from(ticket);
    }

    // Cambio directo de estado (solo ADMIN). Respeta el ciclo de vida y también deja historial.
    @Transactional
    public TicketResponse changeStatus(Long id, ChangeStatusRequest request, String username) {
        Ticket ticket = findTicket(id);
        checkVersion(ticket, request.version());
        User actor = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario " + username));

        TicketStatus before = ticket.getStatus();
        ticket.changeStatus(request.status(), Instant.now());
        // saveAndFlush envía el UPDATE ahora: así la respuesta ya trae la versión y la fecha nuevas
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        historyRepository.save(new TicketHistory(saved, TicketAction.STATUS_CHANGED, before, actor,
                "Cambio directo de estado por un administrador"));
        return TicketResponse.from(saved);
    }

    private Ticket findTicket(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el ticket " + id));
    }

    static void checkVersion(Ticket ticket, Long version) {
        if (!Objects.equals(ticket.getVersion(), version)) {
            throw new ConflictException("El ticket " + ticket.getId()
                    + " fue modificado por otra persona. Vuelve a cargarlo e inténtalo de nuevo");
        }
    }

    private void validateSort(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new InvalidRequestException("No se puede ordenar por " + order.getProperty());
            }
        }
    }
}
