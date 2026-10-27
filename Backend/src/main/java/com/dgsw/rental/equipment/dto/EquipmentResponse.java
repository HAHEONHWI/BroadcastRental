package com.dgsw.rental.equipment.dto;

import com.dgsw.rental.equipment.repository.EquipmentRow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/**
 * 장비 한 건. qty 는 보유 수량(분실 제외), avail 은 조회 기간에 빌릴 수 있는 수량,
 * rented 는 그 기간에 대여·예약된 수량, repair 는 수리 중인 수량
 */
public record EquipmentResponse(
	Long id,
	String assetNo,
	String name,
	@Schema(nullable = true) String model,
	@Schema(nullable = true) String maker,
	Long categoryId,
	String category,
	String categoryIcon,
	Long locationId,
	String location,
	int qty,
	int avail,
	int rented,
	int repair,
	EquipmentState status,
	@Schema(nullable = true) LocalDate acquiredOn,
	/** 사진 주소. 사진을 바꾸면 v 값이 바뀐다 */
	@Schema(nullable = true) String imageUrl
) {

	public static EquipmentResponse from(EquipmentRow r) {
		int normal = r.qty() - r.repair();
		EquipmentState state;
		if ("DISPOSED".equals(r.status())) {
			state = EquipmentState.DISPOSED;
		} else if ("UNAVAILABLE".equals(r.status()) || r.qty() == 0) {
			state = EquipmentState.UNAVAILABLE;
		} else if (normal == 0) {
			state = EquipmentState.REPAIR;
		} else if (normal - r.busy() <= 0) {
			state = EquipmentState.RENTED;
		} else {
			state = EquipmentState.AVAILABLE;
		}
		int avail = state == EquipmentState.AVAILABLE ? normal - r.busy() : 0;
		return new EquipmentResponse(r.id(), r.assetNo(), r.name(), r.model(), r.maker(), r.categoryId(), r.category(),
			r.categoryIcon(), r.locationId(), r.location(), r.qty(), avail, r.busy(), r.repair(), state, r.acquiredOn(), imageUrl(r));
	}

	private static String imageUrl(EquipmentRow r) {
		if (r.imagePath() == null) {
			return null;
		}
		String file = r.imagePath().substring(r.imagePath().lastIndexOf('/') + 1);
		return "/api/equipments/%d/image?v=%s".formatted(r.id(), file.substring(0, Math.min(8, file.length())));
	}
}
