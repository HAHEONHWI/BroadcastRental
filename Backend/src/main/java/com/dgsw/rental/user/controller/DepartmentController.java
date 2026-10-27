package com.dgsw.rental.user.controller;

import com.dgsw.rental.user.dto.DepartmentResponse;
import com.dgsw.rental.user.service.DepartmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "부서")
@RestController
@RequiredArgsConstructor
public class DepartmentController {

	private final DepartmentService departmentService;

	@Operation(summary = "부서 트리", description = "회원가입 화면에서 쓴다. 로그인 없이 호출할 수 있다")
	@GetMapping("/api/departments")
	public List<DepartmentResponse> departments() {
		return departmentService.tree();
	}
}
