package com.dgsw.rental.user.dto;

import com.dgsw.rental.user.domain.Department;
import java.util.List;

/** 부서 트리 노드. children 이 비어 있지 않으면 가입 때 하위 부서를 골라야 한다 */
public record DepartmentResponse(Long id, String name, List<DepartmentResponse> children) {

	public static DepartmentResponse from(Department d) {
		return new DepartmentResponse(d.getId(), d.getName(), d.getChildren().stream().map(DepartmentResponse::from).toList());
	}
}
