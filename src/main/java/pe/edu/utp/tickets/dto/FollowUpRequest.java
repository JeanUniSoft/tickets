package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Flujo 3, paso 2: qué hizo la mesa de ayuda con la calificación baja
public record FollowUpRequest(@NotBlank @Size(min = 10, max = 1000) String note) {
}
