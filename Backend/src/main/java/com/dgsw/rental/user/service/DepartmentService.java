package com.dgsw.rental.user.service;

import com.dgsw.rental.user.dto.DepartmentResponse;
import com.dgsw.rental.user.repository.DepartmentRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DepartmentService {

	private final DepartmentRepository departmentRepository;

	public List<DepartmentResponse> tree() {
		return departmentRepository.findByParentIsNullOrderBySortOrderAscIdAsc().stream().map(DepartmentResponse::from).toList();
	}
}
