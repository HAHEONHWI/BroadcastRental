package com.dgsw.rental.equipment.admin;

import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.DisposalRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.DisposalResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.DisposalState;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionResult;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.InspectionType;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.RepairRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.RepairResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.RepairStage;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotifyKind;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 점검·수리·폐기. 수리를 접수하면 유닛이 수리중이 되고, 완료하면 정상으로 돌아온다 */
@Service
@RequiredArgsConstructor
@Transactional
public class MaintenanceService {

	private static final int RECENT = 100;

	private final NamedParameterJdbcTemplate jdbc;
	private final AdminEquipmentService adminEquipmentService;
	private final AuditLogger auditLogger;
	private final NotificationService notificationService;

	@Transactional(readOnly = true)
	public List<InspectionResponse> inspections() {
		return jdbc.query("""
			SELECT i.id, e.id AS equipment_id, e.name, i.type, i.inspected_on, i.result, i.memo, u.name AS inspector
			FROM inspection i JOIN equipment e ON e.id = i.equipment_id LEFT JOIN users u ON u.id = i.inspector_id
			ORDER BY i.inspected_on DESC, i.id DESC LIMIT :limit
			""", Map.of("limit", RECENT),
			(rs, n) -> new InspectionResponse(rs.getLong("id"), rs.getLong("equipment_id"), rs.getString("name"), InspectionType.valueOf(rs.getString("type")),
				rs.getObject("inspected_on", LocalDate.class), InspectionResult.valueOf(rs.getString("result")), rs.getString("memo"), rs.getString("inspector")));
	}

	public void addInspection(long adminId, InspectionRequest req) {
		String assetNo = adminEquipmentService.assetNo(req.equipmentId());
		Map<String, Object> p = new HashMap<>();
		p.put("eq", req.equipmentId());
		p.put("type", req.type().name());
		p.put("on", req.inspectedOn());
		p.put("result", req.result().name());
		p.put("memo", req.memo() == null || req.memo().isBlank() ? null : req.memo().trim());
		p.put("by", adminId);
		jdbc.update("INSERT INTO inspection (equipment_id, type, inspected_on, result, memo, inspector_id) VALUES (:eq, :type, :on, :result, :memo, :by)", p);
		auditLogger.log(adminId, "장비", "%s 점검 등록 (%s)".formatted(assetNo, req.result()));
	}

	@Transactional(readOnly = true)
	public List<RepairResponse> repairs() {
		return jdbc.query("""
			SELECT r.id, e.id AS equipment_id, e.name, r.unit_id, u.serial_no, r.issue, r.vendor, r.received_on, r.due_on, r.stage
			FROM repair r JOIN equipment e ON e.id = r.equipment_id LEFT JOIN equipment_unit u ON u.id = r.unit_id
			ORDER BY r.received_on DESC, r.id DESC LIMIT :limit
			""", Map.of("limit", RECENT),
			(rs, n) -> new RepairResponse(rs.getLong("id"), rs.getLong("equipment_id"), rs.getString("name"), (Long) rs.getObject("unit_id"),
				rs.getString("serial_no"), rs.getString("issue"), rs.getString("vendor"), rs.getObject("received_on", LocalDate.class),
				rs.getObject("due_on", LocalDate.class), RepairStage.valueOf(rs.getString("stage"))));
	}

	public void addRepair(long adminId, RepairRequest req) {
		List<Long> equipment = jdbc.queryForList("SELECT equipment_id FROM equipment_unit WHERE id = :id AND condition <> 'LOST'", Map.of("id", req.unitId()), Long.class);
		if (equipment.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "유닛을 찾을 수 없습니다.");
		}
		Map<String, Object> p = new HashMap<>();
		p.put("eq", equipment.getFirst());
		p.put("unit", req.unitId());
		p.put("issue", req.issue().trim());
		p.put("vendor", req.vendor() == null || req.vendor().isBlank() ? null : req.vendor().trim());
		p.put("received", AppTime.today());
		p.put("due", req.dueOn());
		jdbc.update("INSERT INTO repair (equipment_id, unit_id, issue, vendor, received_on, due_on) VALUES (:eq, :unit, :issue, :vendor, :received, :due)", p);
		jdbc.update("UPDATE equipment_unit SET condition = 'REPAIR', updated_at = now() WHERE id = :id", Map.of("id", req.unitId()));
		auditLogger.log(adminId, "장비", "%s 수리 접수: %s".formatted(adminEquipmentService.assetNo(equipment.getFirst()), req.issue().trim()));
	}

	/** 접수 → 진행중 → 완료. 완료하면 유닛을 정상으로 돌리고 알림을 보낸다 */
	public RepairStage advanceRepair(long adminId, long id) {
		List<Map<String, Object>> rows = jdbc.queryForList("SELECT r.stage, r.unit_id, e.name FROM repair r JOIN equipment e ON e.id = r.equipment_id WHERE r.id = :id", Map.of("id", id));
		if (rows.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "수리 건을 찾을 수 없습니다.");
		}
		RepairStage stage = RepairStage.valueOf((String) rows.getFirst().get("stage"));
		RepairStage next = switch (stage) {
			case RECEIVED -> RepairStage.IN_PROGRESS;
			case IN_PROGRESS -> RepairStage.DONE;
			case DONE -> throw new ApiException(ErrorCode.INVALID_STATE, "이미 완료된 수리입니다.");
		};
		jdbc.update("UPDATE repair SET stage = :stage, updated_at = now() WHERE id = :id", Map.of("stage", next.name(), "id", id));
		String name = (String) rows.getFirst().get("name");
		if (next == RepairStage.DONE) {
			Object unitId = rows.getFirst().get("unit_id");
			if (unitId != null) {
				jdbc.update("UPDATE equipment_unit SET condition = 'NORMAL', updated_at = now() WHERE id = :id AND condition = 'REPAIR'", Map.of("id", unitId));
			}
			notificationService.send(NotifyKind.REPAIR_DONE, "[수리 완료] %s 수리가 끝나 다시 대여할 수 있습니다.".formatted(name));
		}
		auditLogger.log(adminId, "장비", "%s 수리 단계 변경: %s".formatted(name, next));
		return next;
	}

	@Transactional(readOnly = true)
	public List<DisposalResponse> disposals() {
		return jdbc.query("""
			SELECT d.id, e.id AS equipment_id, e.name, e.asset_no, l.name AS location, d.reason, d.requested_on, d.state
			FROM disposal d JOIN equipment e ON e.id = d.equipment_id JOIN location l ON l.id = e.location_id
			ORDER BY d.requested_on DESC, d.id DESC LIMIT :limit
			""", Map.of("limit", RECENT),
			(rs, n) -> new DisposalResponse(rs.getLong("id"), rs.getLong("equipment_id"), rs.getString("name"), rs.getString("asset_no"),
				rs.getString("location"), rs.getString("reason"), rs.getObject("requested_on", LocalDate.class), DisposalState.valueOf(rs.getString("state"))));
	}

	public void requestDisposal(long adminId, DisposalRequest req) {
		String assetNo = adminEquipmentService.assetNo(req.equipmentId());
		boolean pending = Boolean.TRUE.equals(jdbc.queryForObject("""
			SELECT EXISTS (SELECT 1 FROM disposal WHERE equipment_id = :id AND state = 'REVIEW')
			    OR EXISTS (SELECT 1 FROM equipment WHERE id = :id AND status = 'DISPOSED')
			""", Map.of("id", req.equipmentId()), Boolean.class));
		if (pending) {
			throw new ApiException(ErrorCode.DUPLICATE, "이미 폐기 요청했거나 폐기된 장비입니다.");
		}
		jdbc.update("INSERT INTO disposal (equipment_id, reason, requested_on) VALUES (:id, :reason, :on)",
			Map.of("id", req.equipmentId(), "reason", req.reason().trim(), "on", AppTime.today()));
		auditLogger.log(adminId, "장비", "%s 폐기 요청: %s".formatted(assetNo, req.reason().trim()));
	}

	/** 진행 중인 대여가 있으면 확정할 수 없다. 확정하면 장비 상태가 폐기가 된다 */
	public void confirmDisposal(long adminId, long id) {
		List<Long> eq = jdbc.queryForList("SELECT equipment_id FROM disposal WHERE id = :id AND state = 'REVIEW'", Map.of("id", id), Long.class);
		if (eq.isEmpty()) {
			throw new ApiException(ErrorCode.INVALID_STATE, "검토 중인 폐기 요청이 아닙니다.");
		}
		if (adminEquipmentService.hasOngoingReservation(eq.getFirst())) {
			throw new ApiException(ErrorCode.IN_USE, "진행 중인 대여가 있어 폐기할 수 없습니다.");
		}
		jdbc.update("UPDATE disposal SET state = 'DONE', confirmed_by = :by WHERE id = :id", Map.of("by", adminId, "id", id));
		jdbc.update("UPDATE equipment SET status = 'DISPOSED', updated_at = now() WHERE id = :id", Map.of("id", eq.getFirst()));
		auditLogger.log(adminId, "장비", "%s 폐기 확정".formatted(adminEquipmentService.assetNo(eq.getFirst())));
	}
}
