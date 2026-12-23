package com.dgsw.rental.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static com.dgsw.rental.Fixtures.rentRequest;

import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.auth.AuthService;
import com.dgsw.rental.auth.dto.SignupRequest;
import com.dgsw.rental.common.time.AppTime;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.ObjectMapper;

/** SMTP 를 설정하면 메일로 알림이 간다. 받은 메일은 Mailpit API 로 확인한다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class MailNotificationTests {

	private static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.31.4")
		.withExposedPorts(1025, 8025)
		.waitingFor(Wait.forHttp("/api/v1/info").forPort(8025));

	static {
		MAILPIT.start();
	}

	@DynamicPropertySource
	static void mail(DynamicPropertyRegistry registry) {
		registry.add("spring.mail.host", MAILPIT::getHost);
		registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
		registry.add("spring.mail.properties.mail.smtp.auth", () -> "false");
		registry.add("spring.mail.properties.mail.smtp.starttls.enable", () -> "false");
	}

	@Autowired
	NotificationService notifications;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AuthService authService;

	@Autowired
	TestRestTemplate rest;

	@Autowired
	ObjectMapper json;

	@BeforeEach
	void clear() throws Exception {
		HttpClient.newHttpClient().send(HttpRequest.newBuilder(api("/api/v1/messages")).DELETE().build(), HttpResponse.BodyHandlers.discarding());
	}

	@Test
	void userNoticeGoesToThatUser() throws Exception {
		long userId = jdbc.queryForObject("select id from users where login_id = '2419'", Long.class);

		assertThat(notifications.mailConfigured()).isTrue();
		assertThat(notifications.sendTo(NotifyKind.OVERDUE, userId, "[연체] 김지훈(2419)님의 R-TEST 대여가 반납 기한을 넘겼습니다.")).isTrue();

		String inbox = inbox();
		assertThat(inbox).contains("\"total\":1", "2419@dgsw.hs.kr", "[DGSW 방송실 장비대여] 연체");
	}

	@Test
	void adminNoticeGoesToEveryActiveAdmin() throws Exception {
		jdbc.update("update users set email = 'admin@dgsw.hs.kr' where login_id = 'admin'");

		assertThat(notifications.send(NotifyKind.APPROVAL_REQUEST, "[승인 요청] R-TEST 대여 신청이 들어왔습니다.")).isTrue();
		assertThat(inbox()).contains("admin@dgsw.hs.kr", "승인 요청");

		// 가입 신청도 관리자에게 알린다
		clear();
		long teacher = jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		authService.signup(new SignupRequest("mail" + System.nanoTime() % 100000, "password123", "메일가입", null, teacher, null));
		assertThat(inbox()).contains("admin@dgsw.hs.kr", "가입 승인 요청");

		// 알림 종류를 끄면 보내지 않는다
		jdbc.update("update app_setting set value = 'false' where key = 'notify.approval-request'");
		try {
			assertThat(notifications.send(NotifyKind.APPROVAL_REQUEST, "[승인 요청] 꺼짐")).isFalse();
		} finally {
			jdbc.update("update app_setting set value = 'true' where key = 'notify.approval-request'");
		}
	}

	@Test
	void approvingARentalDeliversTheBorrowersApprovalEmail() throws Exception {
		Fixtures fx = new Fixtures(rest, jdbc);
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		user.patch("/api/me", Map.of("email", "approved-borrower@example.test"));
		long equipment = fx.newEquipment(1);
		long id = json.readTree(user.post("/api/reservations", rentRequest(equipment, 1,
			AppTime.today().plusDays(1), AppTime.today().plusDays(2))).getBody()).get("id").asLong();
		clear();

		assertThat(admin.patch("/api/admin/reservations/" + id + "/approve").getBody()).contains("\"status\":\"APPROVED\"");

		assertThat(inbox()).contains("\"total\":1", "approved-borrower@example.test", "대여 승인");
		admin.patch("/api/admin/reservations/" + id + "/approve");
		assertThat(inbox()).contains("\"total\":1");
	}

	private static String inbox() throws Exception {
		return HttpClient.newHttpClient().send(HttpRequest.newBuilder(api("/api/v1/messages")).build(), HttpResponse.BodyHandlers.ofString()).body();
	}

	private static URI api(String path) {
		return URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
	}
}
