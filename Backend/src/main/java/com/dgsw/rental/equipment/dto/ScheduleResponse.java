package com.dgsw.rental.equipment.dto;

import java.time.LocalDate;
import java.util.List;

/** from 부터 days 일 동안 장비별 예약 수량. booked[i] 는 from + i 일에 예약된 유닛 수. 예약이 없는 장비는 rows 에 없다 */
public record ScheduleResponse(LocalDate from, int days, List<ScheduleRow> rows) {

	public record ScheduleRow(Long equipmentId, List<Integer> booked) {
	}
}
