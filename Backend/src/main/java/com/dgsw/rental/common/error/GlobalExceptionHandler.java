package com.dgsw.rental.common.error;

import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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
		return ResponseEntity.status(e.getCode().getStatus()).body(problem(e.getCode(), e.getMessage()));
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

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnknown(Exception e) {
		log.error("Unhandled exception", e);
		return ResponseEntity.internalServerError().body(problem(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage()));
	}
}
