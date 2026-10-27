package com.dgsw.rental.equipment.service;

import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.dto.CategoryResponse;
import com.dgsw.rental.equipment.dto.EquipmentResponse;
import com.dgsw.rental.equipment.dto.EquipmentState;
import com.dgsw.rental.equipment.dto.HomeSummaryResponse;
import com.dgsw.rental.equipment.dto.LocationResponse;
import com.dgsw.rental.equipment.dto.ScheduleResponse;
import com.dgsw.rental.equipment.repository.EquipmentQueryRepository;
import com.dgsw.rental.equipment.repository.EquipmentQueryRepository.BookedDay;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EquipmentService {

	public static final int MAX_SCHEDULE_DAYS = 62;

	private final EquipmentQueryRepository equipmentQueryRepository;

	/**
	 * from, to 가 없으면 지금 시각 기준 수량. 있으면 그 기간(학교 시간대 from 0시 ~ to 다음 날 0시)에
	 * 빈 유닛이 있는 장비만 돌려준다.
	 */
	public List<EquipmentResponse> list(LocalDate from, LocalDate to) {
		if (from == null && to == null) {
			OffsetDateTime now = OffsetDateTime.now();
			return equipmentQueryRepository.findAll(now, now.plusSeconds(1)).stream().map(EquipmentResponse::from).toList();
		}
		if (from == null || to == null || to.isBefore(from)) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "기간을 다시 선택하세요.");
		}
		return equipmentQueryRepository.findAll(AppTime.startOf(from), AppTime.startOf(to.plusDays(1))).stream()
			.map(EquipmentResponse::from)
			.filter(e -> e.status() == EquipmentState.AVAILABLE)
			.toList();
	}

	public EquipmentResponse detail(long id) {
		OffsetDateTime now = OffsetDateTime.now();
		return equipmentQueryRepository.findById(id, now, now.plusSeconds(1)).map(EquipmentResponse::from)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "장비를 찾을 수 없습니다."));
	}

	public ScheduleResponse schedule(LocalDate from, int days, Long equipmentId) {
		LocalDate start = from == null ? AppTime.today() : from;
		Map<Long, List<Integer>> rows = new LinkedHashMap<>();
		for (BookedDay b : equipmentQueryRepository.bookedPerDay(start, days, equipmentId)) {
			List<Integer> booked = rows.computeIfAbsent(b.equipmentId(), k -> new ArrayList<>(Collections.nCopies(days, 0)));
			booked.set((int) ChronoUnit.DAYS.between(start, b.day()), b.booked());
		}
		return new ScheduleResponse(start, days, rows.entrySet().stream().map(e -> new ScheduleResponse.ScheduleRow(e.getKey(), e.getValue())).toList());
	}

	public HomeSummaryResponse summary() {
		List<EquipmentResponse> owned = list(null, null).stream().filter(e -> e.status() != EquipmentState.DISPOSED).toList();
		return new HomeSummaryResponse(
			owned.size(),
			owned.stream().mapToInt(EquipmentResponse::qty).sum(),
			owned.stream().mapToInt(EquipmentResponse::avail).sum(),
			owned.stream().mapToInt(EquipmentResponse::rented).sum(),
			equipmentQueryRepository.countOverdueReservations(),
			owned.stream().mapToInt(EquipmentResponse::repair).sum(),
			(int) owned.stream().filter(e -> e.repair() > 0).count());
	}

	public List<CategoryResponse> categories() {
		return equipmentQueryRepository.categories();
	}

	public List<LocationResponse> locations() {
		return equipmentQueryRepository.locations();
	}
}
