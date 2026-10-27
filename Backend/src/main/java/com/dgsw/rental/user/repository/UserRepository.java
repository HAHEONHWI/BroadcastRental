package com.dgsw.rental.user.repository;

import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.domain.UserStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByLoginId(String loginId);

	boolean existsByLoginId(String loginId);

	boolean existsByRole(Role role);

	Page<User> findByStatus(UserStatus status, Pageable pageable);
}
