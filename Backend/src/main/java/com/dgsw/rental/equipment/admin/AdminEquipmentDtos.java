package com.dgsw.rental.equipment.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** 관리자 장비 관리 요청·응답 */
public final class AdminEquipmentDtos {

	private AdminEquipmentDtos() {
	}

	/** 등록할 때 qty 만큼 유닛을 만든다. 수정할 때 qty 를 늘리면 유닛을 더하고, 줄이는 것은 유닛 분실 처리로 한다 */
	public record EquipmentSaveRequest(
		@NotBlank(message = "장비명을 입력하세요.") @Size(max = 100, message = "장비명은 100자 이하로 입력하세요.") String name,
		@Size(max = 100, message = "모델은 100자 이하로 입력하세요.") String model,
		@Size(max = 50, message = "제조사는 50자 이하로 입력하세요.") String maker,
		@NotNull(message = "분류를 선택하세요.") Long categoryId,
		@NotNull(message = "보관장소를 선택하세요.") Long locationId,
		LocalDate acquiredOn,
		@NotNull(message = "수량을 입력하세요.") @Min(value = 1, message = "수량은 1 이상이어야 합니다.") @Max(value = 200, message = "수량은 200 이하로 입력하세요.") Integer qty
	) {
	}

	/** AVAILABLE 대여 가능, UNAVAILABLE 대여 막기. 폐기는 폐기 확정으로만 */
	public record EquipmentStatusRequest(@NotNull EquipmentAvailability status) {
	}

	public enum EquipmentAvailability {
		AVAILABLE, UNAVAILABLE
	}

	public enum UnitCondition {
		NORMAL, REPAIR, LOST
	}

	public record UnitResponse(Long id, @Schema(nullable = true) String serialNo, String qrCode, UnitCondition condition) {
	}

	public record UnitConditionRequest(@NotNull UnitCondition condition) {
	}

	public record CategoryRequest(
		@NotBlank(message = "분류명을 입력하세요.") @Size(max = 30, message = "분류명은 30자 이하로 입력하세요.") String name,
		@Size(max = 30) String icon
	) {
	}

	public record LocationRequest(
		@NotBlank(message = "보관장소 이름을 입력하세요.") @Size(max = 50, message = "이름은 50자 이하로 입력하세요.") String name,
		@Size(max = 50) String building,
		@Size(max = 30) String managerName
	) {
	}

	public record QrReissueRequest(@NotEmpty(message = "장비를 선택하세요.") List<Long> equipmentIds) {
	}

	/** 라벨 한 장 = 유닛 한 대 */
	public record QrLabelResponse(Long unitId, Long equipmentId, String assetNo, String equipmentName, String location, String qrCode) {
	}

	public enum InspectionType {
		REGULAR, ADHOC
	}

	public enum InspectionResult {
		OK, ISSUE, NEEDS_REPAIR
	}

	public record InspectionRequest(
		@NotNull(message = "장비를 선택하세요.") Long equipmentId,
		@NotNull InspectionType type,
		@NotNull(message = "점검일을 입력하세요.") LocalDate inspectedOn,
		@NotNull InspectionResult result,
		@Size(max = 500, message = "점검 내용은 500자 이하로 입력하세요.") String memo
	) {
	}

	public record InspectionResponse(Long id, Long equipmentId, String equipmentName, InspectionType type, LocalDate inspectedOn,
		InspectionResult result, @Schema(nullable = true) String memo, @Schema(nullable = true) String inspector) {
	}

	public enum RepairStage {
		RECEIVED, IN_PROGRESS, DONE
	}

	public record RepairRequest(
		@NotNull(message = "유닛을 선택하세요.") Long unitId,
		@NotBlank(message = "고장 증상을 입력하세요.") @Size(max = 200, message = "고장 증상은 200자 이하로 입력하세요.") String issue,
		@Size(max = 100) String vendor,
		LocalDate dueOn
	) {
	}

	public record RepairResponse(Long id, Long equipmentId, String equipmentName, @Schema(nullable = true) Long unitId,
		@Schema(nullable = true) String unitSerialNo, String issue, @Schema(nullable = true) String vendor, LocalDate receivedOn,
		@Schema(nullable = true) LocalDate dueOn, RepairStage stage) {
	}

	public enum DisposalState {
		REVIEW, DONE
	}

	public record DisposalRequest(
		@NotNull(message = "장비를 선택하세요.") Long equipmentId,
		@NotBlank(message = "폐기 사유를 입력하세요.") @Size(max = 200, message = "폐기 사유는 200자 이하로 입력하세요.") String reason
	) {
	}

	public record DisposalResponse(Long id, Long equipmentId, String equipmentName, String assetNo, String location, String reason,
		LocalDate requestedOn, DisposalState state) {
	}
}
