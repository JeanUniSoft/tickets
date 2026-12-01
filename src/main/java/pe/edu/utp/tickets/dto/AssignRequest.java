package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotNull;

// Flujo 2 (asignación). version: la que el cliente leyó (bloqueo optimista)
public record AssignRequest(
        @NotNull Long assigneeId,
        @NotNull Long version) {
}
