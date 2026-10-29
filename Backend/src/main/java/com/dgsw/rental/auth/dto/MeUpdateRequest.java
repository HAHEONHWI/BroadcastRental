package com.dgsw.rental.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** 본인이 바꿀 수 있는 정보. 이름·소속·직위는 관리자에게 요청한다. 이메일을 비우면 알림 메일을 받지 않는다 */
public record MeUpdateRequest(
	@Email(message = "이메일 형식이 아닙니다.")
	@Size(max = 100, message = "이메일은 100자 이하로 입력하세요.")
	String email
) {
}
