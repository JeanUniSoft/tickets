package pe.edu.utp.tickets.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pe.edu.utp.tickets.dto.AgentSatisfactionResponse;
import pe.edu.utp.tickets.model.SatisfactionSurvey;

public interface SatisfactionSurveyRepository extends JpaRepository<SatisfactionSurvey, Long> {

    boolean existsByTicketId(Long ticketId);

    @EntityGraph(attributePaths = {"ticket", "respondent", "agent", "followUpBy"})
    Optional<SatisfactionSurvey> findByTicketId(Long ticketId);

    @Override
    @EntityGraph(attributePaths = {"ticket", "respondent", "agent", "followUpBy"})
    Optional<SatisfactionSurvey> findById(Long id);

    // Flujo 3: encuestas, opcionalmente de un técnico (agent) y/o solo las que esperan seguimiento.
    // Las más recientes primero. Paginada con un count aparte (sin joins).
    @EntityGraph(attributePaths = {"ticket", "respondent", "agent", "followUpBy"})
    @Query(value = """
            select s from SatisfactionSurvey s
            where (:agent is null or s.agent.username = :agent)
              and (:pendingOnly = false or (s.followUpRequired = true and s.followUpAt is null))
            order by s.createdAt desc, s.id desc
            """,
            countQuery = """
            select count(s) from SatisfactionSurvey s
            where (:agent is null or s.agent.username = :agent)
              and (:pendingOnly = false or (s.followUpRequired = true and s.followUpAt is null))
            """)
    Page<SatisfactionSurvey> search(@Param("agent") String agent, @Param("pendingOnly") boolean pendingOnly,
            Pageable pageable);

    // Flujo 3: resultado por técnico. JPQL con agregados (count, avg, sum) y constructor del DTO
    @Query("""
            select new pe.edu.utp.tickets.dto.AgentSatisfactionResponse(
                a.username, a.fullName, count(s), avg(s.rating),
                sum(case when s.rating <= 2 then 1 else 0 end))
            from SatisfactionSurvey s join s.agent a
            group by a.username, a.fullName
            order by avg(s.rating) desc, a.username
            """)
    List<AgentSatisfactionResponse> summaryByAgent();
}
