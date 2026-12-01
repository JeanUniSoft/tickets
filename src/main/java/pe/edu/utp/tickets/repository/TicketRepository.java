package pe.edu.utp.tickets.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pe.edu.utp.tickets.model.Ticket;
import pe.edu.utp.tickets.model.TicketStatus;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @Override
    @EntityGraph(attributePaths = {"category", "creator", "assignee"})
    Optional<Ticket> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"category", "creator", "assignee"})
    Page<Ticket> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"category", "creator", "assignee"})
    Page<Ticket> findByStatus(TicketStatus status, Pageable pageable);

    // Bandeja del técnico (flujo 1, asignación): sus tickets, opcionalmente filtrados por estado
    @EntityGraph(attributePaths = {"category", "creator", "assignee"})
    @Query("""
            select t from Ticket t
            where t.assignee.username = :assignee
              and (:status is null or t.status = :status)
            """)
    Page<Ticket> findAssignedTo(@Param("assignee") String assignee, @Param("status") TicketStatus status,
            Pageable pageable);
}
