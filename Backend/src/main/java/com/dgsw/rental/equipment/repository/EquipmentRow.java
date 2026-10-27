package com.dgsw.rental.equipment.repository;

import java.time.LocalDate;

/**
 * 장비 한 건과 유닛 수. qty 는 분실을 뺀 유닛 수, repair 는 수리 중인 유닛 수,
 * busy 는 조회 기간에 묶여 있는(UnitHolds.IN_PERIOD) 정상 유닛 수
 */
public record EquipmentRow(
	Long id, String assetNo, String name, String model, String maker, LocalDate acquiredOn, String status, String imagePath,
	Long categoryId, String category, String categoryIcon, Long locationId, String location,
	int qty, int repair, int busy
) {
}
