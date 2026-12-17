package com.dgsw.rental.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class ReservationApiTests {

	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ObjectMapper json;

	private final LocalDate today = AppTime.today();

	@Test
	void normalRequestHoldsUnitsUntilCanceled() {
		Browser user = login("2419", "test1234");
		long eq = newEquipment(2);

		ResponseEntity<String> created = user.post("/api/reservations", normal(eq, 2, today.plusDays(1), today.plusDays(2)));
		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		JsonNode r = json.readTree(created.getBody());
		assertThat(r.get("status").asString()).isEqualTo("REQUESTED");
		assertThat(r.get("rentalNo").asString()).matches("R-\\d{4}-\\d{3,}");
		assertThat(r.get("start").asString()).isEqualTo(today.plusDays(1).toString());
		assertThat(r.get("end").asString()).isEqualTo(today.plusDays(2).toString());
		assertThat(r.get("items").get(0).get("qty").asInt()).isEqualTo(2);
		assertThat(jdbc.queryForObject("select bool_or(active) from reservation_item where reservation_id = ?", Boolean.class, r.get("id").asLong())).isFalse();

		// 승인 대기 신청도 유닛을 잡아 두므로 겹치는 기간에는 더 빌릴 수 없다
		assertError(user.post("/api/reservations", normal(eq, 1, today.plusDays(2), today.plusDays(3))), HttpStatus.CONFLICT, "RESERVATION_CONFLICT");
		assertThat(user.post("/api/reservations", normal(eq, 2, today.plusDays(5), today.plusDays(6))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(user.get("/api/equipments?from=" + today.plusDays(1) + "&to=" + today.plusDays(2)).getBody()).doesNotContain("\"id\":" + eq + ",");

		ResponseEntity<String> canceled = user.delete("/api/reservations/" + r.get("id").asLong());
		assertThat(canceled.getBody()).contains("\"status\":\"CANCELED\"");
		assertError(user.delete("/api/reservations/" + r.get("id").asLong()), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(user.post("/api/reservations", normal(eq, 2, today.plusDays(1), today.plusDays(2))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	@Test
	void urgentRequestIsApprovedImmediately() {
		Browser user = login("2419", "test1234");
		long department = jdbc.queryForObject("select department_id from users where login_id = '2419'", Long.class);
		long eq = newEquipment(1);
		Map<String, Object> body = normal(eq, 1, today, today.plusDays(1));
		body.put("type", "URGENT");

		assertError(user.post("/api/reservations", body), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		body.put("urgentReason", "촬영 장비 고장");
		Browser admin = login("admin", "admin1234");
		admin.put("/api/admin/departments/" + department + "/urgent-rental", Map.of("allowed", true));
		ResponseEntity<String> created;
		try {
			created = user.post("/api/reservations", body);
		} finally {
			admin.put("/api/admin/departments/" + department + "/urgent-rental", Map.of("allowed", false));
		}
		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		JsonNode r = json.readTree(created.getBody());
		assertThat(r.get("status").asString()).isEqualTo("APPROVED");
		assertThat(jdbc.queryForObject("select bool_and(active) from reservation_item where reservation_id = ?", Boolean.class, r.get("id").asLong())).isTrue();
		// 승인된 신청은 취소할 수 없다
		assertError(user.delete("/api/reservations/" + r.get("id").asLong()), HttpStatus.CONFLICT, "INVALID_STATE");
	}

	@Test
	void urgentAccessRequiresTheDirectDepartmentAndCanBeRevoked() {
		Browser admin = login("admin", "admin1234");
		String name = "긴급설정" + System.nanoTime();
		admin.post("/api/admin/departments", Map.of("name", name));
		long parent = jdbc.queryForObject("select id from department where name = ?", Long.class, name);
		admin.post("/api/admin/departments", Map.of("name", "하위", "parentId", parent));
		long child = jdbc.queryForObject("select id from department where parent_id = ?", Long.class, parent);
		String loginId = approvedUser();
		jdbc.update("update users set department_id = ? where login_id = ?", child, loginId);
		Browser user = login(loginId, "password123");
		long eq = newEquipment(2);
		Map<String, Object> request = normal(eq, 1, today, today);
		request.put("type", "URGENT");
		request.put("urgentReason", "긴급 촬영");

		assertThat(user.get("/api/me").getBody()).contains("\"urgentRentalAllowed\":false");
		assertError(user.post("/api/reservations", request), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertError(user.put("/api/admin/departments/" + child + "/urgent-rental", Map.of("allowed", true)), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertThat(admin.put("/api/admin/departments/" + parent + "/urgent-rental", Map.of("allowed", true)).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertError(user.post("/api/reservations", request), HttpStatus.FORBIDDEN, "FORBIDDEN");

		assertThat(admin.put("/api/admin/departments/" + child + "/urgent-rental", Map.of("allowed", true)).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(user.get("/api/me").getBody()).contains("\"urgentRentalAllowed\":true");
		assertThat(user.post("/api/reservations", request).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		admin.put("/api/admin/departments/" + child + "/urgent-rental", Map.of("allowed", false));
		assertError(user.post("/api/reservations", request), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertThat(user.post("/api/reservations", normal(eq, 1, today.plusDays(5), today.plusDays(5))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertError(admin.post("/api/reservations", request), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	@Test
	void periodAndItemRulesAreChecked() {
		Browser user = login("2419", "test1234");
		long eq = newEquipment(3);

		assertError(user.post("/api/reservations", normal(eq, 1, today, today.plusDays(1))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(user.post("/api/reservations", normal(eq, 1, today.plusDays(1), today.plusDays(15))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(user.post("/api/reservations", normal(eq, 1, today.plusDays(3), today.plusDays(2))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		Map<String, Object> urgentLate = normal(eq, 1, today.plusDays(2), today.plusDays(3));
		urgentLate.put("type", "URGENT");
		urgentLate.put("urgentReason", "급함");
		assertError(user.post("/api/reservations", urgentLate), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		Map<String, Object> empty = normal(eq, 1, today.plusDays(1), today.plusDays(2));
		empty.put("items", List.of());
		assertError(user.post("/api/reservations", empty), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		Map<String, Object> twice = normal(eq, 1, today.plusDays(1), today.plusDays(2));
		twice.put("items", List.of(Map.of("equipmentId", eq, "qty", 1), Map.of("equipmentId", eq, "qty", 1)));
		assertError(user.post("/api/reservations", twice), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		assertError(user.post("/api/reservations", normal(999999, 1, today.plusDays(1), today.plusDays(2))), HttpStatus.NOT_FOUND, "NOT_FOUND");
		long disposed = jdbc.queryForObject("select id from equipment where asset_no = 'EQ-2025-0013'", Long.class);
		assertError(user.post("/api/reservations", normal(disposed, 1, today.plusDays(1), today.plusDays(2))), HttpStatus.CONFLICT, "INVALID_STATE");
		assertError(user.post("/api/reservations", normal(eq, 4, today.plusDays(1), today.plusDays(2))), HttpStatus.CONFLICT, "RESERVATION_CONFLICT");
	}

	@Test
	void concurrentRequestsForTheLastUnitDoNotDoubleBook() throws Exception {
		long eq = newEquipment(1);
		int threads = 6;
		List<Browser> users = new ArrayList<>();
		for (int i = 0; i < threads; i++) {
			users.add(login("2419", "test1234"));
		}
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(1);
		List<Future<HttpStatus>> results = new ArrayList<>();
		for (Browser u : users) {
			results.add(pool.submit(() -> {
				ready.await();
				return HttpStatus.valueOf(u.post("/api/reservations", normal(eq, 1, today.plusDays(1), today.plusDays(3))).getStatusCode().value());
			}));
		}
		ready.countDown();
		List<HttpStatus> statuses = new ArrayList<>();
		for (Future<HttpStatus> f : results) {
			statuses.add(f.get());
		}
		pool.shutdown();

		assertThat(statuses).containsOnlyOnce(HttpStatus.CREATED);
		assertThat(statuses).filteredOn(s -> s != HttpStatus.CREATED).containsOnly(HttpStatus.CONFLICT);
		assertThat(jdbc.queryForObject("""
			select count(*) from reservation_item i join equipment_unit u on u.id = i.unit_id where u.equipment_id = ?
			""", Integer.class, eq)).isEqualTo(1);
	}

	@Test
	void usersSeeOnlyTheirOwnReservations() {
		Browser owner = login("2419", "test1234");
		Browser other = login(approvedUser(), "password123");
		long eq = newEquipment(1);
		JsonNode r = json.readTree(owner.post("/api/reservations", normal(eq, 1, today.plusDays(1), today.plusDays(1))).getBody());
		String rentalNo = r.get("rentalNo").asString();

		assertThat(owner.get("/api/reservations/me?size=100").getBody()).contains(rentalNo);
		assertThat(other.get("/api/reservations/me").getBody()).doesNotContain(rentalNo).contains("\"totalElements\":0");
		assertError(other.delete("/api/reservations/" + r.get("id").asLong()), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertError(new Browser(rest).get("/api/reservations/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		assertThat(owner.get("/api/reservations/me?status=REQUESTED&size=100").getBody()).contains(rentalNo).doesNotContain("\"status\":\"CHECKED_OUT\"");
	}

	@Test
	void returnCanBeRequestedOnlyWhileCheckedOut() {
		String loginId = approvedUser();
		Browser user = login(loginId, "password123");
		long eq = newEquipment(1);
		long userId = jdbc.queryForObject("select id from users where login_id = ?", Long.class, loginId);
		long checkedOut = jdbc.queryForObject("""
			insert into reservation (rental_no, user_id, type, start_at, end_at, purpose, status)
			values (?, ?, 'NORMAL', now() - interval '1 day', now() + interval '1 day', '테스트', 'CHECKED_OUT') returning id
			""", Long.class, "R-T-" + SEQ.incrementAndGet(), userId);
		jdbc.update("""
			insert into reservation_item (reservation_id, unit_id, start_at, end_at, active)
			select r.id, u.id, r.start_at, r.end_at, true from reservation r, equipment_unit u where r.id = ? and u.equipment_id = ?
			""", checkedOut, eq);

		assertThat(user.post("/api/reservations/" + checkedOut + "/return-request", null).getBody()).contains("\"status\":\"RETURN_REQUESTED\"");
		assertError(user.post("/api/reservations/" + checkedOut + "/return-request", null), HttpStatus.CONFLICT, "INVALID_STATE");
	}

	@Test
	void homeRentalsArePublicWithoutPersonalInfo() {
		ResponseEntity<String> res = new Browser(rest).get("/api/home/rentals");

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(res.getBody()).startsWith("[{").contains("\"equipmentName\"").doesNotContain("purpose", "rentalNo", "2419");
	}

	private Browser login(String loginId, String password) {
		Browser b = new Browser(rest).open();
		assertThat(b.post("/api/auth/login", Map.of("loginId", loginId, "password", password)).getStatusCode()).isEqualTo(HttpStatus.OK);
		return b;
	}

	/** 교사 부서로 가입시키고 바로 승인한 아이디 */
	private String approvedUser() {
		String loginId = "rsv" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
		Long teacher = jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		new Browser(rest).open().post("/api/auth/signup", Map.of("loginId", loginId, "password", "password123", "name", "예약테스트", "departmentId", teacher));
		jdbc.update("update users set status = 'ACTIVE' where login_id = ?", loginId);
		return loginId;
	}

	/** 다른 테스트와 겹치지 않게 유닛 n대짜리 장비를 새로 만든다 */
	private long newEquipment(int units) {
		String assetNo = "EQ-T-" + SEQ.incrementAndGet() + "-" + System.nanoTime() % 100000;
		long id = jdbc.queryForObject("""
			insert into equipment (asset_no, category_id, location_id, name)
			values (?, (select min(id) from category), (select min(id) from location), '예약 테스트 장비') returning id
			""", Long.class, assetNo);
		jdbc.update("insert into equipment_unit (equipment_id, qr_code) select ?, ? || '-' || n from generate_series(1, ?) n", id, assetNo, units);
		return id;
	}

	private static Map<String, Object> normal(long equipmentId, int qty, LocalDate start, LocalDate end) {
		Map<String, Object> body = new HashMap<>();
		body.put("type", "NORMAL");
		body.put("items", List.of(Map.of("equipmentId", equipmentId, "qty", qty)));
		body.put("start", start.toString());
		body.put("end", end.toString());
		body.put("purpose", "테스트 촬영");
		return body;
	}

	private static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).as(res.getBody()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
