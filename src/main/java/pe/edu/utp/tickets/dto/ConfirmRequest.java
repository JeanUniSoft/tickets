package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Flujo 2 (conformidad): el solicitante acepta (cierra) o rechaza (reabre) la solución.
// Si rechaza, el comentario (motivo) es obligatorio: esa regla la comprueba el servicio.
public record ConfirmRequest(
        @NotNull Boolean accepted,
        @Size(max = 1000) String comment,
        @NotNull Long version) {
}
