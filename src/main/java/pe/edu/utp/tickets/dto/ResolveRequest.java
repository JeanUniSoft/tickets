package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Flujo 1 (solución): el técnico describe qué hizo para solucionar el problema
public record ResolveRequest(
        @NotBlank @Size(min = 10, max = 1000) String resolution,
        @NotNull Long version) {
}
