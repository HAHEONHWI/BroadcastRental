package com.dgsw.rental.reservation.controller;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.dto.AdminReservationResponse;
import com.dgsw.rental.reservation.dto.AdminReservationSummary;
import com.dgsw.rental.reservation.service.AdminReservationService;
import com.dgsw.rental.reservation.service.AdminReservationService.Action;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 - 대여")
@RestController
@RequestMapping("/api/admin/reservations")
@RequiredArgsConstructor
public class AdminReservationController {

	private final AdminReservationService adminReservationService;

	@Operation(summary = "대여 목록", description = "status 를 여러 번 주면 그 상태들만. 최근 신청 순")
	@GetMapping
	public PageResponse<AdminReservationResponse> list(
		@RequestParam(required = false) List<ReservationStatus> status,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "50") @Min(1) @Max(200) int size
	) {
		return adminReservationService.list(status, page, size);
	}

	@Operation(summary = "상태별 건수")
	@GetMapping("/summary")
	public AdminReservationSummary summary() {
		return adminReservationService.summary();
	}

	@Operation(summary = "대여 처리", description = "approve, reject, checkout, return, cancel. 허용되지 않는 상태 변경은 409 INVALID_STATE")
	@PatchMapping("/{id}/{action}")
	public AdminReservationResponse handle(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@PathVariable String action) {
		return adminReservationService.handle(admin.id(), id, Action.parse(action));
	}

	@Operation(summary = "반납 독촉 알림", description = "연체 중일 때만. sent 는 실제로 알림 채널로 보냈는지")
	@PostMapping("/{id}/remind")
	public Map<String, Boolean> remind(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		return Map.of("sent", adminReservationService.remind(admin.id(), id));
	}
}
