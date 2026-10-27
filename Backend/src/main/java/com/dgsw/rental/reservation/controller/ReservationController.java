package com.dgsw.rental.reservation.controller;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.dto.PublicRentalResponse;
import com.dgsw.rental.reservation.dto.ReservationRequest;
import com.dgsw.rental.reservation.dto.ReservationResponse;
import com.dgsw.rental.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "대여")
@RestController
@RequiredArgsConstructor
public class ReservationController {

	private final ReservationService reservationService;

	@Operation(summary = "대여 신청", description = "일반대여는 승인 대기(REQUESTED), 긴급대여는 바로 승인(APPROVED). 빈 유닛이 모자라면 409 RESERVATION_CONFLICT")
	@PostMapping("/api/reservations")
	@ResponseStatus(HttpStatus.CREATED)
	public ReservationResponse create(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @Valid @RequestBody ReservationRequest req) {
		return reservationService.create(user.id(), req);
	}

	@Operation(summary = "내 대여 내역", description = "최근 신청 순")
	@GetMapping("/api/reservations/me")
	public PageResponse<ReservationResponse> mine(
		@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user,
		@RequestParam(required = false) ReservationStatus status,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		return reservationService.mine(user.id(), status, page, size);
	}

	@Operation(summary = "신청 취소", description = "승인 대기(REQUESTED)일 때만. 아니면 409 INVALID_STATE")
	@DeleteMapping("/api/reservations/{id}")
	public ReservationResponse cancel(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long id) {
		return reservationService.cancel(user.id(), id);
	}

	@Operation(summary = "반납 신청", description = "대여중(CHECKED_OUT)이나 연체(OVERDUE)일 때만. 아니면 409 INVALID_STATE")
	@PostMapping("/api/reservations/{id}/return-request")
	public ReservationResponse requestReturn(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long id) {
		return reservationService.requestReturn(user.id(), id);
	}

	@Operation(summary = "홈 대여 현황", description = "진행 중인 대여를 시작일 순으로. 로그인 없이 볼 수 있고 신청자 정보는 없다")
	@GetMapping("/api/home/rentals")
	public List<PublicRentalResponse> ongoing(@RequestParam(defaultValue = "4") @Min(1) @Max(20) int limit) {
		return reservationService.ongoing(limit);
	}
}
