package com.dgsw.rental.user.repository;

import com.dgsw.rental.user.domain.Department;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

	List<Department> findByParentIsNullOrderBySortOrderAscIdAsc();
}
