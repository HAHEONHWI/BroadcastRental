package com.dgsw.rental;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class SecurityMigrationTests {

	@Container
	static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16-alpine");

	@Test
	void upgradesExistingAccountsAndRentalsWithoutLosingReturnQueue() {
		Flyway.configure().dataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword())
			.locations("classpath:db/migration").target("6").load().migrate();
		JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword()));
		Long userId = jdbc.queryForObject("""
			insert into users (login_id, password_hash, name, role, status, password_temporary)
			values ('legacy', 'existing-hash', '기존 사용자', 'USER', 'ACTIVE', true) returning id
			""", Long.class);
		for (String status : new String[] { "OVERDUE", "RETURN_REQUESTED" }) {
			jdbc.update("""
				insert into reservation (rental_no, user_id, type, start_at, end_at, purpose, status)
				values (?, ?, 'NORMAL', '2026-10-01', '2026-10-02', '기존 대여', ?)
				""", status, userId, status);
		}

		var migrated = Flyway.configure().dataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword())
			.locations("classpath:db/migration").load().migrate();

		assertThat(migrated.migrationsExecuted).isEqualTo(4);
		// 기존 신청서에는 결재선이 없어 지금처럼 관리자가 바로 처리한다
		assertThat(jdbc.queryForObject("select count(*) from approval_step", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select value from app_setting where key = 'notify.reservation-approved'", String.class)).isEqualTo("true");
		assertThat(jdbc.queryForObject("select count(*) from department where urgent_rental_allowed", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select auth_version from users where id = ?", Long.class, userId)).isZero();
		assertThat(jdbc.queryForObject("select password_hash from users where id = ?", String.class, userId)).isEqualTo("existing-hash");
		assertThat(jdbc.queryForObject("select password_temporary from users where id = ?", Boolean.class, userId)).isTrue();
		assertThat(jdbc.queryForList("select status from reservation order by id", String.class)).containsExactly("OVERDUE", "RETURN_REQUESTED");
		assertThat(jdbc.queryForObject("select overdue_notified_at from reservation where status = 'OVERDUE'", OffsetDateTime.class)).isNotNull();
		assertThat(jdbc.queryForObject("select overdue_notified_at from reservation where status = 'RETURN_REQUESTED'", OffsetDateTime.class)).isNull();
	}
}
