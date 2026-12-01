package pe.edu.utp.tickets.dto;

import java.time.Instant;

import pe.edu.utp.tickets.model.SatisfactionSurvey;

public record SurveyResponse(
        Long id,
        Long ticketId,
        String ticketTitle,
        String respondent,
        String agent,
        int rating,
        String comment,
        boolean followUpRequired,
        boolean followUpPending,
        String followUpNote,
        String followUpBy,
        Instant followUpAt,
        Instant createdAt) {

    public static SurveyResponse from(SatisfactionSurvey survey) {
        return new SurveyResponse(
                survey.getId(),
                survey.getTicket().getId(),
                survey.getTicket().getTitle(),
                survey.getRespondent().getUsername(),
                survey.getAgent().getUsername(),
                survey.getRating(),
                survey.getComment(),
                survey.isFollowUpRequired(),
                survey.isFollowUpPending(),
                survey.getFollowUpNote(),
                survey.getFollowUpBy() == null ? null : survey.getFollowUpBy().getUsername(),
                survey.getFollowUpAt(),
                survey.getCreatedAt());
    }
}
