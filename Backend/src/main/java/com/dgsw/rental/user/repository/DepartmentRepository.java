package com.dgsw.rental.user.repository;

import com.dgsw.rental.user.domain.Department;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
}
