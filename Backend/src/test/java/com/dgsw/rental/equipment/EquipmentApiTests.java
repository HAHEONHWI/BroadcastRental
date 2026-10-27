package com.dgsw.rental.equipment;

import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

/** local 프로필의 데모 데이터(R__local_seed.sql) 기준으로 확인한다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class EquipmentApiTests {

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ObjectMapper json;

	@Test
	void listShowsComputedStatusAndQuantities() {
		JsonNode list = getJson("/api/equipments");

		JsonNode camera = find(list, "EQ-2025-0001");
		assertThat(camera.get("status").asString()).isEqualTo("AVAILABLE");
		assertThat(camera.get("qty").asInt()).isEqualTo(3);
		assertThat(camera.get("avail").asInt()).isEqualTo(3); // 예약은 3일 뒤부터
		assertThat(camera.get("category").asString()).isEqualTo("카메라");
		assertThat(find(list, "EQ-2025-0002").get("status").asString()).isEqualTo("RENTED");
		JsonNode lens = find(list, "EQ-2025-0004");
		assertThat(lens.get("avail").asInt()).isEqualTo(1);
		assertThat(lens.get("rented").asInt()).isEqualTo(2);
		assertThat(find(list, "EQ-2025-0006").get("status").asString()).isEqualTo("REPAIR");
		assertThat(find(list, "EQ-2025-0009").get("status").asString()).isEqualTo("UNAVAILABLE");
		assertThat(find(list, "EQ-2025-0013").get("status").asString()).isEqualTo("DISPOSED");
		// 연체된 유닛은 반납 예정일이 지나도 나가 있는 것으로 센다
		assertThat(find(list, "EQ-2025-0012").get("avail").asInt()).isEqualTo(4);
	}

	@Test
	void periodFilterReturnsOnlyEquipmentWithFreeUnits() {
		LocalDate today = AppTime.today();

		JsonNode now = getJson("/api/equipments?from=" + today + "&to=" + today.plusDays(1));
		assertThat(assetNos(now)).doesNotContain("EQ-2025-0002", "EQ-2025-0006", "EQ-2025-0013").contains("EQ-2025-0001");

		JsonNode later = getJson("/api/equipments?from=" + today.plusDays(30) + "&to=" + today.plusDays(31));
		assertThat(assetNos(later)).contains("EQ-2025-0002");
		assertThat(find(later, "EQ-2025-0002").get("avail").asInt()).isEqualTo(2);

		assertError(new Browser(rest).get("/api/equipments?from=" + today), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(new Browser(rest).get("/api/equipments?from=" + today + "&to=" + today.minusDays(1)), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
	}

	@Test
	void detailAndNotFound() {
		long id = idOf("EQ-2025-0007");

		JsonNode detail = getJson("/api/equipments/" + id);
		assertThat(detail.get("assetNo").asString()).isEqualTo("EQ-2025-0007");
		assertThat(detail.get("avail").asInt()).isEqualTo(5);

		assertError(new Browser(rest).get("/api/equipments/999999"), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void scheduleCountsBookedUnitsPerDay() {
		long id = idOf("EQ-2025-0001");
		LocalDate today = AppTime.today();

		JsonNode schedule = getJson("/api/equipments/schedule?days=14&equipmentId=" + id);

		assertThat(schedule.get("from").asString()).isEqualTo(today.toString());
		assertThat(schedule.get("rows")).hasSize(1);
		JsonNode booked = schedule.get("rows").get(0).get("booked");
		assertThat(booked).hasSize(14);
		assertThat(booked.get(0).asInt()).isZero();
		assertThat(booked.get(4).asInt()).isEqualTo(1); // 3일 뒤 ~ 6일 뒤 예약
		assertThat(booked.get(10).asInt()).isZero();

		assertError(new Browser(rest).get("/api/equipments/schedule?days=100"), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
	}

	@Test
	void homeSummaryNoticesAndCatalog() {
		JsonNode summary = getJson("/api/home/summary");
		assertThat(summary.get("overdueCount").asLong()).isGreaterThanOrEqualTo(1);
		assertThat(summary.get("repairUnits").asInt()).isGreaterThanOrEqualTo(5);
		assertThat(summary.get("rentedUnits").asInt()).isGreaterThanOrEqualTo(9);

		JsonNode notices = getJson("/api/notices?size=3");
		assertThat(notices.get("content")).hasSize(3);
		assertThat(notices.get("totalElements").asLong()).isEqualTo(7);
		assertThat(notices.get("content").get(0).get("title").asString()).startsWith("10월 정기 장비 점검");

		// 다른 테스트가 분류·보관장소를 더할 수 있어 시드 수 이상인지만 본다
		assertThat(getJson("/api/categories").size()).isGreaterThanOrEqualTo(8);
		assertThat(getJson("/api/locations").size()).isGreaterThanOrEqualTo(5);
	}

	@Test
	void favoritesNeedLoginAndAreIdempotent() {
		assertError(new Browser(rest).get("/api/favorites"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

		Browser user = new Browser(rest).open();
		assertThat(user.post("/api/auth/login", Map.of("loginId", "2419", "password", "test1234")).getStatusCode()).isEqualTo(HttpStatus.OK);
		long id = idOf("EQ-2025-0005");

		assertThat(user.put("/api/favorites/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(user.put("/api/favorites/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(user.get("/api/favorites").getBody()).isEqualTo("[" + id + "]");

		assertThat(user.delete("/api/favorites/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(user.get("/api/favorites").getBody()).isEqualTo("[]");

		assertError(user.put("/api/favorites/999999"), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	private JsonNode getJson(String path) {
		ResponseEntity<String> res = new Browser(rest).get(path);
		assertThat(res.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
		return json.readTree(res.getBody());
	}

	private static JsonNode find(JsonNode list, String assetNo) {
		for (JsonNode e : list) {
			if (e.get("assetNo").asString().equals(assetNo)) {
				return e;
			}
		}
		throw new AssertionError(assetNo + " not found");
	}

	private static List<String> assetNos(JsonNode list) {
		return list.valueStream().map(e -> e.get("assetNo").asString()).toList();
	}

	private long idOf(String assetNo) {
		return jdbc.queryForObject("SELECT id FROM equipment WHERE asset_no = ?", Long.class, assetNo);
	}

	private static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
