package pe.edu.utp.tickets.controller;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import pe.edu.utp.tickets.dto.AgentSatisfactionResponse;
import pe.edu.utp.tickets.dto.FollowUpRequest;
import pe.edu.utp.tickets.dto.PageResponse;
import pe.edu.utp.tickets.dto.SurveyRequest;
import pe.edu.utp.tickets.dto.SurveyResponse;
import pe.edu.utp.tickets.service.SurveyService;

// Flujo 3 · Encuesta de satisfacción y seguimiento
@RestController
@RequestMapping(ApiPaths.V1)
public class SurveyController {

    private final SurveyService surveyService;

    public SurveyController(SurveyService surveyService) {
        this.surveyService = surveyService;
    }

    // Paso 1: el solicitante califica su ticket cerrado
    @PostMapping("/tickets/{ticketId}/survey")
    @ResponseStatus(HttpStatus.CREATED)
    public SurveyResponse answer(@PathVariable Long ticketId, @Valid @RequestBody SurveyRequest request,
            Authentication authentication) {
        return surveyService.answer(ticketId, request, authentication.getName());
    }

    // 200 con la encuesta, o 204 (sin cuerpo) si el ticket aún no fue calificado
    @GetMapping("/tickets/{ticketId}/survey")
    public ResponseEntity<SurveyResponse> findByTicket(@PathVariable Long ticketId) {
        return surveyService.findByTicket(ticketId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    // GET /surveys?pending=true&page=0&size=10 -> las que esperan seguimiento. ADMIN ve todas; un técnico, las suyas
    // 20 por página si no se indica (máximo 100). El orden es fijo: las más recientes primero.
    @GetMapping("/surveys")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    public PageResponse<SurveyResponse> findAll(@RequestParam(defaultValue = "false") boolean pending,
            @PageableDefault(size = 20) Pageable pageable, Authentication authentication) {
        return surveyService.findAll(pending, authentication.getName(),
                ServiceRequestController.isAdmin(authentication), pageable);
    }

    // Promedio por técnico (consulta JPQL con agregados)
    @GetMapping("/surveys/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    public List<AgentSatisfactionResponse> summary() {
        return surveyService.summary();
    }

    // Paso 2: la mesa de ayuda registra el seguimiento de una nota baja
    @PutMapping("/surveys/{id}/follow-up")
    @PreAuthorize("hasRole('ADMIN')")
    public SurveyResponse followUp(@PathVariable Long id, @Valid @RequestBody FollowUpRequest request,
            Authentication authentication) {
        return surveyService.followUp(id, request, authentication.getName());
    }
}
