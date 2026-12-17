package com.dgsw.rental.auth;

import static com.dgsw.rental.Fixtures.assertError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.audit.AuditLogger;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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

	@MockitoSpyBean
	AuditLogger auditLogger;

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

	@Test
	void pendingLoginsCannotOutliveAccountRevocation() throws Exception {
		Browser admin = fx().admin();
		for (String action : List.of("active", "password-reset", "role")) {
			Browser user = fx().newUser();
			String loginId = loginIdOf(user);
			long id = jdbc.queryForObject("select id from users where login_id = ?", Long.class, loginId);
			if (action.equals("role")) jdbc.update("update users set role = 'ADMIN' where id = ?", id);
			Browser pending = new Browser(rest).open();
			CountDownLatch validated = new CountDownLatch(1);
			CountDownLatch resume = new CountDownLatch(1);
			// This controller audit call occurs after the login service transaction commits, before session save.
			doAnswer(invocation -> {
				validated.countDown();
				if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for account revocation");
				return invocation.callRealMethod();
			}).when(auditLogger).log(eq(id), eq("로그인"), eq("로그인"));
			try (var pool = Executors.newSingleThreadExecutor()) {
				var login = pool.submit(() -> pending.post("/api/auth/login", Map.of("loginId", loginId, "password", "password123")));
				try {
					assertThat(validated.await(10, TimeUnit.SECONDS)).as(action).isTrue();
					var revoked = switch (action) {
						case "active" -> admin.patch("/api/admin/users/" + id + "/active", Map.of("active", false));
						case "password-reset" -> admin.post("/api/admin/users/" + id + "/password-reset", null);
						case "role" -> admin.patch("/api/admin/users/" + id + "/role", Map.of("role", "USER"));
						default -> throw new IllegalStateException(action);
					};
					assertThat(revoked.getStatusCode()).as(action).isEqualTo(HttpStatus.OK);
				} finally {
					resume.countDown();
				}
				login.get(10, TimeUnit.SECONDS);
				assertError(pending.get("/api/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
				assertError(pending.get("/api/admin/users"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
			}
		}
	}

	private static String loginIdOf(Browser b) {
		return b.get("/api/me").getBody().replaceAll(".*\"loginId\":\"([^\"]+)\".*", "$1");
	}
}
