package pe.edu.utp.tickets.dto;

// Flujo 3: resultado de un técnico (lo arma la consulta JPQL de SatisfactionSurveyRepository)
public record AgentSatisfactionResponse(
        String agent,
        String agentName,
        Long surveys,
        Double average,
        Long lowRatings) {

    // Constructor compacto: redondea el promedio a un decimal (4.666… -> 4.7)
    public AgentSatisfactionResponse {
        average = average == null ? 0.0 : Math.round(average * 10) / 10.0;
        lowRatings = lowRatings == null ? 0L : lowRatings;
    }
}
