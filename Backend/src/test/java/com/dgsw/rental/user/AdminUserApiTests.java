package com.dgsw.rental.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class AdminUserApiTests {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final String PASSWORD = "password123";

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void pendingSignupsAreListedForAdmin() {
		String loginId = signup();
		Browser admin = admin();

		ResponseEntity<String> res = admin.get("/api/admin/users?status=PENDING");

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(res.getBody()).contains("\"loginId\":\"" + loginId + "\"", "\"departmentName\":\"교사\"", "\"status\":\"PENDING\"", "\"page\":0", "\"size\":20");
		assertThat(res.getBody()).doesNotContain("\"status\":\"ACTIVE\"");
	}

	@Test
	void approvedUserCanLogin() {
		String loginId = signup();
		Browser user = new Browser(rest).open();
		assertError(user.post("/api/auth/login", login(loginId)), HttpStatus.FORBIDDEN, "USER_PENDING");

		ResponseEntity<String> approved = admin().patch("/api/admin/users/" + idOf(loginId) + "/approve");

		assertThat(approved.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(approved.getBody()).contains("\"status\":\"ACTIVE\"");
		assertThat(user.post("/api/auth/login", login(loginId)).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void rejectedUserCannotLoginAndCanBeApprovedLater() {
		String loginId = signup();
		Browser admin = admin();

		assertThat(admin.patch("/api/admin/users/" + idOf(loginId) + "/reject").getBody()).contains("\"status\":\"REJECTED\"");
		assertError(new Browser(rest).open().post("/api/auth/login", login(loginId)), HttpStatus.FORBIDDEN, "USER_REJECTED");

		// 거절된 계정은 다시 거절할 수 없지만, 잘못 거절했으면 승인할 수 있다
		assertError(admin.patch("/api/admin/users/" + idOf(loginId) + "/reject"), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(admin.patch("/api/admin/users/" + idOf(loginId) + "/approve").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertError(admin.patch("/api/admin/users/" + idOf(loginId) + "/approve"), HttpStatus.CONFLICT, "INVALID_STATE");
	}

	@Test
	void unknownUserIsNotFound() {
		assertError(admin().patch("/api/admin/users/999999/approve"), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void invalidQueryIsBadRequest() {
		Browser admin = admin();

		assertError(admin.get("/api/admin/users?status=UNKNOWN"), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(admin.get("/api/admin/users?size=500"), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
	}

	@Test
	void onlyAdminCanUseAdminApi() {
		String loginId = signup();
		jdbc.update("update users set status = 'ACTIVE' where login_id = ?", loginId);
		Browser user = new Browser(rest).open();
		user.post("/api/auth/login", login(loginId));

		assertError(user.get("/api/admin/users?status=PENDING"), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertError(user.patch("/api/admin/users/" + idOf(loginId) + "/approve"), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertError(new Browser(rest).get("/api/admin/users"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	/** 교사 부서로 가입시키고 아이디를 돌려준다 */
	private String signup() {
		String loginId = "appr" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
		Long teacher = jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		ResponseEntity<String> res = new Browser(rest).open().post("/api/auth/signup",
			Map.of("loginId", loginId, "password", PASSWORD, "name", "승인테스트", "departmentId", teacher));
		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return loginId;
	}

	private Browser admin() {
		Browser admin = new Browser(rest).open();
		assertThat(admin.post("/api/auth/login", Map.of("loginId", "admin", "password", "admin1234")).getStatusCode()).isEqualTo(HttpStatus.OK);
		return admin;
	}

	private Long idOf(String loginId) {
		return jdbc.queryForObject("select id from users where login_id = ?", Long.class, loginId);
	}

	private static Map<String, String> login(String loginId) {
		return Map.of("loginId", loginId, "password", PASSWORD);
	}

	private static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
