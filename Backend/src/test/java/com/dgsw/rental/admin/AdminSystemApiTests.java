package com.dgsw.rental.admin;

import static com.dgsw.rental.Fixtures.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 사용자 권한·활성, 부서, 공지, 감사 로그, 알림 설정 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class AdminSystemApiTests {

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
	void roleChangeEndsTheUsersSession() {
		Browser user = fx.newUser();
		long id = myId(user);

		assertThat(admin.patch("/api/admin/users/" + id + "/role", Map.of("role", "ADMIN")).getBody()).contains("\"role\":\"ADMIN\"");
		assertError(user.get("/api/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

		long adminId = jdbc.queryForObject("select id from users where login_id = 'admin'", Long.class);
		assertError(admin.patch("/api/admin/users/" + adminId + "/role", Map.of("role", "USER")), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(jdbc.queryForList("select message from audit_log where type = '권한'", String.class)).anyMatch(m -> m.contains("권한 변경: 관리자"));
	}

	@Test
	void deactivatedUserIsLoggedOutAndCannotLogin() {
		Browser user = fx.newUser();
		long id = myId(user);
		String loginId = jdbc.queryForObject("select login_id from users where id = ?", String.class, id);

		assertThat(admin.patch("/api/admin/users/" + id + "/active", Map.of("active", false)).getBody()).contains("\"active\":false");
		assertError(user.get("/api/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		assertError(new Browser(rest).open().post("/api/auth/login", Map.of("loginId", loginId, "password", "password123")), HttpStatus.FORBIDDEN, "USER_INACTIVE");

		admin.patch("/api/admin/users/" + id + "/active", Map.of("active", true));
		assertThat(admin.get("/api/admin/users?status=ACTIVE&q=" + loginId).getBody()).contains("\"loginId\":\"" + loginId + "\"", "\"totalElements\":1");
	}

	@Test
	void departmentsCanBeEditedWithinTwoLevels() {
		String name = "동아리" + System.nanoTime() % 100000;
		assertThat(admin.post("/api/admin/departments", Map.of("name", name)).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long parent = jdbc.queryForObject("select id from department where name = ?", Long.class, name);
		assertError(admin.post("/api/admin/departments", Map.of("name", name)), HttpStatus.CONFLICT, "DUPLICATE");

		assertThat(admin.post("/api/admin/departments", Map.of("name", "1학년부", "parentId", parent)).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long child = jdbc.queryForObject("select id from department where parent_id = ?", Long.class, parent);
		assertError(admin.post("/api/admin/departments", Map.of("name", "세 번째", "parentId", child)), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(admin.delete("/api/admin/departments/" + parent), HttpStatus.CONFLICT, "IN_USE");
		assertThat(new Browser(rest).get("/api/departments").getBody()).contains(name);

		admin.put("/api/admin/departments/" + child, Map.of("name", "1학년"));
		JsonNode tree = json.readTree(admin.get("/api/admin/departments").getBody());
		assertThat(tree.toString()).contains("\"name\":\"1학년\"", "\"userCount\"");

		assertThat(admin.delete("/api/admin/departments/" + child).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(admin.delete("/api/admin/departments/" + parent).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		long teacher = jdbc.queryForObject("select id from department where name = '교사' and parent_id is null", Long.class);
		fx.newUser();
		assertError(admin.delete("/api/admin/departments/" + teacher), HttpStatus.CONFLICT, "IN_USE");
	}

	@Test
	void noticesCanBeWritten() {
		String title = "공지 테스트 " + System.nanoTime();
		assertThat(admin.post("/api/admin/notices", Map.of("tag", "안내", "title", title, "body", "내용")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long id = jdbc.queryForObject("select id from notice where title = ?", Long.class, title);
		assertThat(new Browser(rest).get("/api/notices?size=1").getBody()).contains(title);

		admin.put("/api/admin/notices/" + id, Map.of("tag", "점검", "title", title + " (수정)", "body", "바뀐 내용"));
		assertThat(jdbc.queryForObject("select tag from notice where id = ?", String.class, id)).isEqualTo("점검");
		assertError(admin.post("/api/admin/notices", Map.of("tag", "잡담", "title", "x", "body", "x")), HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		assertThat(admin.delete("/api/admin/notices/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertError(admin.delete("/api/admin/notices/" + id), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void auditLogsAndNotificationSettings() {
		assertThat(admin.get("/api/admin/audit-logs?type=로그인&size=5").getBody()).contains("\"type\":\"로그인\"", "\"userName\":\"관리자\"");

		JsonNode settings = json.readTree(admin.get("/api/admin/settings/notifications").getBody());
		assertThat(settings.get("kinds").get("overdue").asBoolean()).isTrue();
		assertThat(settings.get("discordConfigured").asBoolean()).isFalse();

		JsonNode saved = json.readTree(admin.put("/api/admin/settings/notifications",
			Map.of("kinds", Map.of("out-of-stock", true), "channels", Map.of("email", false), "discordConfigured", false)).getBody());
		assertThat(saved.get("kinds").get("out-of-stock").asBoolean()).isTrue();
		assertThat(saved.get("channels").get("email").asBoolean()).isFalse();
		assertError(admin.put("/api/admin/settings/notifications", Map.of("kinds", Map.of("nope", true), "channels", Map.of(), "discordConfigured", false)),
			HttpStatus.BAD_REQUEST, "INVALID_INPUT");

		admin.put("/api/admin/settings/notifications", Map.of("kinds", Map.of("out-of-stock", false), "channels", Map.of("email", true), "discordConfigured", false));
	}

	private long myId(Browser user) {
		return json.readTree(user.get("/api/me").getBody()).get("id").asLong();
	}
}
