package com.dgsw.rental.user.repository;

import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.domain.UserStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByLoginId(String loginId);

	boolean existsByLoginId(String loginId);

	boolean existsByRole(Role role);

	Page<User> findByStatus(UserStatus status, Pageable pageable);

	@Query("""
		select u from User u
		where (:status is null or u.status = :status)
		  and (lower(u.name) like lower(concat('%', :q, '%')) or lower(u.loginId) like lower(concat('%', :q, '%')))
		""")
	Page<User> search(@Param("status") UserStatus status, @Param("q") String q, Pageable pageable);

	long countByRoleAndActiveTrueAndStatus(Role role, UserStatus status);

	boolean existsByDepartmentId(Long departmentId);
}
