package com.dgsw.rental.admin;

import static com.dgsw.rental.Fixtures.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import java.util.List;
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
class StatsApiTests {

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void statsAndCsvExport() {
		Fixtures fx = new Fixtures(rest, jdbc);
		Browser admin = fx.admin();

		ResponseEntity<String> stats = admin.get("/api/admin/stats");
		assertThat(stats.getStatusCode()).isEqualTo(HttpStatus.OK);
		// 데모 데이터: 김지훈(방송부 2학년부)의 연체 1건
		assertThat(stats.getBody()).contains("\"topEquipment\":[{", "\"name\":\"방송부 2학년부\"", "\"overdue\":1");

		ResponseEntity<String> csv = admin.get("/api/admin/stats/export");
		assertThat(csv.getHeaders().getContentType().toString()).startsWith("text/csv");
		assertThat(csv.getHeaders().getFirst("Content-Disposition")).contains("attachment");
		assertThat(csv.getBody()).startsWith("﻿신청번호,").contains("R-LOCAL-004", "\"연체\"");

		assertError(fx.newUser().get("/api/admin/stats"), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	@Test
	void csvKeepsUntrustedNamesAsText() {
		Fixtures fx = new Fixtures(rest, jdbc);
		Browser user = fx.newUser();
		long userId = jdbc.queryForObject("select id from users order by id desc limit 1", Long.class);
		long equipmentId = fx.newEquipment(1);
		assertThat(user.post("/api/reservations", Fixtures.rentRequest(equipmentId, 1,
			AppTime.today().plusDays(1), AppTime.today().plusDays(1))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		Browser admin = fx.admin();
		for (String name : List.of("=1+1", "+1", "-1", "@SUM(1)", "\t=1+1", "\r=1+1", "\n=1+1", "  =1+1", "\u00a0=1+1", "\ufeff=1+1", "＝1+1", "＋1", "－1", "＠SUM(1)")) {
			jdbc.update("update users set name = ? where id = ?", name, userId);
			assertThat(admin.get("/api/admin/stats/export").getBody()).as(name)
				.contains("\"'" + name + "\"");
		}
		String ordinary = "김철수, \"방송부\"\n담당";
		jdbc.update("update users set name = ? where id = ?", ordinary, userId);
		assertThat(admin.get("/api/admin/stats/export").getBody())
			.contains("\"김철수, \"\"방송부\"\"\n담당\"");
	}
}
