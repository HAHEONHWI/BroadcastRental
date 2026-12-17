package com.dgsw.rental.approval;

import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
class ApprovalApiTests {

	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ObjectMapper json;

	private final LocalDate today = AppTime.today();

	@Test
	void stepsAreDecidedInOrderAndTheAdministratorGivesFinalApproval() {
		Browser admin = login("admin", "admin1234");
		long dept = newDepartment(admin);
		Member head = member(null, "부장");
		Member teacher = member(null, "담당교사");
		Member applicant = member(dept, null);
		assertThat(admin.put("/api/admin/departments/" + dept + "/approvers", Map.of("userIds", List.of(head.id()))).getStatusCode())
			.isEqualTo(HttpStatus.NO_CONTENT);

		assertThat(applicant.browser().get("/api/approvals/line").getBody()).contains("\"id\":" + head.id());
		JsonNode created = create(applicant, List.of(teacher.id()));
		long id = created.get("id").asLong();
		assertThat(created.get("status").asString()).isEqualTo("REQUESTED");
		assertThat(steps(created)).containsExactly(head.id() + ":PENDING", teacher.id() + ":PENDING");

		// 앞 단계가 끝나기 전에는 다음 결재자가 결재할 수 없다
		assertThat(teacher.browser().get("/api/approvals?box=PENDING").getBody()).doesNotContain("\"id\":" + id + ",");
		assertThat(teacher.browser().get("/api/approvals?box=UPCOMING").getBody()).contains("\"id\":" + id + ",");
		assertError(teacher.browser().post("/api/approvals/" + id + "/approve", Map.of()), HttpStatus.CONFLICT, "INVALID_STATE");

		assertThat(head.browser().get("/api/approvals/count").getBody()).contains("\"pending\":1");
		assertThat(head.browser().post("/api/approvals/" + id + "/approve", Map.of("comment", "확인")).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertError(head.browser().post("/api/approvals/" + id + "/approve", Map.of()), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(head.browser().get("/api/approvals?box=DONE").getBody()).contains("\"id\":" + id + ",");

		JsonNode afterLine = json.readTree(teacher.browser().post("/api/approvals/" + id + "/approve", Map.of()).getBody());
		assertThat(steps(afterLine)).containsExactly(head.id() + ":APPROVED", teacher.id() + ":APPROVED");
		// 결재선이 끝나도 대여 승인은 관리자만 한다
		assertThat(afterLine.get("status").asString()).isEqualTo("REQUESTED");
		assertThat(admin.patch("/api/admin/reservations/" + id + "/approve").getBody()).contains("\"status\":\"APPROVED\"");
		assertThat(jdbc.queryForObject("select message from audit_log where type = '대여' order by id desc limit 1", String.class)).doesNotContain("전결");
	}

	@Test
	void rejectionNeedsAReasonAndClosesTheRemainingSteps() {
		Member first = member(null, "부장");
		Member second = member(null, "교감");
		Member applicant = member(null, null);
		long id = create(applicant, List.of(first.id(), second.id())).get("id").asLong();

		assertError(first.browser().post("/api/approvals/" + id + "/reject", Map.of("comment", " ")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		JsonNode rejected = json.readTree(first.browser().post("/api/approvals/" + id + "/reject", Map.of("comment", "촬영 일정 확인 필요")).getBody());

		assertThat(rejected.get("status").asString()).isEqualTo("REJECTED");
		assertThat(steps(rejected)).containsExactly(first.id() + ":REJECTED", second.id() + ":SKIPPED");
		assertThat(rejected.get("approvals").get(0).get("comment").asString()).isEqualTo("촬영 일정 확인 필요");
		assertThat(applicant.browser().get("/api/reservations/me").getBody()).contains("촬영 일정 확인 필요");
		assertThat(second.browser().get("/api/approvals/count").getBody()).contains("\"pending\":0");
	}

	@Test
	void administratorCanDecideBeforeTheLineFinishes() {
		Browser admin = login("admin", "admin1234");
		Member approver = member(null, "부장");
		Member applicant = member(null, null);
		long id = create(applicant, List.of(approver.id())).get("id").asLong();

		JsonNode approved = json.readTree(admin.patch("/api/admin/reservations/" + id + "/approve").getBody());

		assertThat(approved.get("status").asString()).isEqualTo("APPROVED");
		assertThat(steps(approved)).containsExactly(approver.id() + ":SKIPPED");
		assertThat(jdbc.queryForObject("select message from audit_log where type = '대여' order by id desc limit 1", String.class)).endsWith("(전결)");
		assertError(approver.browser().post("/api/approvals/" + id + "/approve", Map.of()), HttpStatus.CONFLICT, "INVALID_STATE");

		long canceled = create(applicant, List.of(approver.id())).get("id").asLong();
		assertThat(applicant.browser().delete("/api/reservations/" + canceled).getBody()).contains("\"status\":\"SKIPPED\"");
	}

	@Test
	void outsidersCannotSeeOrDecideAndTheLineIsValidated() {
		Browser admin = login("admin", "admin1234");
		long dept = newDepartment(admin);
		Member approver = member(null, "부장");
		Member applicant = member(dept, null);
		Member outsider = member(null, null);
		long id = create(applicant, List.of(approver.id())).get("id").asLong();

		assertError(outsider.browser().get("/api/approvals/" + id), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertError(outsider.browser().post("/api/approvals/" + id + "/approve", Map.of()), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertThat(applicant.browser().get("/api/approvals/" + id).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(approver.browser().get("/api/approvals/" + id).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(admin.get("/api/approvals/" + id).getStatusCode()).isEqualTo(HttpStatus.OK);

		assertError(applicant.browser().post("/api/reservations", request(List.of(applicant.id()))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(applicant.browser().post("/api/reservations", request(List.of(approver.id(), approver.id()))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		jdbc.update("update users set active = false where id = ?", outsider.id());
		assertError(applicant.browser().post("/api/reservations", request(List.of(outsider.id()))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(admin.put("/api/admin/departments/" + dept + "/approvers", Map.of("userIds", List.of(outsider.id()))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(applicant.browser().put("/api/admin/departments/" + dept + "/approvers", Map.of("userIds", List.of())), HttpStatus.FORBIDDEN, "FORBIDDEN");

		// 신청자가 부서 결재선에 들어 있으면 자기 단계는 빠진다
		admin.put("/api/admin/departments/" + dept + "/approvers", Map.of("userIds", List.of(applicant.id(), approver.id())));
		assertThat(steps(create(applicant, List.of()))).containsExactly(approver.id() + ":PENDING");
		assertError(applicant.browser().post("/api/reservations", request(List.of(approver.id()))), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
	}

	private record Member(long id, Browser browser) {
	}

	/** 새 사용자를 가입·승인시키고 로그인한다. departmentId 가 없으면 교사 부서 */
	private Member member(Long departmentId, String position) {
		String loginId = "apv" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
		Long dept = departmentId != null ? departmentId : jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		new Browser(rest).open().post("/api/auth/signup", Map.of("loginId", loginId, "password", "password123", "name", "결재" + SEQ.get(), "departmentId", dept));
		jdbc.update("update users set status = 'ACTIVE', position = ? where login_id = ?", position, loginId);
		return new Member(jdbc.queryForObject("select id from users where login_id = ?", Long.class, loginId), login(loginId, "password123"));
	}

	private long newDepartment(Browser admin) {
		String name = "결재부서" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
		admin.post("/api/admin/departments", Map.of("name", name));
		return jdbc.queryForObject("select id from department where name = ?", Long.class, name);
	}

	private JsonNode create(Member applicant, List<Long> approverIds) {
		ResponseEntity<String> res = applicant.browser().post("/api/reservations", request(approverIds));
		assertThat(res.getStatusCode()).as(res.getBody()).isEqualTo(HttpStatus.CREATED);
		return json.readTree(res.getBody());
	}

	/** 다른 테스트와 겹치지 않게 새 장비로 신청한다 */
	private Map<String, Object> request(List<Long> approverIds) {
		String assetNo = "EQ-A-" + SEQ.incrementAndGet() + "-" + System.nanoTime() % 100000;
		long eq = jdbc.queryForObject("""
			insert into equipment (asset_no, category_id, location_id, name)
			values (?, (select min(id) from category), (select min(id) from location), '결재 테스트 장비') returning id
			""", Long.class, assetNo);
		jdbc.update("insert into equipment_unit (equipment_id, qr_code) values (?, ?)", eq, assetNo + "-1");
		Map<String, Object> body = new HashMap<>();
		body.put("type", "NORMAL");
		body.put("items", List.of(Map.of("equipmentId", eq, "qty", 1)));
		body.put("start", today.plusDays(1).toString());
		body.put("end", today.plusDays(2).toString());
		body.put("purpose", "결재 테스트");
		body.put("approverIds", approverIds);
		return body;
	}

	/** "결재자id:상태" 목록 */
	private static List<String> steps(JsonNode reservation) {
		return reservation.get("approvals").valueStream().map(s -> s.get("approverId").asLong() + ":" + s.get("status").asString()).toList();
	}

	private Browser login(String loginId, String password) {
		Browser b = new Browser(rest).open();
		assertThat(b.post("/api/auth/login", Map.of("loginId", loginId, "password", password)).getStatusCode()).isEqualTo(HttpStatus.OK);
		return b;
	}

	private static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).as(res.getBody()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
