package com.dgsw.rental.equipment.dto;

/**
 * 홈 화면 장비 현황 (폐기 장비 제외). 수량은 모두 유닛 단위.
 * repairItemCount 는 수리 중인 유닛이 있는 장비 수, overdueCount 는 연체 중인 대여 건수
 */
public record HomeSummaryResponse(
	int itemCount, int totalUnits, int availableUnits, int rentedUnits, long overdueCount, int repairUnits, int repairItemCount
) {
}
