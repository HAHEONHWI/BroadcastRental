package com.dgsw.rental.equipment;

import static com.dgsw.rental.Fixtures.assertError;
import static com.dgsw.rental.Fixtures.rentRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class AdminEquipmentApiTests {

	/** 1x1 투명 PNG */
	private static final byte[] PNG = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ObjectMapper json;

	private Fixtures fx;
	private Browser admin;

	@BeforeEach
	void setUp() {
		fx = new Fixtures(rest, jdbc);
		admin = fx.admin();
	}

	@Test
	void createUpdateStatusAndDelete() {
		JsonNode created = json.readTree(admin.post("/api/admin/equipments", save("테스트 카메라", 3)).getBody());
		long id = created.get("id").asLong();
		assertThat(created.get("assetNo").asString()).matches("EQ-" + AppTime.today().getYear() + "-\\d{4}");
		assertThat(created.get("qty").asInt()).isEqualTo(3);
		assertThat(json.readTree(admin.get("/api/admin/equipments/" + id + "/units").getBody())).hasSize(3);

		JsonNode updated = json.readTree(admin.put("/api/admin/equipments/" + id, save("테스트 카메라 II", 5)).getBody());
		assertThat(updated.get("name").asString()).isEqualTo("테스트 카메라 II");
		assertThat(updated.get("qty").asInt()).isEqualTo(5);
		assertError(admin.put("/api/admin/equipments/" + id, save("줄이기", 2)), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		assertThat(admin.patch("/api/admin/equipments/" + id + "/status", Map.of("status", "UNAVAILABLE")).getBody()).contains("\"status\":\"UNAVAILABLE\"");
		assertThat(admin.delete("/api/admin/equipments/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertError(admin.get("/api/equipments/" + id), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void equipmentWithHistoryCannotBeDeletedButCanBeDisposed() {
		long eq = fx.newEquipment(1);
		Browser user = fx.newUser();
		long reservation = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, AppTime.today().plusDays(1), AppTime.today().plusDays(1))).getBody()).get("id").asLong();
		assertError(admin.delete("/api/admin/equipments/" + eq), HttpStatus.CONFLICT, "IN_USE");

		assertThat(admin.post("/api/admin/disposals", Map.of("equipmentId", eq, "reason", "내구연한 경과")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertError(admin.post("/api/admin/disposals", Map.of("equipmentId", eq, "reason", "다시")), HttpStatus.CONFLICT, "DUPLICATE");
		long disposal = jdbc.queryForObject("select id from disposal where equipment_id = ?", Long.class, eq);
		// 승인 대기 신청이 남아 있으면 확정할 수 없다
		assertError(admin.patch("/api/admin/disposals/" + disposal + "/confirm"), HttpStatus.CONFLICT, "IN_USE");
		admin.patch("/api/admin/reservations/" + reservation + "/reject");
		assertThat(admin.patch("/api/admin/disposals/" + disposal + "/confirm").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(json.readTree(admin.get("/api/equipments/" + eq).getBody()).get("status").asString()).isEqualTo("DISPOSED");
		assertThat(admin.get("/api/admin/disposals").getBody()).contains("\"state\":\"DONE\"");
	}

	@Test
	void unitsAndRepairs() {
		long eq = fx.newEquipment(3);
		JsonNode units = json.readTree(admin.get("/api/admin/equipments/" + eq + "/units").getBody());
		long lost = units.get(0).get("id").asLong();
		long broken = units.get(1).get("id").asLong();

		assertThat(admin.patch("/api/admin/units/" + lost, Map.of("condition", "LOST")).getBody()).contains("\"condition\":\"LOST\"");
		assertThat(json.readTree(admin.get("/api/equipments/" + eq).getBody()).get("qty").asInt()).isEqualTo(2);

		assertThat(admin.post("/api/admin/repairs", Map.of("unitId", broken, "issue", "전원 불량", "vendor", "소니 서비스")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		JsonNode detail = json.readTree(admin.get("/api/equipments/" + eq).getBody());
		assertThat(detail.get("repair").asInt()).isEqualTo(1);
		assertThat(detail.get("avail").asInt()).isEqualTo(1);

		long repair = jdbc.queryForObject("select id from repair where unit_id = ?", Long.class, broken);
		assertThat(admin.patch("/api/admin/repairs/" + repair + "/next").getBody()).isEqualTo("{\"stage\":\"IN_PROGRESS\"}");
		assertThat(admin.patch("/api/admin/repairs/" + repair + "/next").getBody()).isEqualTo("{\"stage\":\"DONE\"}");
		assertError(admin.patch("/api/admin/repairs/" + repair + "/next"), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(jdbc.queryForObject("select condition from equipment_unit where id = ?", String.class, broken)).isEqualTo("NORMAL");
		assertThat(admin.get("/api/admin/repairs").getBody()).contains("전원 불량");
	}

	@Test
	void inspectionsAreRecorded() {
		long eq = fx.newEquipment(1);
		Map<String, Object> body = Map.of("equipmentId", eq, "type", "REGULAR", "inspectedOn", AppTime.today().toString(), "result", "OK", "memo", "외관 양호");

		assertThat(admin.post("/api/admin/inspections", body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(admin.get("/api/admin/inspections").getBody()).contains("외관 양호", "\"inspector\":\"관리자\"");
	}

	@Test
	void imageUploadAndServe() {
		long eq = fx.newEquipment(1);

		assertError(admin.upload("/api/admin/equipments/" + eq + "/image", "file", "hello".getBytes(), "a.txt", MediaType.TEXT_PLAIN), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		JsonNode updated = json.readTree(admin.upload("/api/admin/equipments/" + eq + "/image", "file", PNG, "a.png", MediaType.IMAGE_PNG).getBody());
		String url = updated.get("imageUrl").asString();
		assertThat(url).startsWith("/api/equipments/" + eq + "/image?v=");

		ResponseEntity<byte[]> image = rest.getForEntity(url, byte[].class);
		assertThat(image.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
		assertThat(image.getBody()).isEqualTo(PNG);
	}

	@Test
	void categoriesLocationsAndQr() {
		String name = "분류" + System.nanoTime() % 100000;
		assertThat(admin.post("/api/admin/categories", Map.of("name", name, "icon", "camera")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertError(admin.post("/api/admin/categories", Map.of("name", name)), HttpStatus.CONFLICT, "DUPLICATE");
		long catId = jdbc.queryForObject("select id from category where name = ?", Long.class, name);
		assertThat(admin.delete("/api/admin/categories/" + catId).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		long usedCat = jdbc.queryForObject("select id from category where name = '카메라'", Long.class);
		assertError(admin.delete("/api/admin/categories/" + usedCat), HttpStatus.CONFLICT, "IN_USE");

		String loc = "장소" + System.nanoTime() % 100000;
		assertThat(admin.post("/api/admin/locations", Map.of("name", loc, "managerName", "박성호")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(admin.get("/api/locations").getBody()).contains(loc, "박성호");

		long eq = fx.newEquipment(2);
		List<String> before = jdbc.queryForList("select qr_code from equipment_unit where equipment_id = ? order by id", String.class, eq);
		assertThat(admin.post("/api/admin/qr/reissue", Map.of("equipmentIds", List.of(eq))).getBody()).isEqualTo("{\"units\":2}");
		List<String> after = jdbc.queryForList("select qr_code from equipment_unit where equipment_id = ? order by id", String.class, eq);
		assertThat(after).doesNotContainAnyElementsOf(before);
		assertThat(json.readTree(admin.get("/api/admin/qr/labels?equipmentId=" + eq).getBody())).hasSize(2);
	}

	@Test
	void usersCannotManageEquipment() {
		Browser user = fx.newUser();
		assertError(user.post("/api/admin/equipments", save("몰래", 1)), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertError(user.get("/api/admin/inspections"), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	private Map<String, Object> save(String name, int qty) {
		Map<String, Object> body = new HashMap<>();
		body.put("name", name);
		body.put("model", "모델");
		body.put("maker", "제조사");
		body.put("categoryId", jdbc.queryForObject("select min(id) from category", Long.class));
		body.put("locationId", jdbc.queryForObject("select min(id) from location", Long.class));
		body.put("acquiredOn", AppTime.today().toString());
		body.put("qty", qty);
		return body;
	}
}
