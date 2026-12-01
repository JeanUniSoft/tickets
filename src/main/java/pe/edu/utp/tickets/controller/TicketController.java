package pe.edu.utp.tickets.controller;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import pe.edu.utp.tickets.config.ApiPaths;
import pe.edu.utp.tickets.dto.AssignRequest;
import pe.edu.utp.tickets.dto.ChangeStatusRequest;
import pe.edu.utp.tickets.dto.ConfirmRequest;
import pe.edu.utp.tickets.dto.PageResponse;
import pe.edu.utp.tickets.dto.ResolveRequest;
import pe.edu.utp.tickets.dto.TicketHistoryResponse;
import pe.edu.utp.tickets.dto.TicketRequest;
import pe.edu.utp.tickets.dto.TicketResponse;
import pe.edu.utp.tickets.model.TicketStatus;
import pe.edu.utp.tickets.service.TicketService;
import pe.edu.utp.tickets.service.TicketWorkflowService;

@RestController
@RequestMapping(ApiPaths.V1 + "/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketWorkflowService workflowService;

    public TicketController(TicketService ticketService, TicketWorkflowService workflowService) {
        this.ticketService = ticketService;
        this.workflowService = workflowService;
    }

    // GET /tickets                                -> primera página, 20 por página, los más nuevos primero
    // GET /tickets?status=OPEN&page=1&size=10     -> segunda página de los abiertos
    // GET /tickets?mine=true                      -> bandeja del técnico: solo los asignados a quien llama
    @GetMapping
    public PageResponse<TicketResponse> findAll(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(defaultValue = "false") boolean mine,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Authentication authentication) {
        return ticketService.findAll(status, mine ? authentication.getName() : null, pageable);
    }

    @GetMapping("/{id}")
    public TicketResponse findById(@PathVariable Long id) {
        return ticketService.findById(id);
    }

    // Flujo 1 (registro): registro. El creador sale del token (lo dejó el filtro en el contexto), nunca del cuerpo
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(@Valid @RequestBody TicketRequest request, Authentication authentication) {
        return ticketService.create(request, authentication.getName());
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse changeStatus(@PathVariable Long id, @Valid @RequestBody ChangeStatusRequest request,
            Authentication authentication) {
        return ticketService.changeStatus(id, request, authentication.getName());
    }

    // Flujo 1 (asignación): asignación y atención (solo la mesa de ayuda asigna)
    @PutMapping("/{id}/assignment")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse assign(@PathVariable Long id, @Valid @RequestBody AssignRequest request,
            Authentication authentication) {
        return workflowService.assign(id, request, authentication.getName());
    }

    // Flujo 1 (solución): el técnico asignado registra la solución (el servicio comprueba que sea él)
    @PutMapping("/{id}/resolution")
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public TicketResponse resolve(@PathVariable Long id, @Valid @RequestBody ResolveRequest request,
            Authentication authentication) {
        return workflowService.resolve(id, request, authentication.getName());
    }

    // Flujo 1 (conformidad): el solicitante acepta o rechaza (el servicio comprueba que sea el creador)
    @PutMapping("/{id}/confirmation")
    public TicketResponse confirm(@PathVariable Long id, @Valid @RequestBody ConfirmRequest request,
            Authentication authentication) {
        return workflowService.confirm(id, request, authentication.getName());
    }

    // Trazabilidad del flujo de atención
    @GetMapping("/{id}/history")
    public List<TicketHistoryResponse> history(@PathVariable Long id) {
        return workflowService.history(id);
    }
}
