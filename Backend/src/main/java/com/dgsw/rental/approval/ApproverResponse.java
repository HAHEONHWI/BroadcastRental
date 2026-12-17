package com.dgsw.rental.approval;

import io.swagger.v3.oas.annotations.media.Schema;

/** 결재자로 고를 수 있는 사용자 */
public record ApproverResponse(
	long id,
	String name,
	@Schema(nullable = true) String departmentName,
	@Schema(nullable = true) String position
) {
}
