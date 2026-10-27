package com.dgsw.rental.reservation.dto;

import com.dgsw.rental.reservation.domain.ReservationStatus;
import java.time.LocalDate;
import java.util.List;

/** 홈 화면 "대여 현황"용. 로그인 없이 보이므로 신청자 정보와 목적은 넣지 않는다 */
public record PublicRentalResponse(Long id, ReservationStatus status, LocalDate start, LocalDate end, List<ReservationItemResponse> items) {
}
