package com.dgsw.rental.reservation.domain;

/**
 * REQUESTED 승인 대기, APPROVED 승인(수령 전), CHECKED_OUT 대여중, RETURN_REQUESTED 반납 신청,
 * OVERDUE 연체, RETURNED 반납 완료, REJECTED 반려, CANCELED 취소
 */
public enum ReservationStatus {
	REQUESTED, APPROVED, CHECKED_OUT, RETURN_REQUESTED, OVERDUE, RETURNED, REJECTED, CANCELED
}
