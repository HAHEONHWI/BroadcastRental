package com.dgsw.rental.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 프론트는 HTTP 상태와 함께 이 code 값으로 메시지를 구분한다 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값을 확인하세요."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),
	LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
	LOGIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 1분 후 다시 시도하세요."),
	USER_PENDING(HttpStatus.FORBIDDEN, "관리자 승인 대기 중인 계정입니다."),
	USER_REJECTED(HttpStatus.FORBIDDEN, "가입이 거절된 계정입니다. 방송실에 문의하세요."),
	WRONG_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),
	USER_INACTIVE(HttpStatus.FORBIDDEN, "사용이 중지된 계정입니다. 방송실에 문의하세요."),
	DUPLICATE(HttpStatus.CONFLICT, "이미 존재합니다."),
	IN_USE(HttpStatus.CONFLICT, "사용 중이라 처리할 수 없습니다."),
	INVALID_STATE(HttpStatus.CONFLICT, "현재 상태에서는 처리할 수 없습니다."),
	RESERVATION_CONFLICT(HttpStatus.CONFLICT, "이미 예약된 기간입니다."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

	private final HttpStatus status;
	private final String message;
}
