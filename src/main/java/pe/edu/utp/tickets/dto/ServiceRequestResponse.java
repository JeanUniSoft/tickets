package pe.edu.utp.tickets.dto;

import java.math.BigDecimal;
import java.time.Instant;

import pe.edu.utp.tickets.model.RequestStatus;
import pe.edu.utp.tickets.model.RequestType;
import pe.edu.utp.tickets.model.ServiceRequest;

public record ServiceRequestResponse(
        Long id,
        RequestType type,
        String title,
        String justification,
        BigDecimal estimatedCost,
        boolean approvalCommentRequired,
        String requester,
        String requesterName,
        RequestStatus status,
        String approver,
        Instant decidedAt,
        String decisionComment,
        Long ticketId,
        Long version,
        Instant createdAt) {

    public static ServiceRequestResponse from(ServiceRequest request) {
        return new ServiceRequestResponse(
                request.getId(),
                request.getType(),
                request.getTitle(),
                request.getJustification(),
                request.getEstimatedCost(),
                request.requiresApprovalComment(),
                request.getRequester().getUsername(),
                request.getRequester().getFullName(),
                request.getStatus(),
                request.getApprover() == null ? null : request.getApprover().getUsername(),
                request.getDecidedAt(),
                request.getDecisionComment(),
                request.getTicket() == null ? null : request.getTicket().getId(),
                request.getVersion(),
                request.getCreatedAt());
    }
}
