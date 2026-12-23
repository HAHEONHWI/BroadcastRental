package com.dgsw.rental.approval;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/** 결재선의 한 단계. departmentName 은 "방송부 2학년부" 같은 전체 이름 */
public record ApprovalStepResponse(
	int step,
	long approverId,
	String approverName,
	@Schema(nullable = true) String departmentName,
	@Schema(nullable = true) String position,
	ApprovalStepStatus status,
	@Schema(nullable = true) String comment,
	@Schema(nullable = true) OffsetDateTime decidedAt
) {
}
