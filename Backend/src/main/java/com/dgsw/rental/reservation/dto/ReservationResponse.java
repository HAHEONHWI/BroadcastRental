package com.dgsw.rental.reservation.dto;

import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.domain.ReservationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** 내 대여 한 건. start, end 는 학교 시간대 날짜(end 포함) */
public record ReservationResponse(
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
	OffsetDateTime createdAt
) {
}
