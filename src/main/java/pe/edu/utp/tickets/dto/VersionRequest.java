package pe.edu.utp.tickets.dto;

import jakarta.validation.constraints.NotNull;

// Operaciones sin datos extra (cancelar una solicitud): solo la versión leída (bloqueo optimista)
public record VersionRequest(@NotNull Long version) {
}
