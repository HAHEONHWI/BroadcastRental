package com.dgsw.rental.reservation.service;

import com.dgsw.rental.equipment.dto.EquipmentResponse;
import com.dgsw.rental.equipment.service.EquipmentService;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotifyKind;
import com.dgsw.rental.reservation.dto.ReservationItemResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 예약이 확정(승인, 긴급대여)된 뒤 지금 빌릴 수 있는 수량이 0 이 된 장비가 있으면 재고 소진 알림을 보낸다 */
@Component
@RequiredArgsConstructor
public class StockAlert {

	private final EquipmentService equipmentService;
	private final NotificationService notificationService;

	public void checkAfterBooking(List<ReservationItemResponse> items) {
		for (ReservationItemResponse item : items) {
			EquipmentResponse eq = equipmentService.detail(item.equipmentId());
			if (eq.avail() == 0 && eq.qty() > 0) {
				notificationService.send(NotifyKind.OUT_OF_STOCK, "[재고 소진] %s(%s)의 대여 가능 수량이 0대입니다.".formatted(eq.name(), eq.assetNo()));
			}
		}
	}
}
