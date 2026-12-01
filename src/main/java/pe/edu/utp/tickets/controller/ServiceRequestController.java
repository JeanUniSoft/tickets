package pe.edu.utp.tickets.controller;

import java.util.List;

import jakarta.validation.Valid;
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
import pe.edu.utp.tickets.dto.ApprovalRequest;
import pe.edu.utp.tickets.dto.RejectionRequest;
import pe.edu.utp.tickets.dto.ServiceRequestCreate;
import pe.edu.utp.tickets.dto.ServiceRequestResponse;
import pe.edu.utp.tickets.dto.VersionRequest;
import pe.edu.utp.tickets.model.RequestStatus;
import pe.edu.utp.tickets.service.ServiceRequestService;

// Flujo 2 · Solicitud de requerimiento con aprobación
@RestController
@RequestMapping(ApiPaths.V1 + "/requests")
public class ServiceRequestController {

    private final ServiceRequestService requestService;

    public ServiceRequestController(ServiceRequestService requestService) {
        this.requestService = requestService;
    }

    // GET /requests?status=PENDING -> ADMIN: bandeja de aprobaciones; los demás: sus solicitudes
    @GetMapping
    public List<ServiceRequestResponse> findAll(@RequestParam(required = false) RequestStatus status,
            Authentication authentication) {
        return requestService.findAll(status, authentication.getName(), isAdmin(authentication));
    }

    @GetMapping("/{id}")
    public ServiceRequestResponse findById(@PathVariable Long id, Authentication authentication) {
        return requestService.findById(id, authentication.getName(), isAdmin(authentication));
    }

    // Paso 1: cualquier usuario con sesión registra su solicitud
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceRequestResponse create(@Valid @RequestBody ServiceRequestCreate request,
            Authentication authentication) {
        return requestService.create(request, authentication.getName());
    }

    // Paso 2a: aprobar y generar el ticket (solo la mesa de ayuda)
    @PutMapping("/{id}/approval")
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceRequestResponse approve(@PathVariable Long id, @Valid @RequestBody ApprovalRequest request,
            Authentication authentication) {
        return requestService.approve(id, request, authentication.getName());
    }

    // Paso 2b: rechazar con motivo (solo la mesa de ayuda)
    @PutMapping("/{id}/rejection")
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceRequestResponse reject(@PathVariable Long id, @Valid @RequestBody RejectionRequest request,
            Authentication authentication) {
        return requestService.reject(id, request, authentication.getName());
    }

    // Paso 2c: el solicitante retira su solicitud (el servicio comprueba que sea suya)
    @PutMapping("/{id}/cancellation")
    public ServiceRequestResponse cancel(@PathVariable Long id, @Valid @RequestBody VersionRequest request,
            Authentication authentication) {
        return requestService.cancel(id, request, authentication.getName());
    }

    static boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
