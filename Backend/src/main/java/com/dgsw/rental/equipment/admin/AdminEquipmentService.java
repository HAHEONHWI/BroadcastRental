package com.dgsw.rental.equipment.admin;

import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.common.storage.FileStorage;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.CategoryRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.EquipmentAvailability;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.EquipmentSaveRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.LocationRequest;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.QrLabelResponse;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.UnitCondition;
import com.dgsw.rental.equipment.admin.AdminEquipmentDtos.UnitResponse;
import com.dgsw.rental.equipment.dto.EquipmentResponse;
import com.dgsw.rental.equipment.service.EquipmentService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 관리자 장비 관리: 장비·유닛·사진·분류·보관장소·QR. 변경은 모두 감사 로그에 남긴다 */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminEquipmentService {

	private static final Map<String, String> IMAGE_TYPES = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
	private static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024;
	/** 이 상태의 예약이 있으면 장비를 폐기·삭제할 수 없다 */
	private static final List<String> ONGOING = List.of("REQUESTED", "APPROVED", "CHECKED_OUT", "RETURN_REQUESTED", "OVERDUE");

	private final NamedParameterJdbcTemplate jdbc;
	private final EquipmentService equipmentService;
	private final AuditLogger auditLogger;
	private final FileStorage fileStorage;

	public EquipmentResponse create(long adminId, EquipmentSaveRequest req) {
		requireCatalog(req.categoryId(), req.locationId());
		String assetNo = nextAssetNo();
		Long id = jdbc.queryForObject("""
			INSERT INTO equipment (asset_no, category_id, location_id, name, model, maker, acquired_on)
			VALUES (:assetNo, :categoryId, :locationId, :name, :model, :maker, :acquiredOn) RETURNING id
			""", saveParams(req).addValue("assetNo", assetNo), Long.class);
		addUnits(id, assetNo, req.qty());
		auditLogger.log(adminId, "장비", "%s %s 등록 (%d대)".formatted(assetNo, req.name().trim(), req.qty()));
		return equipmentService.detail(id);
	}

	public EquipmentResponse update(long adminId, long id, EquipmentSaveRequest req) {
		String assetNo = assetNo(id);
		requireCatalog(req.categoryId(), req.locationId());
		jdbc.update("""
			UPDATE equipment SET name = :name, model = :model, maker = :maker, category_id = :categoryId, location_id = :locationId,
			       acquired_on = :acquiredOn, updated_at = now()
			WHERE id = :id
			""", saveParams(req).addValue("id", id));
		int current = jdbc.queryForObject("SELECT count(*) FROM equipment_unit WHERE equipment_id = :id AND condition <> 'LOST'", Map.of("id", id), Integer.class);
		if (req.qty() < current) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "수량을 줄이려면 유닛 관리에서 분실 처리하세요.");
		}
		addUnits(id, assetNo, req.qty() - current);
		auditLogger.log(adminId, "장비", "%s 정보 수정".formatted(assetNo));
		return equipmentService.detail(id);
	}

	/** 대여·폐기 이력이 있는 장비는 기록을 지킬 수 있게 삭제 대신 폐기한다 */
	public void delete(long adminId, long id) {
		String assetNo = assetNo(id);
		boolean hasHistory = Boolean.TRUE.equals(jdbc.queryForObject("""
			SELECT EXISTS (SELECT 1 FROM reservation_item i JOIN equipment_unit u ON u.id = i.unit_id WHERE u.equipment_id = :id)
			    OR EXISTS (SELECT 1 FROM disposal WHERE equipment_id = :id)
			""", Map.of("id", id), Boolean.class));
		if (hasHistory) {
			throw new ApiException(ErrorCode.IN_USE, "대여 이력이 있는 장비는 삭제할 수 없습니다. 폐기 처리하세요.");
		}
		String image = imagePath(id);
		jdbc.update("DELETE FROM equipment WHERE id = :id", Map.of("id", id));
		if (image != null) {
			fileStorage.delete(image);
		}
		auditLogger.log(adminId, "장비", "%s 삭제".formatted(assetNo));
	}

	public EquipmentResponse setAvailability(long adminId, long id, EquipmentAvailability availability) {
		String assetNo = assetNo(id);
		String current = jdbc.queryForObject("SELECT status FROM equipment WHERE id = :id", Map.of("id", id), String.class);
		if ("DISPOSED".equals(current)) {
			throw new ApiException(ErrorCode.INVALID_STATE, "폐기된 장비입니다.");
		}
		jdbc.update("UPDATE equipment SET status = :status, updated_at = now() WHERE id = :id", Map.of("status", availability.name(), "id", id));
		auditLogger.log(adminId, "장비", "%s 상태 변경: %s".formatted(assetNo, availability == EquipmentAvailability.AVAILABLE ? "대여가능" : "사용불가"));
		return equipmentService.detail(id);
	}

	@Transactional(readOnly = true)
	public List<UnitResponse> units(long equipmentId) {
		assetNo(equipmentId);
		return jdbc.query("SELECT id, serial_no, qr_code, condition FROM equipment_unit WHERE equipment_id = :id ORDER BY id", Map.of("id", equipmentId),
			(rs, i) -> new UnitResponse(rs.getLong("id"), rs.getString("serial_no"), rs.getString("qr_code"), UnitCondition.valueOf(rs.getString("condition"))));
	}

	public UnitResponse setUnitCondition(long adminId, long unitId, UnitCondition condition) {
		List<String> serial = jdbc.queryForList("SELECT coalesce(serial_no, qr_code) FROM equipment_unit WHERE id = :id", Map.of("id", unitId), String.class);
		if (serial.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "유닛을 찾을 수 없습니다.");
		}
		jdbc.update("UPDATE equipment_unit SET condition = :c, updated_at = now() WHERE id = :id", Map.of("c", condition.name(), "id", unitId));
		auditLogger.log(adminId, "장비", "유닛 %s 상태 변경: %s".formatted(serial.getFirst(), condition));
		return jdbc.queryForObject("SELECT id, serial_no, qr_code, condition FROM equipment_unit WHERE id = :id", Map.of("id", unitId),
			(rs, i) -> new UnitResponse(rs.getLong("id"), rs.getString("serial_no"), rs.getString("qr_code"), UnitCondition.valueOf(rs.getString("condition"))));
	}

	public EquipmentResponse uploadImage(long adminId, long id, MultipartFile file) {
		String assetNo = assetNo(id);
		String ext = IMAGE_TYPES.get(file.getContentType());
		if (ext == null) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "JPG, PNG, WEBP 이미지만 올릴 수 있습니다.");
		}
		if (file.getSize() > MAX_IMAGE_BYTES) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "사진은 5MB 이하만 올릴 수 있습니다.");
		}
		String old = imagePath(id);
		String saved;
		try {
			saved = fileStorage.save("equipment", ext, file.getInputStream(), file.getSize(), file.getContentType());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		jdbc.update("UPDATE equipment SET image_path = :path, updated_at = now() WHERE id = :id", Map.of("path", saved, "id", id));
		if (old != null) {
			fileStorage.delete(old);
		}
		auditLogger.log(adminId, "장비", "%s 사진 변경".formatted(assetNo));
		return equipmentService.detail(id);
	}

	@Transactional(readOnly = true)
	public Resource image(long id) {
		String path = imagePath(id);
		return path == null ? null : fileStorage.load(path).orElse(null);
	}

	public void addCategory(long adminId, CategoryRequest req) {
		String name = req.name().trim();
		if (exists("SELECT EXISTS (SELECT 1 FROM category WHERE name = :name)", Map.of("name", name))) {
			throw new ApiException(ErrorCode.DUPLICATE, "이미 있는 분류입니다.");
		}
		jdbc.update("INSERT INTO category (name, icon) VALUES (:name, :icon)",
			Map.of("name", name, "icon", req.icon() == null || req.icon().isBlank() ? "package" : req.icon().trim()));
		auditLogger.log(adminId, "장비", "분류 추가: " + name);
	}

	public void deleteCategory(long adminId, long id) {
		if (exists("SELECT EXISTS (SELECT 1 FROM equipment WHERE category_id = :id)", Map.of("id", id))) {
			throw new ApiException(ErrorCode.IN_USE, "이 분류를 쓰는 장비가 있어 삭제할 수 없습니다.");
		}
		List<String> name = jdbc.queryForList("DELETE FROM category WHERE id = :id RETURNING name", Map.of("id", id), String.class);
		if (name.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "분류를 찾을 수 없습니다.");
		}
		auditLogger.log(adminId, "장비", "분류 삭제: " + name.getFirst());
	}

	public void addLocation(long adminId, LocationRequest req) {
		String name = req.name().trim();
		if (exists("SELECT EXISTS (SELECT 1 FROM location WHERE name = :name)", Map.of("name", name))) {
			throw new ApiException(ErrorCode.DUPLICATE, "이미 있는 보관장소입니다.");
		}
		Map<String, Object> params = new HashMap<>();
		params.put("name", name);
		params.put("building", blankToNull(req.building()));
		params.put("manager", blankToNull(req.managerName()));
		jdbc.update("INSERT INTO location (name, building, manager_name) VALUES (:name, :building, :manager)", params);
		auditLogger.log(adminId, "장비", "보관장소 추가: " + name);
	}

	public void deleteLocation(long adminId, long id) {
		if (exists("SELECT EXISTS (SELECT 1 FROM equipment WHERE location_id = :id)", Map.of("id", id))) {
			throw new ApiException(ErrorCode.IN_USE, "이 장소에 보관 중인 장비가 있어 삭제할 수 없습니다.");
		}
		List<String> name = jdbc.queryForList("DELETE FROM location WHERE id = :id RETURNING name", Map.of("id", id), String.class);
		if (name.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "보관장소를 찾을 수 없습니다.");
		}
		auditLogger.log(adminId, "장비", "보관장소 삭제: " + name.getFirst());
	}

	/** 선택한 장비의 모든 유닛 QR 값을 새로 만든다. 예전 라벨은 더 이상 인식되지 않는다 */
	public int reissueQr(long adminId, List<Long> equipmentIds) {
		int n = jdbc.update("""
			UPDATE equipment_unit SET qr_code = 'QR-' || upper(substr(md5(random()::text || id::text || clock_timestamp()::text), 1, 12)), updated_at = now()
			WHERE equipment_id IN (:ids)
			""", Map.of("ids", equipmentIds));
		auditLogger.log(adminId, "장비", "QR 재발급 %d개 유닛".formatted(n));
		return n;
	}

	@Transactional(readOnly = true)
	public List<QrLabelResponse> qrLabels(List<Long> equipmentIds) {
		return jdbc.query("""
			SELECT u.id, e.id AS equipment_id, e.asset_no, e.name, l.name AS location, u.qr_code
			FROM equipment_unit u JOIN equipment e ON e.id = u.equipment_id JOIN location l ON l.id = e.location_id
			WHERE e.id IN (:ids) AND u.condition <> 'LOST'
			ORDER BY e.asset_no, u.id
			""", Map.of("ids", equipmentIds),
			(rs, i) -> new QrLabelResponse(rs.getLong("id"), rs.getLong("equipment_id"), rs.getString("asset_no"), rs.getString("name"),
				rs.getString("location"), rs.getString("qr_code")));
	}

	/** 장비가 진행 중인 대여에 묶여 있는지 (폐기 확정 전 확인) */
	@Transactional(readOnly = true)
	public boolean hasOngoingReservation(long equipmentId) {
		return exists("""
			SELECT EXISTS (
			    SELECT 1 FROM reservation_item i JOIN equipment_unit u ON u.id = i.unit_id JOIN reservation r ON r.id = i.reservation_id
			    WHERE u.equipment_id = :id AND r.status IN (:statuses))
			""", Map.of("id", equipmentId, "statuses", ONGOING));
	}

	String assetNo(long id) {
		List<String> r = jdbc.queryForList("SELECT asset_no FROM equipment WHERE id = :id", Map.of("id", id), String.class);
		if (r.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "장비를 찾을 수 없습니다.");
		}
		return r.getFirst();
	}

	/** EQ-올해-0001 형식. 동시에 등록해도 번호가 겹치지 않게 트랜잭션 잠금을 건다 */
	private String nextAssetNo() {
		jdbc.queryForList("SELECT pg_advisory_xact_lock(4201)", Map.of());
		String prefix = "EQ-%d-".formatted(AppTime.today().getYear());
		String max = jdbc.queryForObject("SELECT max(asset_no) FROM equipment WHERE asset_no LIKE :p", Map.of("p", prefix + "%"), String.class);
		int next = max == null ? 1 : Integer.parseInt(max.substring(prefix.length())) + 1;
		return prefix + "%04d".formatted(next);
	}

	private void addUnits(long equipmentId, String assetNo, int count) {
		if (count <= 0) {
			return;
		}
		int start = jdbc.queryForObject("SELECT count(*) FROM equipment_unit WHERE equipment_id = :id", Map.of("id", equipmentId), Integer.class);
		jdbc.update("""
			INSERT INTO equipment_unit (equipment_id, serial_no, qr_code)
			SELECT :id, :assetNo || '-' || n, 'QR-' || upper(substr(md5(random()::text || n::text || clock_timestamp()::text), 1, 12))
			FROM generate_series(:from, :to) AS n
			""", Map.of("id", equipmentId, "assetNo", assetNo, "from", start + 1, "to", start + count));
	}

	private void requireCatalog(long categoryId, long locationId) {
		if (!exists("SELECT EXISTS (SELECT 1 FROM category WHERE id = :id)", Map.of("id", categoryId))) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "분류를 다시 선택하세요.");
		}
		if (!exists("SELECT EXISTS (SELECT 1 FROM location WHERE id = :id)", Map.of("id", locationId))) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "보관장소를 다시 선택하세요.");
		}
	}

	private String imagePath(long id) {
		return jdbc.queryForObject("SELECT image_path FROM equipment WHERE id = :id", Map.of("id", id), String.class);
	}

	private boolean exists(String sql, Map<String, ?> params) {
		return Boolean.TRUE.equals(jdbc.queryForObject(sql, params, Boolean.class));
	}

	private static MapSqlParameterSource saveParams(EquipmentSaveRequest req) {
		return new MapSqlParameterSource()
			.addValue("name", req.name().trim())
			.addValue("model", blankToNull(req.model()))
			.addValue("maker", blankToNull(req.maker()))
			.addValue("categoryId", req.categoryId())
			.addValue("locationId", req.locationId())
			.addValue("acquiredOn", req.acquiredOn());
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
