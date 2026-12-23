package com.dgsw.rental.reservation.domain;

import com.dgsw.rental.common.entity.BaseTimeEntity;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 대여 신청 한 건. 기간은 [startAt, endAt) 이고 하루 단위로 저장한다 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 20)
	private String rentalNo;

	@Column(nullable = false)
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private ReservationType type;

	@Column(nullable = false)
	private OffsetDateTime startAt;

	@Column(nullable = false)
	private OffsetDateTime endAt;

	@Column(nullable = false, length = 200)
	private String purpose;

	@Column(length = 200)
	private String urgentReason;

	@Column(length = 500)
	private String note;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	private Long handledBy;

	@OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ReservationItem> items = new ArrayList<>();

	/**
	 * 일반대여는 승인 대기(유닛은 잡아 두되 비활성), 긴급대여는 바로 수령하므로 승인 상태로 만들고 유닛을 활성화한다.
	 * 긴급대여의 사후 승인은 handledBy 가 비어 있는 것으로 구분한다.
	 */
	public static Reservation create(String rentalNo, Long userId, ReservationType type, OffsetDateTime startAt, OffsetDateTime endAt,
		String purpose, String urgentReason, String note, List<Long> unitIds) {
		Reservation r = new Reservation();
		r.rentalNo = rentalNo;
		r.userId = userId;
		r.type = type;
		r.startAt = startAt;
		r.endAt = endAt;
		r.purpose = purpose;
		r.urgentReason = urgentReason;
		r.note = note;
		boolean urgent = type == ReservationType.URGENT;
		r.status = urgent ? ReservationStatus.APPROVED : ReservationStatus.REQUESTED;
		unitIds.forEach(unitId -> r.items.add(new ReservationItem(r, unitId, urgent)));
		return r;
	}

	public boolean isOwnedBy(Long userId) {
		return this.userId.equals(userId);
	}

	public void cancel() {
		require(status == ReservationStatus.REQUESTED, "승인 전에만 취소할 수 있습니다.");
		status = ReservationStatus.CANCELED;
	}

	/** 관리자 승인. 잡아 둔 유닛을 활성화하므로 겹치는 승인 예약이 있으면 DB 제약(no_overlap)이 막는다 */
	public void approve(Long adminId) {
		require(status == ReservationStatus.REQUESTED, "승인 대기 중인 신청만 승인할 수 있습니다.");
		status = ReservationStatus.APPROVED;
		items.forEach(ReservationItem::activate);
		handledBy = adminId;
	}

	public void reject(Long adminId) {
		require(status == ReservationStatus.REQUESTED, "승인 대기 중인 신청만 반려할 수 있습니다.");
		status = ReservationStatus.REJECTED;
		handledBy = adminId;
	}

	/** 출고(장비 전달). 긴급대여는 이때 처리한 관리자가 사후 승인한 것으로 본다 */
	public void checkout(Long adminId) {
		require(status == ReservationStatus.APPROVED, "승인된 대여만 출고할 수 있습니다.");
		status = ReservationStatus.CHECKED_OUT;
		handledBy = adminId;
	}

	public void markReturned(Long adminId) {
		require(status == ReservationStatus.CHECKED_OUT || status == ReservationStatus.RETURN_REQUESTED || status == ReservationStatus.OVERDUE,
			"대여 중인 장비만 반납 처리할 수 있습니다.");
		status = ReservationStatus.RETURNED;
		items.forEach(ReservationItem::deactivate);
		handledBy = adminId;
	}

	/** 관리자 취소. 출고 전(승인 대기, 승인)까지만 */
	public void cancelByAdmin(Long adminId) {
		require(status == ReservationStatus.REQUESTED || status == ReservationStatus.APPROVED, "출고 전에만 취소할 수 있습니다.");
		status = ReservationStatus.CANCELED;
		items.forEach(ReservationItem::deactivate);
		handledBy = adminId;
	}

	public void requestReturn() {
		require(status == ReservationStatus.CHECKED_OUT || status == ReservationStatus.OVERDUE, "대여 중인 장비만 반납 신청할 수 있습니다.");
		status = ReservationStatus.RETURN_REQUESTED;
	}

	public boolean isOverdue(OffsetDateTime now) {
		return status == ReservationStatus.OVERDUE
			|| ((status == ReservationStatus.CHECKED_OUT || status == ReservationStatus.RETURN_REQUESTED) && !endAt.isAfter(now));
	}

	/** 허용되지 않는 상태 변경은 409 INVALID_STATE */
	private static void require(boolean allowed, String message) {
		if (!allowed) {
			throw new ApiException(ErrorCode.INVALID_STATE, message);
		}
	}
}
