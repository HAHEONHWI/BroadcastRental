package com.dgsw.rental.auth;

import static com.dgsw.rental.Fixtures.assertError;

import com.dgsw.rental.Browser;
import com.dgsw.rental.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
	"app.security.login.account-limit=100", "app.security.login.source-limit=3"
})
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class LoginSourceLimitApiTests {

	@Autowired TestRestTemplate rest;

	@Test
	void forgedForwardingHeadersCannotResetSourceBudget() {
		for (int i = 0; i < 4; i++) {
			String token = new Browser(rest).open().cookie("XSRF-TOKEN");
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.APPLICATION_JSON);
			headers.set(HttpHeaders.COOKIE, "XSRF-TOKEN=" + token);
			headers.set("X-XSRF-TOKEN", token);
			headers.set("X-Forwarded-For", "203.0.113." + (i + 1));
			headers.set("X-Real-IP", "198.51.100." + (i + 1));
			var response = rest.postForEntity("/api/auth/login", new HttpEntity<>(Map.of("loginId", "missing" + i, "password", "wrong-pass"), headers), String.class);
			assertError(response, i < 3 ? HttpStatus.UNAUTHORIZED : HttpStatus.TOO_MANY_REQUESTS, i < 3 ? "LOGIN_FAILED" : "LOGIN_RATE_LIMITED");
		}
	}
}
