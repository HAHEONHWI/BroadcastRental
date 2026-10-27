package com.dgsw.rental.equipment.repository;

import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.equipment.dto.CategoryResponse;
import com.dgsw.rental.equipment.dto.LocationResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 장비 조회용 집계 쿼리. 유닛 수와 예약 겹침은 SQL 한 번으로 계산한다 */
@Repository
@RequiredArgsConstructor
public class EquipmentQueryRepository {

	/** busy: 조회 기간과 겹치는 활성 예약 항목이 있거나, 연체라 반납 예정일이 지나도 아직 돌아오지 않은 유닛 */
	private static final String EQUIPMENT_SQL = """
		SELECT e.id, e.asset_no, e.name, e.model, e.maker, e.acquired_on, e.status,
		       c.id AS category_id, c.name AS category, c.icon AS category_icon,
		       l.id AS location_id, l.name AS location,
		       count(u.id) FILTER (WHERE u.condition <> 'LOST') AS qty,
		       count(u.id) FILTER (WHERE u.condition = 'REPAIR') AS repair,
		       count(u.id) FILTER (WHERE u.condition = 'NORMAL' AND b.unit_id IS NOT NULL) AS busy
		FROM equipment e
		JOIN category c ON c.id = e.category_id
		JOIN location l ON l.id = e.location_id
		LEFT JOIN equipment_unit u ON u.equipment_id = e.id
		LEFT JOIN (
		    SELECT DISTINCT i.unit_id
		    FROM reservation_item i JOIN reservation r ON r.id = i.reservation_id
		    WHERE i.active
		      AND (tstzrange(i.start_at, i.end_at) && tstzrange(CAST(:from AS timestamptz), CAST(:to AS timestamptz)) OR r.status = 'OVERDUE')
		) b ON b.unit_id = u.id
		%s
		GROUP BY e.id, c.id, l.id
		ORDER BY e.asset_no
		""";

	private static final String SCHEDULE_SQL = """
		SELECT u.equipment_id, CAST(d.day AS date) AS day, count(DISTINCT i.unit_id) AS booked
		FROM generate_series(CAST(:from AS date), CAST(:from AS date) + (CAST(:days AS int) - 1), interval '1 day') AS d (day)
		JOIN reservation_item i ON i.active
		 AND tstzrange(i.start_at, i.end_at) && tstzrange(d.day AT TIME ZONE CAST(:zone AS text), (d.day + interval '1 day') AT TIME ZONE CAST(:zone AS text))
		JOIN equipment_unit u ON u.id = i.unit_id
		%s
		GROUP BY u.equipment_id, d.day
		ORDER BY u.equipment_id, d.day
		""";

	private final NamedParameterJdbcTemplate jdbc;

	/** busy 는 [from, to) 와 겹치는 예약 기준 */
	public List<EquipmentRow> findAll(OffsetDateTime from, OffsetDateTime to) {
		return jdbc.query(EQUIPMENT_SQL.formatted(""), window(from, to), this::equipmentRow);
	}

	public Optional<EquipmentRow> findById(long id, OffsetDateTime from, OffsetDateTime to) {
		return jdbc.query(EQUIPMENT_SQL.formatted("WHERE e.id = :id"), window(from, to).addValue("id", id), this::equipmentRow)
			.stream().findFirst();
	}

	public boolean exists(long id) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM equipment WHERE id = :id)", Map.of("id", id), Boolean.class));
	}

	/** 날짜별로 예약(승인 이후)된 유닛 수. 예약이 없는 날은 결과에 없다 */
	public List<BookedDay> bookedPerDay(LocalDate from, int days, Long equipmentId) {
		MapSqlParameterSource params = new MapSqlParameterSource()
			.addValue("from", from).addValue("days", days).addValue("zone", AppTime.ZONE.getId());
		String where = "";
		if (equipmentId != null) {
			where = "WHERE u.equipment_id = :equipmentId";
			params.addValue("equipmentId", equipmentId);
		}
		return jdbc.query(SCHEDULE_SQL.formatted(where), params,
			(rs, i) -> new BookedDay(rs.getLong("equipment_id"), rs.getObject("day", LocalDate.class), rs.getInt("booked")));
	}

	public long countOverdueReservations() {
		return jdbc.queryForObject("SELECT count(*) FROM reservation WHERE status = 'OVERDUE'", Map.of(), Long.class);
	}

	public List<CategoryResponse> categories() {
		return jdbc.query("SELECT id, name, icon FROM category ORDER BY id",
			(rs, i) -> new CategoryResponse(rs.getLong("id"), rs.getString("name"), rs.getString("icon")));
	}

	public List<LocationResponse> locations() {
		return jdbc.query("SELECT id, name, building, manager_name FROM location ORDER BY id",
			(rs, i) -> new LocationResponse(rs.getLong("id"), rs.getString("name"), rs.getString("building"), rs.getString("manager_name")));
	}

	public record BookedDay(long equipmentId, LocalDate day, int booked) {
	}

	private static MapSqlParameterSource window(OffsetDateTime from, OffsetDateTime to) {
		return new MapSqlParameterSource().addValue("from", from).addValue("to", to);
	}

	private EquipmentRow equipmentRow(ResultSet rs, int rowNum) throws SQLException {
		return new EquipmentRow(
			rs.getLong("id"), rs.getString("asset_no"), rs.getString("name"), rs.getString("model"), rs.getString("maker"),
			rs.getObject("acquired_on", LocalDate.class), rs.getString("status"),
			rs.getLong("category_id"), rs.getString("category"), rs.getString("category_icon"),
			rs.getLong("location_id"), rs.getString("location"),
			rs.getInt("qty"), rs.getInt("repair"), rs.getInt("busy"));
	}
}
