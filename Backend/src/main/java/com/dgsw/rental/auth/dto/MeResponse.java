package com.dgsw.rental.auth.dto;

import com.dgsw.rental.user.domain.Department;
import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import io.swagger.v3.oas.annotations.media.Schema;

/** departmentName 은 화면 표시용 전체 이름 (예: "방송부 2학년부") */
public record MeResponse(
	Long id,
	String loginId,
	String name,
	@Schema(nullable = true) String email,
	Role role,
	/** 초기 관리자처럼 부서가 없는 계정은 null */
	@Schema(nullable = true) Long departmentId,
	@Schema(nullable = true) String departmentName,
	@Schema(nullable = true) String position,
	/** 관리자가 초기화한 임시 비밀번호로 로그인했으면 true. 화면에서 비밀번호를 바꾸라고 안내한다 */
	boolean passwordTemporary,
	/** 소속 부서에 긴급대여가 명시적으로 허용된 경우만 true */
	boolean urgentRentalAllowed
) {

	public static MeResponse from(User u) {
		Department d = u.getDepartment();
		return new MeResponse(u.getId(), u.getLoginId(), u.getName(), u.getEmail(), u.getRole(),
			d == null ? null : d.getId(), d == null ? null : d.fullName(), u.getPosition(), u.isPasswordTemporary(),
			d != null && d.isUrgentRentalAllowed());
	}
}
