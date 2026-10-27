package com.dgsw.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class BackendApplicationTests {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	UserRepository users;

	@Autowired
	TestRestTemplate rest;

	@Test
	void flywaySeedsDepartmentsAndCategories() {
		assertThat(jdbc.queryForObject("select count(*) from department where parent_id is null", Integer.class)).isEqualTo(3);
		assertThat(jdbc.queryForObject("select count(*) from department where parent_id is not null", Integer.class)).isEqualTo(4);
		assertThat(jdbc.queryForObject("select count(*) from category", Integer.class)).isEqualTo(8);
	}

	@Test
	void initialAdminIsCreated() {
		assertThat(users.existsByRole(Role.ADMIN)).isTrue();
	}

	@Test
	void overlappingActiveItemsAreRejected() {
		Long userId = users.findAll().getFirst().getId();
		Long unitId = jdbc.queryForObject("""
			with e as (
				insert into equipment (asset_no, category_id, location_id, name)
				values ('EQ-TEST-0001', (select min(id) from category), (select min(id) from location), '테스트 카메라')
				returning id)
			insert into equipment_unit (equipment_id, qr_code) select id, 'QR-TEST-1' from e returning id
			""", Long.class);
		Long r1 = reservation(userId, "R-TEST-1");
		Long r2 = reservation(userId, "R-TEST-2");
		jdbc.update("insert into reservation_item (reservation_id, unit_id, start_at, end_at, active) values (?, ?, '2026-10-06', '2026-10-09', true)", r1, unitId);

		// 겹치지만 비활성(승인 전) 항목은 허용
		jdbc.update("insert into reservation_item (reservation_id, unit_id, start_at, end_at, active) values (?, ?, '2026-10-08', '2026-10-10', false)", r2, unitId);
		// 겹치는 활성 항목은 거부
		assertThatThrownBy(() -> jdbc.update("insert into reservation_item (reservation_id, unit_id, start_at, end_at, active) values (?, ?, '2026-10-08', '2026-10-10', true)", r2, unitId))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("no_overlap");
	}

	@Test
	void protectedApiReturnsProblemJson() {
		var res = rest.getForEntity("/api/reservations/me", String.class);
		assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(res.getBody()).contains("\"code\":\"UNAUTHORIZED\"");
	}

	@Test
	void apiDocsArePublic() {
		assertThat(rest.getForEntity("/api/docs", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private Long reservation(Long userId, String no) {
		return jdbc.queryForObject("""
			insert into reservation (rental_no, user_id, type, start_at, end_at, purpose, status)
			values (?, ?, 'NORMAL', '2026-10-06', '2026-10-10', '테스트', 'REQUESTED') returning id
			""", Long.class, no, userId);
	}
}
