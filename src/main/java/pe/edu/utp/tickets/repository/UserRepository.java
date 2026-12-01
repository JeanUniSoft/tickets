package pe.edu.utp.tickets.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pe.edu.utp.tickets.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    // Con los roles ya cargados: se usan fuera de la consulta (login, comprobar si es técnico)
    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesByUsername(String username);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(Long id);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    // Usuarios que tienen un rol (por ejemplo, los técnicos para el combo de asignación)
    @EntityGraph(attributePaths = "roles")
    @Query("select distinct u from User u join u.roles r where r.name = :role order by u.fullName")
    List<User> findByRoleName(@Param("role") String role);
}
