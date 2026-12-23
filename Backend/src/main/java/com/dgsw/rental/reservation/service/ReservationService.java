package com.dgsw.rental.reservation.service;

import com.dgsw.rental.approval.ApprovalService;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.reservation.domain.RentalPolicy;
import com.dgsw.rental.reservation.domain.Reservation;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.domain.ReservationType;
import com.dgsw.rental.reservation.dto.PublicRentalResponse;
import com.dgsw.rental.reservation.dto.ReservationRequest;
import com.dgsw.rental.reservation.dto.ReservationRequest.ReservationItemRequest;
import com.dgsw.rental.reservation.dto.ReservationResponse;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository;
import com.dgsw.rental.reservation.repository.ReservationRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {

	private static final DateTimeFormatter RENTAL_NO_MONTH = DateTimeFormatter.ofPattern("yyMM");

	private final ReservationRepository reservationRepository;
	private final ReservationQueryRepository reservationQueryRepository;
	private final StockAlert stockAlert;
	private final ApprovalService approvalService;

	/** 기간 규칙을 확인하고, 장비마다 그 기간에 비어 있는 유닛을 배정한다. 모자라면 409 RESERVATION_CONFLICT */
	@Transactional
	public ReservationResponse create(long userId, ReservationRequest req) {
		validatePeriod(req);
		if (req.type() == ReservationType.URGENT && !reservationQueryRepository.urgentRentalAllowed(userId)) {
			throw new ApiException(ErrorCode.FORBIDDEN, "소속 부서가 긴급대여 허용 대상으로 설정되지 않았습니다.");
		}
		List<Long> equipmentIds = req.items().stream().map(ReservationItemRequest::equipmentId).toList();
		if (equipmentIds.stream().distinct().count() != equipmentIds.size()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "같은 장비가 두 번 들어 있습니다.");
		}

		List<Long> line = req.type() == ReservationType.NORMAL ? approvalService.lineFor(userId, req.approverIds()) : List.of();

		Map<Long, String> statuses = reservationQueryRepository.lockEquipments(equipmentIds);
		OffsetDateTime from = AppTime.startOf(req.start());
		OffsetDateTime to = AppTime.startOf(req.end().plusDays(1));
		List<Long> unitIds = new ArrayList<>();
		for (ReservationItemRequest item : req.items()) {
			String status = statuses.get(item.equipmentId());
			if (status == null) {
				throw new ApiException(ErrorCode.NOT_FOUND, "장비를 찾을 수 없습니다.");
			}
			if (!"AVAILABLE".equals(status)) {
				throw new ApiException(ErrorCode.INVALID_STATE, "대여할 수 없는 장비가 있습니다.");
			}
			List<Long> free = reservationQueryRepository.freeUnits(item.equipmentId(), from, to, item.qty());
			if (free.size() < item.qty()) {
				throw new ApiException(ErrorCode.RESERVATION_CONFLICT,
					"선택한 기간에 빌릴 수 있는 수량이 부족합니다. (남은 수량 %d대)".formatted(free.size()));
			}
			unitIds.addAll(free);
		}

		String rentalNo = "R-%s-%03d".formatted(AppTime.today().format(RENTAL_NO_MONTH), reservationQueryRepository.nextRentalSeq());
		Reservation reservation = reservationRepository.saveAndFlush(Reservation.create(rentalNo, userId, req.type(), from, to,
			req.purpose().trim(), blankToNull(req.urgentReason()), blankToNull(req.note()), unitIds));
		if (req.type() == ReservationType.NORMAL) {
			approvalService.start(reservation, line);
		}
		ReservationResponse created = reservationQueryRepository.findById(reservation.getId());
		if (req.type() == ReservationType.URGENT) {
			stockAlert.checkAfterBooking(created.items());
		}
		return created;
	}

	public PageResponse<ReservationResponse> mine(long userId, ReservationStatus status, int page, int size) {
		List<ReservationResponse> content = reservationQueryRepository.findByUser(userId, status, page, size);
		long total = reservationQueryRepository.countByUser(userId, status);
		return PageResponse.of(new PageImpl<>(content, PageRequest.of(page, size), total), r -> r);
	}

	@Transactional
	public ReservationResponse cancel(long userId, long id) {
		Reservation reservation = findOwn(userId, id);
		reservation.cancel();
		reservationRepository.flush();
		approvalService.close(id);
		return reservationQueryRepository.findById(id);
	}

	@Transactional
	public ReservationResponse requestReturn(long userId, long id) {
		Reservation reservation = findOwn(userId, id);
		reservation.requestReturn();
		reservationRepository.flush();
		return reservationQueryRepository.findById(id);
	}

	public List<PublicRentalResponse> ongoing(int limit) {
		return reservationQueryRepository.findOngoing(limit);
	}

	private void validatePeriod(ReservationRequest req) {
		RentalPolicy policy = RentalPolicy.of(req.type());
		LocalDate today = AppTime.today();
		String label = req.type() == ReservationType.URGENT ? "긴급대여" : "일반대여";
		if (req.start().isBefore(today.plusDays(policy.firstStartOffset())) || req.start().isAfter(today.plusDays(policy.lastStartOffset()))) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "%s 시작일은 %s부터 %s 사이여야 합니다."
				.formatted(label, today.plusDays(policy.firstStartOffset()), today.plusDays(policy.lastStartOffset())));
		}
		if (req.end().isBefore(req.start())) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "반납 예정일이 시작일보다 빠릅니다.");
		}
		if (ChronoUnit.DAYS.between(req.start(), req.end()) + 1 > policy.maxDays()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "%s는 최대 %d일까지 빌릴 수 있습니다.".formatted(label, policy.maxDays()));
		}
		if (req.type() == ReservationType.URGENT && blankToNull(req.urgentReason()) == null) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "긴급 사유를 입력하세요.");
		}
	}

	/** 다른 사람의 예약은 있는지도 알려주지 않는다 */
	private Reservation findOwn(long userId, long id) {
		return reservationRepository.findLockedById(id).filter(r -> r.isOwnedBy(userId))
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "대여 내역을 찾을 수 없습니다."));
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
