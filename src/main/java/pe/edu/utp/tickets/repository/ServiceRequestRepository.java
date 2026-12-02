package pe.edu.utp.tickets.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pe.edu.utp.tickets.model.RequestStatus;
import pe.edu.utp.tickets.model.ServiceRequest;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    @Override
    @EntityGraph(attributePaths = {"requester", "approver", "ticket"})
    Optional<ServiceRequest> findById(Long id);

    // Flujo 1: bandeja de aprobaciones (requester null = todas) o "mis solicitudes" (requester = quien llama).
    // status null = todos los estados. Las más antiguas primero: se atienden en orden de llegada.
    // Paginada: la página trae las relaciones en la misma consulta (EntityGraph) y el total sale de un
    // count aparte, sin joins, para no contar filas de más.
    @EntityGraph(attributePaths = {"requester", "approver", "ticket"})
    @Query(value = """
            select r from ServiceRequest r
            where (:requester is null or r.requester.username = :requester)
              and (:status is null or r.status = :status)
            order by r.createdAt asc, r.id asc
            """,
            countQuery = """
            select count(r) from ServiceRequest r
            where (:requester is null or r.requester.username = :requester)
              and (:status is null or r.status = :status)
            """)
    Page<ServiceRequest> search(@Param("requester") String requester, @Param("status") RequestStatus status,
            Pageable pageable);
}
