package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import pe.edu.utp.tickets.model.Priority;

// Flujo 2, paso 2 (aprobar): el aprobador decide con qué prioridad y en qué categoría nace el ticket.
// comment es obligatorio si el costo supera S/ 1 500 (lo comprueba el servicio).
public record ApprovalRequest(
        @NotNull Priority priority,
        @NotNull Long categoryId,
        @Size(max = 1000) String comment,
        @NotNull Long version) {
}
