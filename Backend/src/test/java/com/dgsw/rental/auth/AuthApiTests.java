package com.dgsw.rental.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
import java.util.HashMap;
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
class AuthApiTests {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final String PASSWORD = "password123";

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void departmentsAreReturnedAsTree() {
		ResponseEntity<String> res = new Browser(rest).get("/api/departments");

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(res.getBody()).startsWith("[{").contains("\"name\":\"교사\",\"children\":[]").contains("\"name\":\"1학년부\"");
	}

	@Test
	void signupCreatesPendingUserThatCannotLogin() {
		Browser browser = new Browser(rest).open();
		String loginId = newLoginId();

		assertThat(browser.post("/api/auth/signup", signup(loginId, broadcastFirstGrade(), "장비 담당")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(jdbc.queryForObject("select status from users where login_id = ?", String.class, loginId)).isEqualTo("PENDING");

		assertError(browser.post("/api/auth/login", login(loginId, PASSWORD)), HttpStatus.FORBIDDEN, "USER_PENDING");
		// 비밀번호가 틀리면 계정 상태를 알려주지 않는다
		assertError(browser.post("/api/auth/login", login(loginId, "wrong-password")), HttpStatus.UNAUTHORIZED, "LOGIN_FAILED");
	}

	@Test
	void duplicateLoginIdIsRejected() {
		Browser browser = new Browser(rest).open();
		String loginId = newLoginId();
		browser.post("/api/auth/signup", signup(loginId, teacher(), null));

		assertError(browser.post("/api/auth/signup", signup(loginId, teacher(), null)), HttpStatus.CONFLICT, "DUPLICATE");
	}

	@Test
	void signupValidatesDepartmentAndInput() {
		Browser browser = new Browser(rest).open();
		Long broadcast = jdbc.queryForObject("select id from department where name = '방송부' and parent_id is null", Long.class);

		// 하위 부서가 있는 부서는 직접 고를 수 없고, 하위 부서를 고르면 세부 직위가 필요하다
		assertError(browser.post("/api/auth/signup", signup(newLoginId(), broadcast, "장비 담당")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(browser.post("/api/auth/signup", signup(newLoginId(), broadcastFirstGrade(), " ")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		Map<String, Object> shortPassword = signup(newLoginId(), teacher(), null);
		shortPassword.put("password", "short");
		ResponseEntity<String> res = browser.post("/api/auth/signup", shortPassword);
		assertError(res, HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertThat(res.getBody()).contains("\"password\":\"비밀번호는 8~64자로 입력하세요.\"");
	}

	@Test
	void postWithoutCsrfTokenIsForbidden() {
		// XSRF-TOKEN 쿠키를 받기 전이라 헤더 없이 보낸다
		assertError(new Browser(rest).post("/api/auth/signup", signup(newLoginId(), teacher(), null)), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	@Test
	void approvedUserLogsInAndOut() {
		Browser browser = new Browser(rest).open();
		String loginId = newLoginId();
		browser.post("/api/auth/signup", signup(loginId, broadcastFirstGrade(), "장비 담당"));
		jdbc.update("update users set status = 'ACTIVE' where login_id = ?", loginId);

		ResponseEntity<String> login = browser.post("/api/auth/login", login(loginId, PASSWORD));
		assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(login.getBody()).contains("\"role\":\"USER\"", "\"departmentName\":\"방송부 1학년부\"", "\"position\":\"장비 담당\"");
		assertThat(browser.cookie("SESSION")).isNotBlank();
		assertThat(jdbc.queryForObject("select last_login_at is not null from users where login_id = ?", Boolean.class, loginId)).isTrue();

		ResponseEntity<String> me = browser.get("/api/me");
		assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(me.getBody()).contains("\"loginId\":\"" + loginId + "\"");
		assertError(browser.get("/api/admin/users"), HttpStatus.FORBIDDEN, "FORBIDDEN");

		assertThat(browser.post("/api/auth/logout", null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertError(browser.get("/api/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	@Test
	void rejectedAndInactiveUsersCannotLogin() {
		Browser browser = new Browser(rest).open();
		String loginId = newLoginId();
		browser.post("/api/auth/signup", signup(loginId, teacher(), null));

		jdbc.update("update users set status = 'REJECTED' where login_id = ?", loginId);
		assertError(browser.post("/api/auth/login", login(loginId, PASSWORD)), HttpStatus.FORBIDDEN, "USER_REJECTED");

		jdbc.update("update users set status = 'ACTIVE', active = false where login_id = ?", loginId);
		assertError(browser.post("/api/auth/login", login(loginId, PASSWORD)), HttpStatus.FORBIDDEN, "USER_INACTIVE");
	}

	@Test
	void initialAdminCanLogin() {
		Browser browser = new Browser(rest).open();

		ResponseEntity<String> res = browser.post("/api/auth/login", login("admin", "admin1234"));

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(res.getBody()).contains("\"role\":\"ADMIN\"");
		// 관리자 경로는 보안 필터를 통과한다 (컨트롤러는 아직 없어서 404)
		assertThat(browser.get("/api/admin/users").getStatusCode()).isNotIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
	}

	private static String newLoginId() {
		return "user" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000;
	}

	private static Map<String, Object> signup(String loginId, Long departmentId, String position) {
		Map<String, Object> body = new HashMap<>();
		body.put("loginId", loginId);
		body.put("password", PASSWORD);
		body.put("name", "테스트");
		body.put("email", loginId + "@dgsw.hs.kr");
		body.put("departmentId", departmentId);
		body.put("position", position);
		return body;
	}

	private static Map<String, Object> login(String loginId, String password) {
		return Map.of("loginId", loginId, "password", password);
	}

	private Long teacher() {
		return jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
	}

	private Long broadcastFirstGrade() {
		return jdbc.queryForObject("""
			select c.id from department c join department p on c.parent_id = p.id
			where p.name = '방송부' and c.name = '1학년부'
			""", Long.class);
	}

	private static void assertError(ResponseEntity<String> res, HttpStatus status, String code) {
		assertThat(res.getStatusCode()).isEqualTo(status);
		assertThat(res.getBody()).contains("\"code\":\"" + code + "\"");
	}
}
