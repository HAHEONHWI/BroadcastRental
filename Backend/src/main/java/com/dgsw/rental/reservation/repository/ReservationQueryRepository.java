package com.dgsw.rental.reservation.repository;

import com.dgsw.rental.approval.ApprovalStepResponse;
import com.dgsw.rental.approval.ApprovalStepStatus;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.repository.UnitHolds;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.domain.ReservationType;
import com.dgsw.rental.reservation.dto.AdminReservationResponse;
import com.dgsw.rental.reservation.dto.PublicRentalResponse;
import com.dgsw.rental.reservation.dto.ReservationItemResponse;
import com.dgsw.rental.reservation.dto.ReservationResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 예약 조회와 유닛 배정용 쿼리 */
@Repository
@RequiredArgsConstructor
public class ReservationQueryRepository {

	/** 장비가 실제로 나가 있거나 곧 나갈 상태. 홈 "대여 현황"에 보여준다 */
	private static final List<String> ONGOING = List.of("APPROVED", "CHECKED_OUT", "RETURN_REQUESTED", "OVERDUE");

	private static final String ADMIN_SQL = """
		SELECT r.id, r.rental_no, r.type, r.status, r.start_at, r.end_at, r.purpose, r.urgent_reason, r.note, r.created_at,
		       r.handled_by, u.id AS user_id, u.name AS user_name, u.login_id, u.position,
		       CASE WHEN pd.id IS NULL THEN d.name ELSE pd.name || ' ' || d.name END AS department_name
		FROM reservation r
		JOIN users u ON u.id = r.user_id
		LEFT JOIN department d ON d.id = u.department_id
		LEFT JOIN department pd ON pd.id = d.parent_id
		%s
		ORDER BY r.created_at DESC, r.id DESC LIMIT :size OFFSET :offset
		""";

	private final NamedParameterJdbcTemplate jdbc;

	/** 설정 해제와 신청이 겹치면 부서 행의 잠금 순서에 따라 처리한다. */
	public boolean urgentRentalAllowed(long userId) {
		return jdbc.queryForList("""
			SELECT d.urgent_rental_allowed FROM users u JOIN department d ON d.id = u.department_id
			WHERE u.id = :userId FOR SHARE OF d
			""", Map.of("userId", userId), Boolean.class).stream().findFirst().orElse(false);
	}

	/**
	 * 신청할 장비 행을 잠그고 상태를 돌려준다. 같은 장비에 대한 신청을 한 줄로 세워
	 * 승인 대기 신청끼리 같은 유닛을 잡는 일을 막는다 (승인 대기 항목은 DB 제약 대상이 아니라서).
	 */
	public Map<Long, String> lockEquipments(Collection<Long> ids) {
		Map<Long, String> statuses = new LinkedHashMap<>();
		jdbc.query("SELECT id, status FROM equipment WHERE id IN (:ids) ORDER BY id FOR UPDATE", Map.of("ids", ids),
			rs -> {
				statuses.put(rs.getLong("id"), rs.getString("status"));
			});
		return statuses;
	}

	/** [from, to) 기간에 비어 있는 정상 유닛을 앞에서부터 limit 대 */
	public List<Long> freeUnits(long equipmentId, OffsetDateTime from, OffsetDateTime to, int limit) {
		return jdbc.queryForList("""
			SELECT u.id FROM equipment_unit u
			WHERE u.equipment_id = :equipmentId AND u.condition = 'NORMAL'
			  AND NOT EXISTS (
			      SELECT 1 FROM reservation_item i JOIN reservation r ON r.id = i.reservation_id
			      WHERE i.unit_id = u.id AND %s)
			ORDER BY u.id
			LIMIT :limit
			""".formatted(UnitHolds.IN_PERIOD),
			new MapSqlParameterSource().addValue("equipmentId", equipmentId).addValue("from", from).addValue("to", to).addValue("limit", limit),
			Long.class);
	}

	public long nextRentalSeq() {
		return jdbc.queryForObject("SELECT nextval('rental_no_seq')", Map.of(), Long.class);
	}

	public List<ReservationResponse> findByUser(long userId, ReservationStatus status, int page, int size) {
		MapSqlParameterSource params = new MapSqlParameterSource()
			.addValue("userId", userId).addValue("size", size).addValue("offset", (long) page * size);
		String where = "WHERE user_id = :userId";
		if (status != null) {
			where += " AND status = :status";
			params.addValue("status", status.name());
		}
		List<ReservationResponse> rows = jdbc.query("""
			SELECT id, rental_no, type, status, start_at, end_at, purpose, urgent_reason, note, created_at
			FROM reservation %s
			ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset
			""".formatted(where), params, (rs, i) -> reservation(rs, List.of()));
		List<Long> ids = rows.stream().map(ReservationResponse::id).toList();
		Map<Long, List<ReservationItemResponse>> items = itemsOf(ids);
		Map<Long, List<ApprovalStepResponse>> approvals = approvalsOf(ids);
		return rows.stream().map(r -> withDetails(r, items.getOrDefault(r.id(), List.of()), approvals.getOrDefault(r.id(), List.of()))).toList();
	}

	public long countByUser(long userId, ReservationStatus status) {
		MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
		String sql = "SELECT count(*) FROM reservation WHERE user_id = :userId";
		if (status != null) {
			sql += " AND status = :status";
			params.addValue("status", status.name());
		}
		return jdbc.queryForObject(sql, params, Long.class);
	}

	public ReservationResponse findById(long id) {
		ReservationResponse r = jdbc.queryForObject("""
			SELECT id, rental_no, type, status, start_at, end_at, purpose, urgent_reason, note, created_at
			FROM reservation WHERE id = :id
			""", Map.of("id", id), (rs, i) -> reservation(rs, List.of()));
		return withDetails(r, itemsOf(List.of(id)).getOrDefault(id, List.of()), approvalsOf(List.of(id)).getOrDefault(id, List.of()));
	}

	public List<AdminReservationResponse> findForAdmin(List<ReservationStatus> statuses, int page, int size) {
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("size", size).addValue("offset", (long) page * size);
		String where = "";
		if (statuses != null && !statuses.isEmpty()) {
			where = "WHERE " + statusPredicate(statuses);
			params.addValue("statuses", statuses.stream().map(Enum::name).toList());
		}
		return withDetails(jdbc.query(ADMIN_SQL.formatted(where), params, (rs, i) -> adminRow(rs)));
	}

	/** ids 순서대로 (결재함) */
	public List<AdminReservationResponse> findForAdmin(List<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		List<AdminReservationResponse> rows = jdbc.query(ADMIN_SQL.formatted("WHERE r.id IN (:ids)"),
			new MapSqlParameterSource("ids", ids).addValue("size", ids.size()).addValue("offset", 0), (rs, i) -> adminRow(rs));
		return withDetails(rows.stream().sorted(Comparator.comparingInt(r -> ids.indexOf(r.id()))).toList());
	}

	public long countForAdmin(List<ReservationStatus> statuses) {
		if (statuses == null || statuses.isEmpty()) {
			return jdbc.queryForObject("SELECT count(*) FROM reservation", Map.of(), Long.class);
		}
		return jdbc.queryForObject("SELECT count(*) FROM reservation r WHERE " + statusPredicate(statuses),
			Map.of("statuses", statuses.stream().map(Enum::name).toList()), Long.class);
	}

	private static String statusPredicate(List<ReservationStatus> statuses) {
		return "(r.status IN (:statuses)" + (statuses.contains(ReservationStatus.OVERDUE) ? " OR " + UnitHolds.OVERDUE : "") + ")";
	}

	public long countOverdue() {
		return jdbc.queryForObject("SELECT count(*) FROM reservation r WHERE " + UnitHolds.OVERDUE, Map.of(), Long.class);
	}

	public AdminReservationResponse findForAdmin(long id) {
		AdminReservationResponse r = jdbc.queryForObject(ADMIN_SQL.formatted("WHERE r.id = :id"),
			new MapSqlParameterSource("id", id).addValue("size", 1).addValue("offset", 0), (rs, i) -> adminRow(rs));
		return withDetails(List.of(r)).getFirst();
	}

	public Map<ReservationStatus, Long> countByStatus() {
		Map<ReservationStatus, Long> counts = new LinkedHashMap<>();
		jdbc.query("SELECT status, count(*) AS n FROM reservation GROUP BY status", Map.of(),
			rs -> {
				counts.put(ReservationStatus.valueOf(rs.getString("status")), rs.getLong("n"));
			});
		return counts;
	}

	/** 알림을 보낼 대여 한 건과 신청자 */
	public record Borrower(String rentalNo, long userId, String name, String loginId) {
	}

	/** 반납 예정일이 지난 대여중 건을 연체로 바꾸고 바뀐 건을 돌려준다 */
	public List<Borrower> markOverdue(OffsetDateTime now) {
		return jdbc.query("""
			UPDATE reservation r
			SET status = CASE WHEN r.status = 'CHECKED_OUT' THEN 'OVERDUE' ELSE r.status END,
			    overdue_notified_at = :now, updated_at = :now
			FROM users u
			WHERE u.id = r.user_id AND r.status IN ('CHECKED_OUT', 'RETURN_REQUESTED', 'OVERDUE')
			  AND r.end_at <= :now AND r.overdue_notified_at IS NULL
			RETURNING r.rental_no, u.id, u.name, u.login_id
			""", Map.of("now", now), (rs, i) -> new Borrower(rs.getString("rental_no"), rs.getLong("id"), rs.getString("name"), rs.getString("login_id")));
	}

	/** [from, to) 사이에 반납 예정인 대여중 건 */
	public List<Borrower> findDueBetween(OffsetDateTime from, OffsetDateTime to) {
		return jdbc.query("""
			SELECT r.rental_no, u.id, u.name, u.login_id FROM reservation r JOIN users u ON u.id = r.user_id
			WHERE r.status IN ('CHECKED_OUT', 'RETURN_REQUESTED') AND r.end_at > :from AND r.end_at <= :to ORDER BY r.end_at
			""", Map.of("from", from, "to", to), (rs, i) -> new Borrower(rs.getString("rental_no"), rs.getLong("id"), rs.getString("name"), rs.getString("login_id")));
	}

	/** 진행 중인 대여를 시작일이 빠른 순으로 */
	public List<PublicRentalResponse> findOngoing(int limit) {
		List<PublicRentalResponse> rows = jdbc.query("""
			SELECT id, status, start_at, end_at FROM reservation
			WHERE status IN (:statuses)
			ORDER BY start_at, id LIMIT :limit
			""", new MapSqlParameterSource().addValue("statuses", ONGOING).addValue("limit", limit),
			(rs, i) -> new PublicRentalResponse(rs.getLong("id"), ReservationStatus.valueOf(rs.getString("status")),
				startDate(rs.getObject("start_at", OffsetDateTime.class)), endDate(rs.getObject("end_at", OffsetDateTime.class)), List.of()));
		Map<Long, List<ReservationItemResponse>> items = itemsOf(rows.stream().map(PublicRentalResponse::id).toList());
		return rows.stream()
			.map(r -> new PublicRentalResponse(r.id(), r.status(), r.start(), r.end(), items.getOrDefault(r.id(), List.of())))
			.toList();
	}

	private Map<Long, List<ReservationItemResponse>> itemsOf(List<Long> reservationIds) {
		if (reservationIds.isEmpty()) {
			return Map.of();
		}
		record Row(long reservationId, ReservationItemResponse item) {
		}
		return jdbc.query("""
			SELECT i.reservation_id, e.id, e.asset_no, e.name, c.name AS category, count(*) AS qty
			FROM reservation_item i
			JOIN equipment_unit u ON u.id = i.unit_id
			JOIN equipment e ON e.id = u.equipment_id
			JOIN category c ON c.id = e.category_id
			WHERE i.reservation_id IN (:ids)
			GROUP BY i.reservation_id, e.id, c.name
			ORDER BY e.asset_no
			""", Map.of("ids", reservationIds),
			(rs, i) -> new Row(rs.getLong("reservation_id"),
				new ReservationItemResponse(rs.getLong("id"), rs.getString("asset_no"), rs.getString("name"), rs.getString("category"), rs.getInt("qty"))))
			.stream()
			.collect(Collectors.groupingBy(Row::reservationId, LinkedHashMap::new, Collectors.mapping(Row::item, Collectors.toList())));
	}

	private Map<Long, List<ApprovalStepResponse>> approvalsOf(List<Long> reservationIds) {
		if (reservationIds.isEmpty()) {
			return Map.of();
		}
		record Row(long reservationId, ApprovalStepResponse step) {
		}
		return jdbc.query("""
			SELECT s.reservation_id, s.step, s.approver_id, s.status, s.comment, s.decided_at, u.name, u.position,
			       CASE WHEN pd.id IS NULL THEN d.name ELSE pd.name || ' ' || d.name END AS department_name
			FROM approval_step s
			JOIN users u ON u.id = s.approver_id
			LEFT JOIN department d ON d.id = u.department_id
			LEFT JOIN department pd ON pd.id = d.parent_id
			WHERE s.reservation_id IN (:ids)
			ORDER BY s.reservation_id, s.step
			""", Map.of("ids", reservationIds),
			(rs, i) -> new Row(rs.getLong("reservation_id"), new ApprovalStepResponse(rs.getInt("step"), rs.getLong("approver_id"), rs.getString("name"),
				rs.getString("department_name"), rs.getString("position"), ApprovalStepStatus.valueOf(rs.getString("status")), rs.getString("comment"),
				rs.getObject("decided_at", OffsetDateTime.class))))
			.stream()
			.collect(Collectors.groupingBy(Row::reservationId, LinkedHashMap::new, Collectors.mapping(Row::step, Collectors.toList())));
	}

	private static ReservationResponse reservation(ResultSet rs, List<ReservationItemResponse> items) throws SQLException {
		return new ReservationResponse(rs.getLong("id"), rs.getString("rental_no"), ReservationType.valueOf(rs.getString("type")),
			ReservationStatus.valueOf(rs.getString("status")),
			startDate(rs.getObject("start_at", OffsetDateTime.class)), endDate(rs.getObject("end_at", OffsetDateTime.class)),
			rs.getString("purpose"), rs.getString("urgent_reason"), rs.getString("note"), items, List.of(), rs.getObject("created_at", OffsetDateTime.class));
	}

	private static AdminReservationResponse adminRow(ResultSet rs) throws SQLException {
		ReservationType type = ReservationType.valueOf(rs.getString("type"));
		return new AdminReservationResponse(rs.getLong("id"), rs.getString("rental_no"), type, ReservationStatus.valueOf(rs.getString("status")),
			startDate(rs.getObject("start_at", OffsetDateTime.class)), endDate(rs.getObject("end_at", OffsetDateTime.class)),
			rs.getString("purpose"), rs.getString("urgent_reason"), rs.getString("note"), List.of(), List.of(),
			rs.getLong("user_id"), rs.getString("user_name"), rs.getString("login_id"), rs.getString("department_name"), rs.getString("position"),
			type == ReservationType.URGENT && rs.getObject("handled_by") == null, rs.getObject("created_at", OffsetDateTime.class));
	}

	private List<AdminReservationResponse> withDetails(List<AdminReservationResponse> rows) {
		List<Long> ids = rows.stream().map(AdminReservationResponse::id).toList();
		Map<Long, List<ReservationItemResponse>> items = itemsOf(ids);
		Map<Long, List<ApprovalStepResponse>> approvals = approvalsOf(ids);
		return rows.stream().map(r -> new AdminReservationResponse(r.id(), r.rentalNo(), r.type(), r.status(), r.start(), r.end(), r.purpose(),
			r.urgentReason(), r.note(), items.getOrDefault(r.id(), List.of()), approvals.getOrDefault(r.id(), List.of()), r.userId(), r.userName(), r.userLoginId(), r.departmentName(), r.position(), r.needsPostApproval(), r.createdAt())).toList();
	}

	private static ReservationResponse withDetails(ReservationResponse r, List<ReservationItemResponse> items, List<ApprovalStepResponse> approvals) {
		return new ReservationResponse(r.id(), r.rentalNo(), r.type(), r.status(), r.start(), r.end(), r.purpose(), r.urgentReason(),
			r.note(), items, approvals, r.createdAt());
	}

	private static LocalDate startDate(OffsetDateTime startAt) {
		return startAt.atZoneSameInstant(AppTime.ZONE).toLocalDate();
	}

	/** endAt 은 마지막 날 다음 날 0시라서 1초 앞의 날짜가 마지막 날이다 */
	private static LocalDate endDate(OffsetDateTime endAt) {
		return endAt.minusSeconds(1).atZoneSameInstant(AppTime.ZONE).toLocalDate();
	}
}
