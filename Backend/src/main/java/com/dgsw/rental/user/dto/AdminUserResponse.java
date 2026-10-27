package com.dgsw.rental.user.dto;

import com.dgsw.rental.user.domain.Department;
import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/** 관리자 화면의 사용자 행. createdAt 이 가입 신청일이다 */
public record AdminUserResponse(
	Long id,
	String loginId,
	String name,
	@Schema(nullable = true) String email,
	@Schema(nullable = true) String departmentName,
	@Schema(nullable = true) String position,
	Role role,
	UserStatus status,
	boolean active,
	@Schema(nullable = true) OffsetDateTime lastLoginAt,
	OffsetDateTime createdAt
) {

	public static AdminUserResponse from(User u) {
		Department d = u.getDepartment();
		return new AdminUserResponse(u.getId(), u.getLoginId(), u.getName(), u.getEmail(), d == null ? null : d.fullName(),
			u.getPosition(), u.getRole(), u.getStatus(), u.isActive(), u.getLastLoginAt(), u.getCreatedAt());
	}
}
