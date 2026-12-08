package app.bringover.domain.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    @Query("""
            SELECT u FROM User u LEFT JOIN u.manager m
            WHERE (:role IS NULL OR u.role = :role)
              AND (:active IS NULL OR u.active = :active)
              AND (:managerId IS NULL OR m.id = :managerId)
            ORDER BY u.id ASC
            """)
    List<User> findAllFiltered(
            @Param("role") Role role,
            @Param("active") Boolean active,
            @Param("managerId") Long managerId
    );

    @Query("""
            SELECT u FROM User u LEFT JOIN u.manager m
            WHERE (u.id = :managerId OR m.id = :managerId)
              AND (:role IS NULL OR u.role = :role)
              AND (:active IS NULL OR u.active = :active)
            ORDER BY u.id ASC
            """)
    List<User> findTeamFiltered(
            @Param("managerId") Long managerId,
            @Param("role") Role role,
            @Param("active") Boolean active
    );
}
