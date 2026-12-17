package com.dgsw.rental.approval;

/** PENDING 결재 전, APPROVED 승인, REJECTED 반려, SKIPPED 관리자 전결이나 취소로 건너뜀 */
public enum ApprovalStepStatus {
	PENDING, APPROVED, REJECTED, SKIPPED
}
