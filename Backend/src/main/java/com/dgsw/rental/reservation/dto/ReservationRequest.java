package com.dgsw.rental.reservation.dto;

import com.dgsw.rental.reservation.domain.ReservationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** 대여 신청. start, end 는 학교 시간대 날짜이고 end 날까지 쓴다(포함) */
public record ReservationRequest(
	@NotNull(message = "대여 구분을 선택하세요.")
	ReservationType type,

	@NotEmpty(message = "대여할 장비를 선택하세요.")
	@Size(max = 20, message = "한 번에 20종까지 신청할 수 있습니다.")
	List<@Valid ReservationItemRequest> items,

	@NotNull(message = "시작일을 선택하세요.")
	LocalDate start,

	@NotNull(message = "반납 예정일을 선택하세요.")
	LocalDate end,

	@NotBlank(message = "사용 목적을 입력하세요.")
	@Size(max = 200, message = "사용 목적은 200자 이하로 입력하세요.")
	String purpose,

	/** 긴급대여면 필수 */
	@Size(max = 200, message = "긴급 사유는 200자 이하로 입력하세요.")
	String urgentReason,

	@Size(max = 500, message = "비고는 500자 이하로 입력하세요.")
	String note,

	/** 일반대여에서 부서 기본 결재선 뒤에 덧붙일 결재자 (순서대로). 긴급대여는 무시한다 */
	@Size(max = 3, message = "결재자는 3명까지 추가할 수 있습니다.")
	List<Long> approverIds
) {

	public record ReservationItemRequest(
		@NotNull(message = "장비를 선택하세요.")
		Long equipmentId,

		@NotNull(message = "수량을 입력하세요.")
		@Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
		@Max(value = 20, message = "수량은 20개 이하로 입력하세요.")
		Integer qty
	) {
	}
}
