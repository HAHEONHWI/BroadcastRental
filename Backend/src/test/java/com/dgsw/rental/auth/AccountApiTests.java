package com.dgsw.rental.auth;

import static com.dgsw.rental.Fixtures.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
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

/** 본인 정보 수정, 비밀번호 변경, 관리자의 비밀번호 초기화 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class AccountApiTests {

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	Fixtures fx() {
		return new Fixtures(rest, jdbc);
	}

	@Test
	void changesPasswordAndEndsOtherSessions() {
		Browser user = fx().newUser();
		String loginId = loginIdOf(user);
		Browser otherDevice = fx().login(loginId, "password123");

		assertError(user.put("/api/me/password", Map.of("currentPassword", "wrong-pass", "newPassword", "newpass456")), HttpStatus.BAD_REQUEST, "WRONG_PASSWORD");
		assertError(user.put("/api/me/password", Map.of("currentPassword", "password123", "newPassword", "short")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		assertThat(user.put("/api/me/password", Map.of("currentPassword", "password123", "newPassword", "newpass456")).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

		// 바꾼 기기는 계속 로그인돼 있고, 다른 기기는 로그아웃된다
		assertThat(user.get("/api/me").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(otherDevice.get("/api/me").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertError(new Browser(rest).open().post("/api/auth/login", Map.of("loginId", loginId, "password", "password123")), HttpStatus.UNAUTHORIZED, "LOGIN_FAILED");
		fx().login(loginId, "newpass456");
	}

	@Test
	void updatesOwnEmail() {
		Browser user = fx().newUser();

		ResponseEntity<String> res = user.patch("/api/me", Map.of("email", "me@dgsw.hs.kr"));

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(res.getBody()).contains("\"email\":\"me@dgsw.hs.kr\"");
		assertError(user.patch("/api/me", Map.of("email", "not-an-email")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		// 비우면 메일 알림을 받지 않는다
		assertThat(user.patch("/api/me", Map.of("email", "")).getBody()).contains("\"email\":null");
	}

	@Test
	void adminResetsForgottenPassword() {
		Browser user = fx().newUser();
		String loginId = loginIdOf(user);
		long id = jdbc.queryForObject("select id from users where login_id = ?", Long.class, loginId);

		ResponseEntity<String> res = fx().admin().post("/api/admin/users/" + id + "/password-reset", null);

		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
		String temp = res.getBody().replaceAll(".*\"temporaryPassword\":\"([^\"]+)\".*", "$1");
		assertThat(temp).hasSize(10);
		// 로그인 중이던 세션은 끊기고, 예전 비밀번호로는 못 들어온다
		assertThat(user.get("/api/me").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertError(new Browser(rest).open().post("/api/auth/login", Map.of("loginId", loginId, "password", "password123")), HttpStatus.UNAUTHORIZED, "LOGIN_FAILED");

		// 임시 비밀번호로 들어오면 바꾸라는 표시가 붙고, 바꾸면 사라진다
		Browser again = fx().login(loginId, temp);
		assertThat(again.get("/api/me").getBody()).contains("\"passwordTemporary\":true");
		again.put("/api/me/password", Map.of("currentPassword", temp, "newPassword", "mynewpass1"));
		assertThat(again.get("/api/me").getBody()).contains("\"passwordTemporary\":false");
	}

	@Test
	void onlyAdminCanResetOthersPassword() {
		Browser user = fx().newUser();
		long adminId = jdbc.queryForObject("select id from users where login_id = 'admin'", Long.class);

		assertError(user.post("/api/admin/users/" + adminId + "/password-reset", null), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertError(fx().admin().post("/api/admin/users/" + adminId + "/password-reset", null), HttpStatus.CONFLICT, "INVALID_STATE");
	}

	@Test
	void accountApisNeedLogin() {
		Browser guest = new Browser(rest).open();
		assertError(guest.put("/api/me/password", Map.of("currentPassword", "password123", "newPassword", "newpass456")), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		assertError(guest.patch("/api/me", Map.of("email", "a@b.kr")), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	private static String loginIdOf(Browser b) {
		return b.get("/api/me").getBody().replaceAll(".*\"loginId\":\"([^\"]+)\".*", "$1");
	}
}
