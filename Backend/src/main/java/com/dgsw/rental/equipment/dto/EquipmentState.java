package com.dgsw.rental.equipment.dto;

/**
 * 화면에 보여주는 장비 상태. DB의 장비 상태와 유닛 상태, 예약을 합쳐서 계산한다.
 * AVAILABLE 대여가능, RENTED 정상 유닛이 모두 대여·예약 중, REPAIR 정상 유닛 없이 수리 중,
 * UNAVAILABLE 관리자가 막았거나 유닛이 없음, DISPOSED 폐기
 */
public enum EquipmentState {
	AVAILABLE, RENTED, REPAIR, UNAVAILABLE, DISPOSED
}
