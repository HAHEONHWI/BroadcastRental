package com.dgsw.rental.equipment.admin;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.CategoryRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.DisposalRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.DisposalResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.EquipmentSaveRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.EquipmentStatusRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.LocationRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.QrLabelResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.QrReissueRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.RepairRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.RepairResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.UnitConditionRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.UnitResponse;
import com.dgsw.rental.equipment.dto.EquipmentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 관리자 장비 관리. 목록은 공용 GET /api/equipments 를 같이 쓴다 */
@Tag(name = "관리자 - 장비")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminEquipmentController {

	private final AdminEquipmentService service;
	private final MaintenanceService maintenance;

	@Operation(summary = "장비 등록", description = "자산번호(EQ-올해-0001)는 자동. qty 만큼 유닛을 만든다")
	@PostMapping("/equipments")
	@ResponseStatus(HttpStatus.CREATED)
	public EquipmentResponse create(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody EquipmentSaveRequest req) {
		return service.create(admin.id(), req);
	}

	@Operation(summary = "장비 수정", description = "qty 를 늘리면 유닛을 더한다. 줄이는 것은 유닛 분실 처리로")
	@PutMapping("/equipments/{id}")
	public EquipmentResponse update(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@Valid @RequestBody EquipmentSaveRequest req) {
		return service.update(admin.id(), id, req);
	}

	@Operation(summary = "장비 삭제", description = "대여·폐기 이력이 있으면 409 IN_USE (폐기 처리를 쓴다)")
	@DeleteMapping("/equipments/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		service.delete(admin.id(), id);
	}

	@Operation(summary = "장비 상태 변경", description = "AVAILABLE, UNAVAILABLE")
	@PatchMapping("/equipments/{id}/status")
	public EquipmentResponse status(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@Valid @RequestBody EquipmentStatusRequest req) {
		return service.setAvailability(admin.id(), id, req.status());
	}

	@Operation(summary = "장비 사진 업로드", description = "JPG, PNG, WEBP, 5MB 이하")
	@PostMapping(value = "/equipments/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public EquipmentResponse image(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@RequestPart("file") MultipartFile file) {
		return service.uploadImage(admin.id(), id, file);
	}

	@Operation(summary = "유닛 목록")
	@GetMapping("/equipments/{id}/units")
	public List<UnitResponse> units(@PathVariable long id) {
		return service.units(id);
	}

	@Operation(summary = "유닛 상태 변경", description = "NORMAL, REPAIR, LOST")
	@PatchMapping("/units/{unitId}")
	public UnitResponse unit(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long unitId,
		@Valid @RequestBody UnitConditionRequest req) {
		return service.setUnitCondition(admin.id(), unitId, req.condition());
	}

	@Operation(summary = "분류 추가")
	@PostMapping("/categories")
	@ResponseStatus(HttpStatus.CREATED)
	public void addCategory(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody CategoryRequest req) {
		service.addCategory(admin.id(), req);
	}

	@Operation(summary = "분류 삭제", description = "쓰는 장비가 있으면 409 IN_USE")
	@DeleteMapping("/categories/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteCategory(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		service.deleteCategory(admin.id(), id);
	}

	@Operation(summary = "보관장소 추가")
	@PostMapping("/locations")
	@ResponseStatus(HttpStatus.CREATED)
	public void addLocation(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody LocationRequest req) {
		service.addLocation(admin.id(), req);
	}

	@Operation(summary = "보관장소 삭제", description = "보관 중인 장비가 있으면 409 IN_USE")
	@DeleteMapping("/locations/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteLocation(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		service.deleteLocation(admin.id(), id);
	}

	@Operation(summary = "QR 재발급", description = "선택한 장비의 모든 유닛 QR 값을 새로 만든다. 바뀐 유닛 수를 돌려준다")
	@PostMapping("/qr/reissue")
	public Map<String, Integer> reissueQr(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody QrReissueRequest req) {
		return Map.of("units", service.reissueQr(admin.id(), req.equipmentIds()));
	}

	@Operation(summary = "QR 라벨", description = "유닛마다 한 장. 화면에서 QR 이미지로 그려 인쇄한다")
	@GetMapping("/qr/labels")
	public List<QrLabelResponse> qrLabels(@RequestParam List<Long> equipmentId) {
		return service.qrLabels(equipmentId);
	}

	@Operation(summary = "점검 이력 (최근 100건)")
	@GetMapping("/inspections")
	public List<InspectionResponse> inspections() {
		return maintenance.inspections();
	}

	@Operation(summary = "점검 등록")
	@PostMapping("/inspections")
	@ResponseStatus(HttpStatus.CREATED)
	public void addInspection(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody InspectionRequest req) {
		maintenance.addInspection(admin.id(), req);
	}

	@Operation(summary = "수리 목록 (최근 100건)")
	@GetMapping("/repairs")
	public List<RepairResponse> repairs() {
		return maintenance.repairs();
	}

	@Operation(summary = "수리 접수", description = "유닛이 수리중(REPAIR)이 된다")
	@PostMapping("/repairs")
	@ResponseStatus(HttpStatus.CREATED)
	public void addRepair(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody RepairRequest req) {
		maintenance.addRepair(admin.id(), req);
	}

	@Operation(summary = "수리 다음 단계", description = "접수 → 진행중 → 완료. 완료하면 유닛이 정상으로 돌아온다")
	@PatchMapping("/repairs/{id}/next")
	public Map<String, String> nextRepair(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		return Map.of("stage", maintenance.advanceRepair(admin.id(), id).name());
	}

	@Operation(summary = "폐기 목록 (최근 100건)")
	@GetMapping("/disposals")
	public List<DisposalResponse> disposals() {
		return maintenance.disposals();
	}

	@Operation(summary = "폐기 요청")
	@PostMapping("/disposals")
	@ResponseStatus(HttpStatus.CREATED)
	public void requestDisposal(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody DisposalRequest req) {
		maintenance.requestDisposal(admin.id(), req);
	}

	@Operation(summary = "폐기 확정", description = "진행 중인 대여가 있으면 409 IN_USE")
	@PatchMapping("/disposals/{id}/confirm")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void confirmDisposal(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		maintenance.confirmDisposal(admin.id(), id);
	}
}
