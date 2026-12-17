package com.dgsw.rental.approval;

import com.dgsw.rental.approval.ApprovalRepository.Box;
import com.dgsw.rental.approval.ApprovalRepository.CurrentStep;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotifyKind;
import com.dgsw.rental.reservation.domain.Reservation;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.dto.AdminReservationResponse;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository;
import com.dgsw.rental.reservation.repository.ReservationRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일반대여 신청서의 전자결재. 결재선은 소속 부서의 기본 결재자(신청자가 뺄 수 없다)와 신청자가 덧붙인 결재자 순서다.
 * 결재선이 모두 승인하면 방송실 관리자가 최종 승인한다. 결재자는 대여를 승인 상태로 만들 수 없고, 반려만 바로 확정한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApprovalService {

	/** 부서 기본 결재선 최대 인원 */
	public static final int MAX_DEPARTMENT_APPROVERS = 5;
	/** 신청자가 덧붙일 수 있는 결재자 수 */
	public static final int MAX_EXTRA_APPROVERS = 3;

	private final ApprovalRepository approvalRepository;
	private final ReservationRepository reservationRepository;
	private final ReservationQueryRepository reservationQueryRepository;
	private final NotificationService notificationService;
	private final AuditLogger auditLogger;

	/** 신청서 작성 화면에 보여줄 내 부서의 기본 결재선 */
	public List<ApproverResponse> myDefaultLine(long userId) {
		return approvalRepository.approvers(approvalRepository.defaultLineFor(userId));
	}

	public List<ApproverResponse> search(long userId, String q) {
		return approvalRepository.search(q == null ? "" : q.trim(), userId, 20);
	}

	/** 기본 결재선 + 덧붙인 결재자. 신청자 본인, 중복, 결재할 수 없는 계정은 받지 않는다 */
	public List<Long> lineFor(long userId, List<Long> extraIds) {
		approvalRepository.lockDepartmentOf(userId);
		List<Long> line = new ArrayList<>(approvalRepository.defaultLineFor(userId));
		List<Long> extras = extraIds == null ? List.of() : extraIds;
		if (extras.size() > MAX_EXTRA_APPROVERS) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "결재자는 %d명까지 추가할 수 있습니다.".formatted(MAX_EXTRA_APPROVERS));
		}
		Set<Long> seen = new HashSet<>(line);
		for (Long id : extras) {
			if (id == null || id == userId) {
				throw new ApiException(ErrorCode.INVALID_INPUT, "본인은 결재자로 지정할 수 없습니다.");
			}
			if (!seen.add(id)) {
				throw new ApiException(ErrorCode.INVALID_INPUT, "같은 결재자가 두 번 들어 있습니다.");
			}
		}
		if (approvalRepository.activeUserIds(extras).size() != extras.size()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "결재할 수 없는 사용자가 있습니다.");
		}
		line.addAll(extras);
		return line;
	}

	/** 신청서를 결재선에 올린다. 결재선이 없으면 바로 관리자에게 승인을 요청한다 */
	@Transactional
	public void start(Reservation reservation, List<Long> line) {
		String applicantName = reservationQueryRepository.findForAdmin(reservation.getId()).userName();
		if (line.isEmpty()) {
			notificationService.send(NotifyKind.APPROVAL_REQUEST, "[승인 요청] %s 대여 신청이 들어왔습니다. (%s)"
				.formatted(reservation.getRentalNo(), applicantName));
			return;
		}
		approvalRepository.insertSteps(reservation.getId(), line);
		requestTurn(line.getFirst(), reservation.getRentalNo(), applicantName);
	}

	/** 지금 차례인 결재자만 결재한다. 반려는 신청서를 바로 반려하고, 마지막 승인은 관리자 최종 승인을 요청한다 */
	@Transactional
	public AdminReservationResponse decide(long userId, long reservationId, boolean approve, String comment) {
		Reservation reservation = reservationRepository.findLockedById(reservationId)
			.filter(r -> approvalRepository.inLine(reservationId, userId))
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "결재 문서를 찾을 수 없습니다."));
		if (reservation.getStatus() != ReservationStatus.REQUESTED) {
			throw new ApiException(ErrorCode.INVALID_STATE, "결재가 끝난 문서입니다.");
		}
		CurrentStep current = approvalRepository.currentStep(reservationId)
			.filter(s -> s.approverId() == userId)
			.orElseThrow(() -> new ApiException(ErrorCode.INVALID_STATE, "지금 결재할 차례가 아닙니다."));
		String memo = comment == null || comment.isBlank() ? null : comment.trim();
		if (!approve && memo == null) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "반려 사유를 입력하세요.");
		}
		OffsetDateTime now = OffsetDateTime.now();
		approvalRepository.decide(current.id(), approve ? ApprovalStepStatus.APPROVED : ApprovalStepStatus.REJECTED, memo, now);
		if (!approve) {
			reservation.reject(userId);
			reservationRepository.flush();
			approvalRepository.skipPending(reservationId, now);
		}
		auditLogger.log(userId, "대여", "%s %d단계 결재 %s".formatted(reservation.getRentalNo(), current.step(), approve ? "승인" : "반려"));

		AdminReservationResponse doc = reservationQueryRepository.findForAdmin(reservationId);
		if (approve) {
			approvalRepository.currentStep(reservationId).ifPresentOrElse(
				next -> requestTurn(next.approverId(), doc.rentalNo(), doc.userName()),
				() -> notificationService.send(NotifyKind.APPROVAL_REQUEST, "[최종 승인 요청] %s 대여 신청서(%s)의 결재가 끝났습니다. 최종 승인해 주세요."
					.formatted(doc.rentalNo(), doc.userName())));
		}
		return doc;
	}

	/** 결재선 밖에서(관리자 처리, 신청 취소) 결과가 정해지면 남은 단계를 닫는다. 건너뛴 단계 수 */
	@Transactional
	public int close(long reservationId) {
		return approvalRepository.skipPending(reservationId, OffsetDateTime.now());
	}

	public PageResponse<AdminReservationResponse> box(long userId, Box box, int page, int size) {
		List<AdminReservationResponse> content = reservationQueryRepository.findForAdmin(approvalRepository.box(userId, box, page, size));
		return PageResponse.of(new PageImpl<>(content, PageRequest.of(page, size), approvalRepository.countBox(userId, box)), r -> r);
	}

	public long pendingCount(long userId) {
		return approvalRepository.countBox(userId, Box.PENDING);
	}

	/** 결재선에 든 사람, 신청자, 관리자만 문서를 볼 수 있다 */
	public AdminReservationResponse document(long userId, boolean admin, long reservationId) {
		AdminReservationResponse doc = reservationRepository.findById(reservationId)
			.filter(r -> admin || r.isOwnedBy(userId) || approvalRepository.inLine(reservationId, userId))
			.map(r -> reservationQueryRepository.findForAdmin(reservationId))
			.orElse(null);
		if (doc == null) {
			throw new ApiException(ErrorCode.NOT_FOUND, "결재 문서를 찾을 수 없습니다.");
		}
		return doc;
	}

	private void requestTurn(long approverId, String rentalNo, String applicantName) {
		notificationService.sendTo(NotifyKind.APPROVAL_REQUEST, approverId,
			"[결재 요청] %s님의 장비 대여 신청서(%s)가 결재를 기다립니다. 결재함에서 확인해 주세요.".formatted(applicantName, rentalNo));
	}
}
