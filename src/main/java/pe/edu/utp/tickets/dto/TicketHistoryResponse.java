package pe.edu.utp.tickets.dto;

import java.time.Instant;

import pe.edu.utp.tickets.model.TicketAction;
import pe.edu.utp.tickets.model.TicketHistory;
import pe.edu.utp.tickets.model.TicketStatus;

public record TicketHistoryResponse(
        Long id,
        TicketAction action,
        TicketStatus fromStatus,
        TicketStatus toStatus,
        String actor,
        String note,
        Instant createdAt) {

    public static TicketHistoryResponse from(TicketHistory history) {
        return new TicketHistoryResponse(
                history.getId(),
                history.getAction(),
                history.getFromStatus(),
                history.getToStatus(),
                history.getActor().getUsername(),
                history.getNote(),
                history.getCreatedAt());
    }
}
