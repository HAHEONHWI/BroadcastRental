package com.dgsw.rental.equipment.controller;

import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.equipment.admin.AdminEquipmentService;
import com.dgsw.rental.equipment.dto.CategoryResponse;
import com.dgsw.rental.equipment.dto.EquipmentResponse;
import com.dgsw.rental.equipment.dto.HomeSummaryResponse;
import com.dgsw.rental.equipment.dto.LocationResponse;
import com.dgsw.rental.equipment.dto.ScheduleResponse;
import com.dgsw.rental.equipment.service.EquipmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 없이 볼 수 있는 장비 조회 API */
@Tag(name = "장비 조회")
@RestController
@RequiredArgsConstructor
public class EquipmentController {

	private final EquipmentService equipmentService;
	private final AdminEquipmentService adminEquipmentService;

	@Operation(summary = "장비 목록", description = "수량은 지금 기준. from, to(날짜)를 주면 그 기간에 빈 유닛이 있는 장비만 돌려주고 수량도 그 기간 기준이다")
	@GetMapping("/api/equipments")
	public List<EquipmentResponse> list(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return equipmentService.list(from, to);
	}

	@Operation(summary = "장비 상세")
	@GetMapping("/api/equipments/{id}")
	public EquipmentResponse detail(@PathVariable long id) {
		return equipmentService.detail(id);
	}

	@Operation(summary = "장비 사진", description = "imageUrl 로 부른다. 사진이 없으면 404")
	@GetMapping("/api/equipments/{id}/image")
	public ResponseEntity<Resource> image(@PathVariable long id) {
		Path file = adminEquipmentService.image(id);
		if (file == null) {
			throw new ApiException(ErrorCode.NOT_FOUND, "사진이 없습니다.");
		}
		Resource resource = new FileSystemResource(file);
		return ResponseEntity.ok()
			.contentType(MediaTypeFactory.getMediaType(resource).orElse(MediaType.APPLICATION_OCTET_STREAM))
			// 사진을 바꾸면 imageUrl 의 v 값이 바뀌므로 오래 캐시해도 된다
			.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
			.body(resource);
	}

	@Operation(summary = "대여 일정", description = "날짜별 예약 수량. from 이 없으면 오늘부터. equipmentId 를 주면 그 장비만")
	@GetMapping("/api/equipments/schedule")
	public ScheduleResponse schedule(
		@RequestParam(required = false) LocalDate from,
		@RequestParam(defaultValue = "21") @Min(1) @Max(EquipmentService.MAX_SCHEDULE_DAYS) int days,
		@RequestParam(required = false) Long equipmentId
	) {
		return equipmentService.schedule(from, days, equipmentId);
	}

	@Operation(summary = "홈 장비 현황")
	@GetMapping("/api/home/summary")
	public HomeSummaryResponse summary() {
		return equipmentService.summary();
	}

	@Operation(summary = "분류 목록")
	@GetMapping("/api/categories")
	public List<CategoryResponse> categories() {
		return equipmentService.categories();
	}

	@Operation(summary = "보관장소 목록")
	@GetMapping("/api/locations")
	public List<LocationResponse> locations() {
		return equipmentService.locations();
	}
}
