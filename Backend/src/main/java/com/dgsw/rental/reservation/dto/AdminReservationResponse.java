package com.dgsw.rental.reservation.dto;

import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.domain.ReservationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** 관리자 대여 목록 한 건. 신청자 정보 포함 */
public record AdminReservationResponse(
	Long id,
	String rentalNo,
	ReservationType type,
	ReservationStatus status,
	LocalDate start,
	LocalDate end,
	String purpose,
	@Schema(nullable = true) String urgentReason,
	@Schema(nullable = true) String note,
	List<ReservationItemResponse> items,
	Long userId,
	String userName,
	String userLoginId,
	@Schema(nullable = true) String departmentName,
	@Schema(nullable = true) String position,
	/** 긴급대여인데 아직 아무 관리자도 처리하지 않았으면 true (사후 승인 필요) */
	boolean needsPostApproval,
	OffsetDateTime createdAt
) {
}
