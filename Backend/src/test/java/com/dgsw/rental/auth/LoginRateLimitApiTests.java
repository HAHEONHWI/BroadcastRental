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

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
	"app.security.login.account-limit=3", "app.security.login.source-limit=1000"
})
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class LoginRateLimitApiTests {

	@Autowired TestRestTemplate rest;
	@Autowired JdbcTemplate jdbc;

	@Test
	void loginBudgetSurvivesFreshCookiesAndTrimming() {
		Fixtures fx = new Fixtures(rest, jdbc);
		Browser user = fx.newUser();
		String loginId = jdbc.queryForObject("select login_id from users order by id desc limit 1", String.class);
		assertThat(user.get("/api/me").getStatusCode()).isEqualTo(HttpStatus.OK);
		for (int i = 0; i < 2; i++) {
			assertError(new Browser(rest).open().post("/api/auth/login", Map.of("loginId", " " + loginId + " ", "password", "wrong-pass")), HttpStatus.UNAUTHORIZED, "LOGIN_FAILED");
		}
		ResponseEntity<String> limited = new Browser(rest).open().post("/api/auth/login", Map.of("loginId", loginId, "password", "password123"));
		assertError(limited, HttpStatus.TOO_MANY_REQUESTS, "LOGIN_RATE_LIMITED");
		assertThat(limited.getHeaders().getFirst("Retry-After")).isNotBlank();
		assertThat(user.get("/api/me").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(fx.newUser().get("/api/me").getStatusCode()).isEqualTo(HttpStatus.OK);
	}
}
