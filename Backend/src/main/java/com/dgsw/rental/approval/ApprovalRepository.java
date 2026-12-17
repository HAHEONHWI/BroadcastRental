package com.dgsw.rental.approval;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 결재선 저장과 결재함 조회 */
@Repository
@RequiredArgsConstructor
public class ApprovalRepository {

	/** 결재할 수 있는 사용자: 가입 승인을 받았고 사용 중지되지 않은 계정 */
	private static final String ACTIVE_USER = "u.status = 'ACTIVE' AND u.active";

	private static final String APPROVER_COLUMNS = """
		u.id, u.name, u.position, CASE WHEN pd.id IS NULL THEN d.name ELSE pd.name || ' ' || d.name END AS department_name
		""";

	private static final String APPROVER_JOINS = """
		LEFT JOIN department d ON d.id = u.department_id
		LEFT JOIN department pd ON pd.id = d.parent_id
		""";

	/** 앞 단계가 모두 승인된 가장 앞의 결재 전 단계 = 지금 결재할 차례 */
	private static final String CURRENT_TURN = """
		s.status = 'PENDING' AND NOT EXISTS (
		    SELECT 1 FROM approval_step p WHERE p.reservation_id = s.reservation_id AND p.step < s.step AND p.status <> 'APPROVED')
		""";

	private final NamedParameterJdbcTemplate jdbc;

	/** 결재함 종류: 지금 결재할 문서, 앞 단계를 기다리는 문서, 내가 결재한 문서 */
	public enum Box {
		PENDING, UPCOMING, DONE
	}

	public record CurrentStep(long id, int step, long approverId) {
	}

	public List<ApproverResponse> departmentLine(long departmentId) {
		return jdbc.query("""
			SELECT %s FROM department_approver a JOIN users u ON u.id = a.user_id %s
			WHERE a.department_id = :departmentId ORDER BY a.step
			""".formatted(APPROVER_COLUMNS, APPROVER_JOINS), Map.of("departmentId", departmentId), (rs, i) -> approver(rs));
	}

	/** 부서별 기본 결재선 (관리자 부서 화면) */
	public Map<Long, List<ApproverResponse>> departmentLines() {
		record Row(long departmentId, ApproverResponse approver) {
		}
		return jdbc.query("""
			SELECT a.department_id, %s FROM department_approver a JOIN users u ON u.id = a.user_id %s
			ORDER BY a.department_id, a.step
			""".formatted(APPROVER_COLUMNS, APPROVER_JOINS), Map.of(), (rs, i) -> new Row(rs.getLong("department_id"), approver(rs)))
			.stream()
			.collect(Collectors.groupingBy(Row::departmentId, LinkedHashMap::new, Collectors.mapping(Row::approver, Collectors.toList())));
	}

	/** 기본 결재선을 바꾸는 동안 같은 부서의 신청이 끼어들지 않도록 부서 행을 잠근다. 부서가 없으면 false */
	public boolean lockDepartment(long departmentId) {
		return !jdbc.queryForList("SELECT id FROM department WHERE id = :id FOR UPDATE", Map.of("id", departmentId), Long.class).isEmpty();
	}

	public void replaceDepartmentLine(long departmentId, List<Long> userIds) {
		jdbc.update("DELETE FROM department_approver WHERE department_id = :departmentId", Map.of("departmentId", departmentId));
		jdbc.batchUpdate("INSERT INTO department_approver (department_id, step, user_id) VALUES (:departmentId, :step, :userId)",
			IntStream.range(0, userIds.size()).mapToObj(i -> new MapSqlParameterSource()
				.addValue("departmentId", departmentId).addValue("step", i + 1).addValue("userId", userIds.get(i)))
				.toArray(MapSqlParameterSource[]::new));
	}

	/** 신청서를 올리는 동안 신청자 부서의 결재선이 바뀌지 않도록 부서 행을 잠근다 */
	public void lockDepartmentOf(long userId) {
		jdbc.queryForList("SELECT d.id FROM users u JOIN department d ON d.id = u.department_id WHERE u.id = :userId FOR SHARE OF d",
			Map.of("userId", userId), Long.class);
	}

	/** 신청자 소속 부서의 기본 결재선 가운데 결재할 수 있는 사람. 신청자 본인은 뺀다 */
	public List<Long> defaultLineFor(long userId) {
		return jdbc.queryForList("""
			SELECT a.user_id FROM users me
			JOIN department_approver a ON a.department_id = me.department_id
			JOIN users u ON u.id = a.user_id
			WHERE me.id = :userId AND a.user_id <> :userId AND %s
			ORDER BY a.step
			""".formatted(ACTIVE_USER), Map.of("userId", userId), Long.class);
	}

	/** ids 가운데 결재할 수 있는 사용자 id */
	public List<Long> activeUserIds(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.queryForList("SELECT u.id FROM users u WHERE u.id IN (:ids) AND " + ACTIVE_USER, Map.of("ids", ids), Long.class);
	}

	/** ids 순서대로 */
	public List<ApproverResponse> approvers(List<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.query("SELECT %s FROM users u %s WHERE u.id IN (:ids)".formatted(APPROVER_COLUMNS, APPROVER_JOINS), Map.of("ids", ids),
			(rs, i) -> approver(rs)).stream().sorted(Comparator.comparingInt(a -> ids.indexOf(a.id()))).toList();
	}

	/** 이름·직위·부서로 결재자 검색 */
	public List<ApproverResponse> search(String q, long excludeUserId, int limit) {
		return jdbc.query("""
			SELECT %s FROM users u %s
			WHERE %s AND u.id <> :me
			  AND (u.name ILIKE :q OR u.position ILIKE :q OR d.name ILIKE :q OR pd.name ILIKE :q)
			ORDER BY u.role = 'ADMIN' DESC, u.name, u.id LIMIT :limit
			""".formatted(APPROVER_COLUMNS, APPROVER_JOINS, ACTIVE_USER),
			new MapSqlParameterSource().addValue("q", "%" + escapeLike(q) + "%").addValue("me", excludeUserId).addValue("limit", limit),
			(rs, i) -> approver(rs));
	}

	public void insertSteps(long reservationId, List<Long> approverIds) {
		jdbc.batchUpdate("INSERT INTO approval_step (reservation_id, step, approver_id) VALUES (:reservationId, :step, :approverId)",
			IntStream.range(0, approverIds.size()).mapToObj(i -> new MapSqlParameterSource()
				.addValue("reservationId", reservationId).addValue("step", i + 1).addValue("approverId", approverIds.get(i)))
				.toArray(MapSqlParameterSource[]::new));
	}

	public Optional<CurrentStep> currentStep(long reservationId) {
		return jdbc.query("""
			SELECT s.id, s.step, s.approver_id FROM approval_step s
			WHERE s.reservation_id = :reservationId AND %s
			""".formatted(CURRENT_TURN), Map.of("reservationId", reservationId),
			(rs, i) -> new CurrentStep(rs.getLong("id"), rs.getInt("step"), rs.getLong("approver_id"))).stream().findFirst();
	}

	public void decide(long stepId, ApprovalStepStatus status, String comment, OffsetDateTime now) {
		MapSqlParameterSource params = new MapSqlParameterSource()
			.addValue("id", stepId).addValue("status", status.name()).addValue("comment", comment).addValue("now", now);
		jdbc.update("UPDATE approval_step SET status = :status, comment = :comment, decided_at = :now WHERE id = :id", params);
	}

	/** 결재선 밖에서 처리가 끝났을 때 남은 단계를 건너뛴 것으로 표시하고 그 수를 돌려준다 */
	public int skipPending(long reservationId, OffsetDateTime now) {
		return jdbc.update("UPDATE approval_step SET status = 'SKIPPED', decided_at = :now WHERE reservation_id = :id AND status = 'PENDING'",
			Map.of("id", reservationId, "now", now));
	}

	/** 결재선에 들어 있는지 (문서 열람 권한) */
	public boolean inLine(long reservationId, long userId) {
		return Boolean.TRUE.equals(jdbc.queryForObject(
			"SELECT EXISTS (SELECT 1 FROM approval_step WHERE reservation_id = :id AND approver_id = :userId)",
			Map.of("id", reservationId, "userId", userId), Boolean.class));
	}

	/** 결재함에 들어 있는 신청 id. 결재할 문서는 먼저 신청한 순, 나머지는 최근 순 */
	public List<Long> box(long userId, Box box, int page, int size) {
		String order = switch (box) {
			case PENDING -> "r.created_at, r.id";
			case UPCOMING -> "r.created_at DESC, r.id DESC";
			case DONE -> "s.decided_at DESC, r.id DESC";
		};
		return jdbc.queryForList("SELECT s.reservation_id FROM %s ORDER BY %s LIMIT :size OFFSET :offset".formatted(boxFrom(box), order),
			new MapSqlParameterSource().addValue("me", userId).addValue("size", size).addValue("offset", (long) page * size), Long.class);
	}

	public long countBox(long userId, Box box) {
		return jdbc.queryForObject("SELECT count(*) FROM " + boxFrom(box), Map.of("me", userId), Long.class);
	}

	private static String boxFrom(Box box) {
		String where = switch (box) {
			case PENDING -> "r.status = 'REQUESTED' AND " + CURRENT_TURN;
			case UPCOMING -> "r.status = 'REQUESTED' AND s.status = 'PENDING' AND NOT (%s)".formatted(CURRENT_TURN);
			case DONE -> "s.status IN ('APPROVED', 'REJECTED')";
		};
		return "approval_step s JOIN reservation r ON r.id = s.reservation_id WHERE s.approver_id = :me AND " + where;
	}

	private static ApproverResponse approver(ResultSet rs) throws SQLException {
		return new ApproverResponse(rs.getLong("id"), rs.getString("name"), rs.getString("department_name"), rs.getString("position"));
	}

	private static String escapeLike(String s) {
		return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
