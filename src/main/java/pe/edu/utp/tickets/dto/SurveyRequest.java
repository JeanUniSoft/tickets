package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Flujo 3, paso 1: calificación de 1 a 5. Con 1 o 2 el comentario es obligatorio (lo comprueba el servicio).
public record SurveyRequest(
        @NotNull @Min(1) @Max(5) Integer rating,
        @Size(max = 1000) String comment) {
}
