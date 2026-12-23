package com.dgsw.rental.stats;

import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.repository.UnitHolds;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 통계. 취소·반려된 신청은 대여 건수에서 뺀다 */
@Tag(name = "관리자 - 통계")
@RestController
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatsController {

	private static final String COUNTED = "r.status NOT IN ('CANCELED', 'REJECTED')";

	private final NamedParameterJdbcTemplate jdbc;

	public record RankItem(String name, long count) {
	}

	public record DepartmentUsage(String name, long count, long overdue) {
	}

	/** monthCount 는 이번 달에 시작하는 대여 건수, 순위는 최근 6개월 */
	public record StatsResponse(long monthCount, List<RankItem> topEquipment, List<DepartmentUsage> departments) {
	}

	@Operation(summary = "통계 지표", description = "이번 달 대여 건수, 최근 6개월 장비별 대여 횟수(상위 6), 부서별 대여·연체 건수")
	@GetMapping("/api/admin/stats")
	public StatsResponse stats() {
		LocalDate today = AppTime.today();
		OffsetDateTime monthStart = AppTime.startOf(today.withDayOfMonth(1));
		OffsetDateTime since = AppTime.startOf(today.minusMonths(6));
		long month = jdbc.queryForObject("SELECT count(*) FROM reservation r WHERE " + COUNTED + " AND r.start_at >= :from AND r.start_at < :to",
			Map.of("from", monthStart, "to", AppTime.startOf(today.withDayOfMonth(1).plusMonths(1))), Long.class);
		List<RankItem> top = jdbc.query("""
			SELECT e.name, count(DISTINCT r.id) AS n
			FROM reservation r JOIN reservation_item i ON i.reservation_id = r.id
			JOIN equipment_unit u ON u.id = i.unit_id JOIN equipment e ON e.id = u.equipment_id
			WHERE %s AND r.start_at >= :since
			GROUP BY e.id ORDER BY n DESC, e.name LIMIT 6
			""".formatted(COUNTED), Map.of("since", since), (rs, i) -> new RankItem(rs.getString("name"), rs.getLong("n")));
		List<DepartmentUsage> depts = jdbc.query("""
			SELECT CASE WHEN pd.id IS NULL THEN coalesce(d.name, '부서 없음') ELSE pd.name || ' ' || d.name END AS name,
			       count(*) AS n,
			       count(*) FILTER (WHERE %s) AS late
			FROM reservation r JOIN users u ON u.id = r.user_id
			LEFT JOIN department d ON d.id = u.department_id LEFT JOIN department pd ON pd.id = d.parent_id
			WHERE %s AND r.start_at >= :since
			GROUP BY 1 ORDER BY n DESC, 1
			""".formatted(UnitHolds.OVERDUE, COUNTED), Map.of("since", since), (rs, i) -> new DepartmentUsage(rs.getString("name"), rs.getLong("n"), rs.getLong("late")));
		return new StatsResponse(month, top, depts);
	}

	@Operation(summary = "대여 현황 CSV", description = "전체 대여 내역. 엑셀에서 한글이 깨지지 않게 UTF-8 BOM 을 붙인다")
	@GetMapping(value = "/api/admin/stats/export", produces = "text/csv")
	public ResponseEntity<byte[]> export() {
		StringBuilder csv = new StringBuilder("﻿신청번호,신청자,아이디,소속,구분,장비,수량,시작일,반납 예정일,상태,신청일\n");
		jdbc.query("""
			SELECT r.rental_no, u.name, u.login_id,
			       CASE WHEN pd.id IS NULL THEN coalesce(d.name, '') ELSE pd.name || ' ' || d.name END AS dept,
			       r.type, r.status, r.start_at, r.end_at, r.created_at,
			       (SELECT string_agg(x.name || ' ×' || x.n, ' / ' ORDER BY x.name) FROM (
			            SELECT e.name, count(*) AS n FROM reservation_item i JOIN equipment_unit eu ON eu.id = i.unit_id
			            JOIN equipment e ON e.id = eu.equipment_id WHERE i.reservation_id = r.id GROUP BY e.name) x) AS items,
			       (SELECT count(*) FROM reservation_item i WHERE i.reservation_id = r.id) AS qty
			FROM reservation r JOIN users u ON u.id = r.user_id
			LEFT JOIN department d ON d.id = u.department_id LEFT JOIN department pd ON pd.id = d.parent_id
			ORDER BY r.created_at DESC
			""", Map.of(), rs -> {
			OffsetDateTime end = rs.getObject("end_at", OffsetDateTime.class).minusSeconds(1);
			csv.append(String.join(",",
				cell(rs.getString("rental_no")), cell(rs.getString("name")), cell(rs.getString("login_id")), cell(rs.getString("dept")),
				cell("URGENT".equals(rs.getString("type")) ? "긴급" : "일반"), cell(rs.getString("items")), String.valueOf(rs.getInt("qty")),
				date(rs.getObject("start_at", OffsetDateTime.class)), date(end), cell(STATUS.getOrDefault(rs.getString("status"), rs.getString("status"))),
				date(rs.getObject("created_at", OffsetDateTime.class)))).append('\n');
		});
		String filename = "대여현황_" + AppTime.today() + ".csv";
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
			.contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
			.body(csv.toString().getBytes(StandardCharsets.UTF_8));
	}

	private static final Map<String, String> STATUS = Map.of("REQUESTED", "승인 대기", "APPROVED", "승인", "CHECKED_OUT", "대여중",
		"RETURN_REQUESTED", "반납 신청", "OVERDUE", "연체", "RETURNED", "반납 완료", "REJECTED", "반려", "CANCELED", "취소");

	private static String cell(String v) {
		String value = v == null ? "" : v;
		int offset = 0;
		while (offset < value.length()) {
			int c = value.codePointAt(offset);
			if (!Character.isWhitespace(c) && !Character.isSpaceChar(c) && !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT) break;
			offset += Character.charCount(c);
		}
		if (offset < value.length() && "=+-@＝＋－＠".indexOf(value.codePointAt(offset)) >= 0) {
			value = "'" + value;
		}
		return "\"" + value.replace("\"", "\"\"") + "\"";
	}

	private static String date(OffsetDateTime t) {
		return t.atZoneSameInstant(AppTime.ZONE).toLocalDate().toString();
	}
}
