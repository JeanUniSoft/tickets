package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Flujo 1, paso 2 (rechazar): el motivo es obligatorio
public record RejectionRequest(
        @NotBlank @Size(min = 10, max = 1000) String reason,
        @NotNull Long version) {
}
