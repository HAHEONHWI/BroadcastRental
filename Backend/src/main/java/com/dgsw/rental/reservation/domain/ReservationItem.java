package com.dgsw.rental.reservation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 예약에 배정된 실물 유닛 한 대. active 인 항목끼리는 같은 유닛의 기간이 겹칠 수 없다(DB 제약 no_overlap).
 * 일반대여는 승인될 때 active 가 되고, 긴급대여는 신청과 동시에 active 다.
 */
@Getter
@Entity
@Table(name = "reservation_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReservationItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reservation_id", nullable = false)
	private Reservation reservation;

	@Column(nullable = false)
	private Long unitId;

	@Column(nullable = false)
	private OffsetDateTime startAt;

	@Column(nullable = false)
	private OffsetDateTime endAt;

	@Column(nullable = false)
	private boolean active;

	ReservationItem(Reservation reservation, Long unitId, boolean active) {
		this.reservation = reservation;
		this.unitId = unitId;
		this.startAt = reservation.getStartAt();
		this.endAt = reservation.getEndAt();
		this.active = active;
	}

	void activate() {
		this.active = true;
	}

	void deactivate() {
		this.active = false;
	}
}
