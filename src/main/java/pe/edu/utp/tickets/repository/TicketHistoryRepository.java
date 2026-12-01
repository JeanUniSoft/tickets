package pe.edu.utp.tickets.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import pe.edu.utp.tickets.model.TicketHistory;

public interface TicketHistoryRepository extends JpaRepository<TicketHistory, Long> {

    // El historial de un ticket, del más antiguo al más reciente, con el actor ya cargado
    @EntityGraph(attributePaths = "actor")
    List<TicketHistory> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);
}
