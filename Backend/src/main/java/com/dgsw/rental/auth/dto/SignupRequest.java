package com.dgsw.rental.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
	@NotBlank(message = "아이디를 입력하세요.")
	@Size(min = 4, max = 30, message = "아이디는 4~30자로 입력하세요.")
	@Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "아이디는 영문, 숫자, . _ - 만 쓸 수 있습니다.")
	String loginId,

	@NotBlank(message = "비밀번호를 입력하세요.")
	@Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력하세요.")
	String password,

	@NotBlank(message = "이름을 입력하세요.")
	@Size(max = 30, message = "이름은 30자 이하로 입력하세요.")
	String name,

	@Email(message = "이메일 형식이 아닙니다.")
	@Size(max = 100, message = "이메일은 100자 이하로 입력하세요.")
	String email,

	@NotNull(message = "부서를 선택하세요.")
	Long departmentId,

	/** 하위 부서(학년부)를 고른 경우 필수 */
	@Size(max = 50, message = "세부 직위는 50자 이하로 입력하세요.")
	String position
) {
}
