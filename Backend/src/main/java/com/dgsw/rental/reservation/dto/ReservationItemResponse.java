package com.dgsw.rental.reservation.dto;

/** 예약에 들어간 장비 한 종과 배정된 유닛 수 */
public record ReservationItemResponse(Long equipmentId, String assetNo, String equipmentName, String category, int qty) {
}
