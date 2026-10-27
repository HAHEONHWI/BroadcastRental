package com.dgsw.rental.user.controller;

import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.user.domain.UserStatus;
import com.dgsw.rental.user.dto.AdminUserResponse;
import com.dgsw.rental.user.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 - 사용자")
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

	private final AdminUserService adminUserService;

	@Operation(summary = "사용자 목록", description = "status=PENDING 이면 가입 승인 대기 목록. 먼저 가입한 순서")
	@GetMapping
	public PageResponse<AdminUserResponse> list(
		@RequestParam(required = false) UserStatus status,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		return adminUserService.list(status, page, size);
	}

	@Operation(summary = "가입 승인", description = "PENDING, REJECTED → ACTIVE. 이미 승인된 계정이면 409 INVALID_STATE")
	@PatchMapping("/{id}/approve")
	public AdminUserResponse approve(@PathVariable Long id) {
		return adminUserService.approve(id);
	}

	@Operation(summary = "가입 거절", description = "PENDING → REJECTED. 승인 대기가 아니면 409 INVALID_STATE")
	@PatchMapping("/{id}/reject")
	public AdminUserResponse reject(@PathVariable Long id) {
		return adminUserService.reject(id);
	}
}
