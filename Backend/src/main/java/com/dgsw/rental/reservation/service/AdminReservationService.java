package com.dgsw.rental.reservation.service;

import com.dgsw.rental.approval.ApprovalService;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotificationService.ReservationApproved;
import com.dgsw.rental.notify.NotifyKind;
import com.dgsw.rental.reservation.domain.Reservation;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.dto.AdminReservationResponse;
import com.dgsw.rental.reservation.dto.AdminReservationSummary;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository;
import com.dgsw.rental.reservation.repository.ReservationRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminReservationService {

	/** 관리자 처리 동작. 화면 문구는 label */
	public enum Action {
		APPROVE("승인"), REJECT("반려"), CHECKOUT("출고"), RETURN("반납 처리"), CANCEL("취소");

		private final String label;

		Action(String label) {
			this.label = label;
		}

		public static Action parse(String value) {
			for (Action a : values()) {
				if (a.name().equalsIgnoreCase(value)) {
					return a;
				}
			}
			throw new ApiException(ErrorCode.INVALID_INPUT, "알 수 없는 처리입니다: " + value);
		}
	}

	private final ReservationRepository reservationRepository;
	private final ReservationQueryRepository reservationQueryRepository;
	private final AuditLogger auditLogger;
	private final NotificationService notificationService;
	private final StockAlert stockAlert;
	private final ApplicationEventPublisher events;
	private final ApprovalService approvalService;

	public PageResponse<AdminReservationResponse> list(List<ReservationStatus> statuses, int page, int size) {
		List<AdminReservationResponse> content = reservationQueryRepository.findForAdmin(statuses, page, size);
		return PageResponse.of(new PageImpl<>(content, PageRequest.of(page, size), reservationQueryRepository.countForAdmin(statuses)), r -> r);
	}

	public AdminReservationSummary summary() {
		Map<ReservationStatus, Long> c = reservationQueryRepository.countByStatus();
		return new AdminReservationSummary(c.getOrDefault(ReservationStatus.REQUESTED, 0L), c.getOrDefault(ReservationStatus.APPROVED, 0L),
			c.getOrDefault(ReservationStatus.CHECKED_OUT, 0L), c.getOrDefault(ReservationStatus.RETURN_REQUESTED, 0L),
			reservationQueryRepository.countOverdue());
	}

	/**
	 * 승인할 때 같은 유닛의 승인된 예약과 겹치면 DB 제약이 막고 409 RESERVATION_CONFLICT 가 된다.
	 * 결재선이 끝나기 전에 승인·반려·취소하면 남은 결재 단계는 전결로 건너뛴다.
	 */
	@Transactional
	public AdminReservationResponse handle(long adminId, long id, Action action) {
		Reservation r = find(id);
		switch (action) {
			case APPROVE -> r.approve(adminId);
			case REJECT -> r.reject(adminId);
			case CHECKOUT -> r.checkout(adminId);
			case RETURN -> r.markReturned(adminId);
			case CANCEL -> r.cancelByAdmin(adminId);
		}
		reservationRepository.flush();
		int skipped = action == Action.APPROVE || action == Action.REJECT || action == Action.CANCEL ? approvalService.close(id) : 0;
		auditLogger.log(adminId, "대여", "%s %s%s".formatted(r.getRentalNo(), action.label, skipped > 0 ? " (전결)" : ""));
		AdminReservationResponse result = reservationQueryRepository.findForAdmin(id);
		if (action == Action.APPROVE) {
			stockAlert.checkAfterBooking(result.items());
			events.publishEvent(new ReservationApproved(result.userId(),
				"[대여 승인] %s 대여가 승인되었습니다. 대여 기간은 %s ~ %s입니다. 방송실에서 장비를 수령하세요."
					.formatted(result.rentalNo(), result.start(), result.end())));
		}
		return result;
	}

	/** 연체자에게 반납 독촉 알림 */
	@Transactional
	public boolean remind(long adminId, long id) {
		Reservation reservation = find(id);
		if (!reservation.isOverdue(OffsetDateTime.now())) {
			throw new ApiException(ErrorCode.INVALID_STATE, "연체 중인 대여만 독촉할 수 있습니다.");
		}
		AdminReservationResponse r = reservationQueryRepository.findForAdmin(reservation.getId());
		boolean sent = notificationService.sendTo(NotifyKind.OVERDUE, r.userId(),
			"[반납 독촉] %s(%s)님, %s 대여 장비의 반납 기한(%s)이 지났습니다. 방송실에 반납해 주세요."
				.formatted(r.userName(), r.userLoginId(), r.rentalNo(), r.end()));
		auditLogger.log(adminId, "알림", "%s 반납 독촉%s".formatted(r.rentalNo(), sent ? "" : " (발송 채널 없음)"));
		return sent;
	}

	private Reservation find(long id) {
		return reservationRepository.findLockedById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "대여 내역을 찾을 수 없습니다."));
	}
}
