package com.dgsw.rental.admin;

import static com.dgsw.rental.Fixtures.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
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
}
