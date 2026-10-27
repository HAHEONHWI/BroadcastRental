package com.dgsw.rental.reservation.dto;

/** 관리자 대여 화면 상단의 상태별 건수 */
public record AdminReservationSummary(long requested, long approved, long checkedOut, long returnRequested, long overdue) {
}
