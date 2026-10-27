package com.dgsw.rental;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/** 통합 테스트용 데이터와 로그인 도우미. 다른 테스트와 겹치지 않게 매번 새 데이터를 만든다 */
public record Fixtures(TestRestTemplate rest, JdbcTemplate jdbc) {

	private static final AtomicInteger SEQ = new AtomicInteger();

	public Browser login(String loginId, String password) {
		Browser b = new Browser(rest).open();
		assertThat(b.post("/api/auth/login", Map.of("loginId", loginId, "password", password)).getStatusCode()).isEqualTo(HttpStatus.OK);
		return b;
	}

	public Browser admin() {
		return login("admin", "admin1234");
	}

	/** 교사 부서로 가입시키고 바로 승인한 유저로 로그인 */
	public Browser newUser() {
		String loginId = "fx" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
		Long teacher = jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		new Browser(rest).open().post("/api/auth/signup", Map.of("loginId", loginId, "password", "password123", "name", "테스트" + SEQ.get(), "departmentId", teacher));
		jdbc.update("update users set status = 'ACTIVE' where login_id = ?", loginId);
		return login(loginId, "password123");
	}

	/** 유닛 n대짜리 장비 */
	public long newEquipment(int units) {
		String assetNo = "EQ-F-" + SEQ.incrementAndGet() + "-" + System.nanoTime() % 100000;
		long id = jdbc.queryForObject("""
			insert into equipment (asset_no, category_id, location_id, name)
			values (?, (select min(id) from category), (select min(id) from location), '테스트 장비') returning id
			""", Long.class, assetNo);
		jdbc.update("insert into equipment_unit (equipment_id, qr_code) select ?, ? || '-' || n from generate_series(1, ?) n", id, assetNo, units);
		return id;
	}

	public static Map<String, Object> rentRequest(long equipmentId, int qty, LocalDate start, LocalDate end) {
		Map<String, Object> body = new HashMap<>();
		body.put("type", "NORMAL");
		body.put("items", List.of(Map.of("equipmentId", equipmentId, "qty", qty)));
		body.put("start", start.toString());
		body.put("end", end.toString());
		body.put("purpose", "테스트 촬영");
		return body;
	}

	public static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).as(res.getBody()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
