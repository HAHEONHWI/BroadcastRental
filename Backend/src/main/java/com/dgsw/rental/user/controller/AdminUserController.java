package com.dgsw.rental.user.controller;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.UserStatus;
import com.dgsw.rental.user.dto.AdminUserResponse;
import com.dgsw.rental.user.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
		@RequestParam(required = false) String q,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		return adminUserService.list(status, q, page, size);
	}

	@Operation(summary = "가입 승인", description = "PENDING, REJECTED → ACTIVE. 이미 승인된 계정이면 409 INVALID_STATE")
	@PatchMapping("/{id}/approve")
	public AdminUserResponse approve(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable Long id) {
		return adminUserService.approve(admin.id(), id);
	}

	@Operation(summary = "가입 거절", description = "PENDING → REJECTED. 승인 대기가 아니면 409 INVALID_STATE")
	@PatchMapping("/{id}/reject")
	public AdminUserResponse reject(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable Long id) {
		return adminUserService.reject(admin.id(), id);
	}

	@Operation(summary = "권한 변경", description = "USER, ADMIN. 내 계정이거나 마지막 관리자면 409. 바꾸면 그 사용자는 다시 로그인해야 한다")
	@PatchMapping("/{id}/role")
	public AdminUserResponse role(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable Long id,
		@Valid @RequestBody RoleRequest req) {
		return adminUserService.changeRole(admin.id(), id, req.role());
	}

	@Operation(summary = "계정 활성 변경", description = "비활성 계정은 로그인할 수 없고, 로그인 중이면 세션이 끊긴다")
	@PatchMapping("/{id}/active")
	public AdminUserResponse active(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable Long id,
		@Valid @RequestBody ActiveRequest req) {
		return adminUserService.changeActive(admin.id(), id, req.active());
	}

	@Operation(summary = "비밀번호 초기화", description = "임시 비밀번호(10자)를 만들어 돌려준다. 그 사용자의 로그인은 끊긴다. 내 계정이면 409")
	@PostMapping("/{id}/password-reset")
	public PasswordResetResponse resetPassword(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable Long id) {
		return new PasswordResetResponse(adminUserService.resetPassword(admin.id(), id));
	}

	public record PasswordResetResponse(String temporaryPassword) {
	}

	public record RoleRequest(@NotNull Role role) {
	}

	public record ActiveRequest(@NotNull Boolean active) {
	}
}
