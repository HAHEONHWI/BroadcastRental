package com.dgsw.rental.common.error;

import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** 모든 에러를 ProblemDetail + code 필드 형식으로 통일한다 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	public static ProblemDetail problem(ErrorCode code, String message) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(code.getStatus(), message);
		pd.setProperty("code", code.name());
		return pd;
	}

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ProblemDetail> handleApi(ApiException e) {
		ResponseEntity.BodyBuilder response = ResponseEntity.status(e.getCode().getStatus());
		if (e.getCode() == ErrorCode.LOGIN_RATE_LIMITED) response.header(HttpHeaders.RETRY_AFTER, "60");
		return response.body(problem(e.getCode(), e.getMessage()));
	}

	/** 이중 예약 제약(no_overlap) 위반은 409 RESERVATION_CONFLICT로 바꾼다 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ProblemDetail> handleIntegrity(DataIntegrityViolationException e) {
		String cause = String.valueOf(e.getMostSpecificCause().getMessage());
		ErrorCode code = cause.contains("no_overlap") ? ErrorCode.RESERVATION_CONFLICT : ErrorCode.DUPLICATE;
		return ResponseEntity.status(code.getStatus()).body(problem(code, code.getMessage()));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail pd = problem(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.getMessage());
		Map<String, String> fields = e.getBindingResult().getFieldErrors().stream()
			.collect(Collectors.toMap(f -> f.getField(), f -> String.valueOf(f.getDefaultMessage()), (a, b) -> a));
		pd.setProperty("fields", fields);
		return ResponseEntity.badRequest().body(pd);
	}

	/** Spring MVC 기본 예외(잘못된 파라미터, 없는 경로, 메서드 불일치 등)에도 code 를 붙인다 */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		// 일부 예외는 body 없이 넘어오고, 부모 클래스가 예외의 ProblemDetail 을 꺼내 쓴다
		if (body == null && e instanceof ErrorResponse er) {
			body = er.getBody();
		}
		if (body instanceof ProblemDetail pd && (pd.getProperties() == null || !pd.getProperties().containsKey("code"))) {
			ErrorCode code = switch (status.value()) {
				case 401 -> ErrorCode.UNAUTHORIZED;
				case 403 -> ErrorCode.FORBIDDEN;
				case 404 -> ErrorCode.NOT_FOUND;
				default -> status.is4xxClientError() ? ErrorCode.INVALID_INPUT : ErrorCode.INTERNAL_ERROR;
			};
			pd.setProperty("code", code.name());
			if (code == ErrorCode.INVALID_INPUT || code == ErrorCode.INTERNAL_ERROR) {
				pd.setDetail(code.getMessage());
			}
		}
		return super.handleExceptionInternal(e, body, headers, status, request);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnknown(Exception e) {
		log.error("Unhandled exception", e);
		return ResponseEntity.internalServerError().body(problem(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage()));
	}
}
