package com.dgsw.rental.reservation.scheduler;

import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotifyKind;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository.Borrower;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 연체 전환(매시 정각)과 반납 전날 알림(매일 09:00) */
@Component
@RequiredArgsConstructor
public class RentalScheduler {

	private final ReservationQueryRepository reservationQueryRepository;
	private final NotificationService notificationService;
	private final AuditLogger auditLogger;

	@Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
	@Transactional
	public int markOverdue() {
		List<Borrower> changed = reservationQueryRepository.markOverdue(OffsetDateTime.now());
		for (Borrower r : changed) {
			auditLogger.log(null, "대여", r.rentalNo() + " 연체 전환");
			notificationService.sendTo(NotifyKind.OVERDUE, r.userId(),
				"[연체] %s(%s)님의 %s 대여가 반납 기한을 넘겼습니다. 방송실에 반납해 주세요.".formatted(r.name(), r.loginId(), r.rentalNo()));
		}
		return changed.size();
	}

	@Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
	public void notifyReturnDue() {
		OffsetDateTime tomorrow = AppTime.startOf(AppTime.today().plusDays(1));
		for (Borrower r : reservationQueryRepository.findDueBetween(tomorrow, tomorrow.plusDays(1))) {
			notificationService.sendTo(NotifyKind.RETURN_DUE, r.userId(),
				"[반납 예정] %s(%s)님, %s 대여 장비는 내일까지 반납해 주세요.".formatted(r.name(), r.loginId(), r.rentalNo()));
		}
	}
}
