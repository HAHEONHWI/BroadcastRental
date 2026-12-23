package com.dgsw.rental.reservation;

import static com.dgsw.rental.Fixtures.assertError;
import static com.dgsw.rental.Fixtures.rentRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.dgsw.rental.Browser;
import com.dgsw.rental.Fixtures;
import com.dgsw.rental.TestcontainersConfiguration;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.reservation.scheduler.RentalScheduler;
import java.time.LocalDate;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class AdminReservationApiTests {

	@Autowired
	TestRestTemplate rest;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ObjectMapper json;

	@Autowired
	RentalScheduler scheduler;

	private Fixtures fx;
	private final LocalDate today = AppTime.today();

	@BeforeEach
	void setUp() {
		fx = new Fixtures(rest, jdbc);
	}

	@Test
	void fullLifecycleFromRequestToReturn() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(1);
		long id = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(2))).getBody()).get("id").asLong();

		JsonNode approved = json.readTree(admin.patch("/api/admin/reservations/" + id + "/approve").getBody());
		assertThat(approved.get("status").asString()).isEqualTo("APPROVED");
		assertThat(approved.get("userName").asString()).startsWith("테스트");
		assertThat(approved.get("departmentName").asString()).isEqualTo("교사");
		assertThat(activeItems(id)).isEqualTo(1);

		assertThat(admin.patch("/api/admin/reservations/" + id + "/checkout").getBody()).contains("\"status\":\"CHECKED_OUT\"");
		assertThat(user.post("/api/reservations/" + id + "/return-request", null).getBody()).contains("\"status\":\"RETURN_REQUESTED\"");
		assertThat(admin.patch("/api/admin/reservations/" + id + "/return").getBody()).contains("\"status\":\"RETURNED\"");
		assertThat(activeItems(id)).isZero();

		String rentalNo = approved.get("rentalNo").asString();
		assertThat(jdbc.queryForList("select message from audit_log where message like ?", String.class, rentalNo + "%"))
			.contains(rentalNo + " 승인", rentalNo + " 출고", rentalNo + " 반납 처리");
		assertThat(jdbc.queryForObject("select handled_by is not null from reservation where id = ?", Boolean.class, id)).isTrue();
	}

	@Test
	void rejectAndCancelAndInvalidTransitions() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(2);
		long a = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(1))).getBody()).get("id").asLong();
		long b = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(1))).getBody()).get("id").asLong();

		assertError(admin.patch("/api/admin/reservations/" + a + "/checkout"), HttpStatus.CONFLICT, "INVALID_STATE");
		assertThat(admin.patch("/api/admin/reservations/" + a + "/reject").getBody()).contains("\"status\":\"REJECTED\"");
		assertError(admin.patch("/api/admin/reservations/" + a + "/approve"), HttpStatus.CONFLICT, "INVALID_STATE");

		admin.patch("/api/admin/reservations/" + b + "/approve");
		assertThat(admin.patch("/api/admin/reservations/" + b + "/cancel").getBody()).contains("\"status\":\"CANCELED\"");
		assertThat(activeItems(b)).isZero();

		assertError(admin.patch("/api/admin/reservations/" + b + "/explode"), HttpStatus.BAD_REQUEST, "INVALID_INPUT");
		assertError(admin.patch("/api/admin/reservations/999999/approve"), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertError(user.patch("/api/admin/reservations/" + b + "/approve"), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	@Test
	void approvingOverlappingUnitIsRejectedByDatabase() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(1);
		long first = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(3))).getBody()).get("id").asLong();
		admin.patch("/api/admin/reservations/" + first + "/approve");

		// 직접 넣은(화면으로는 만들 수 없는) 겹치는 승인 대기 신청
		long userId = jdbc.queryForObject("select user_id from reservation where id = ?", Long.class, first);
		long second = jdbc.queryForObject("""
			insert into reservation (rental_no, user_id, type, start_at, end_at, purpose, status)
			select 'R-OVL-' || ?, ?, 'NORMAL', start_at, end_at, '겹침', 'REQUESTED' from reservation where id = ? returning id
			""", Long.class, first, userId, first);
		jdbc.update("insert into reservation_item (reservation_id, unit_id, start_at, end_at, active) select ?, unit_id, start_at, end_at, false from reservation_item where reservation_id = ?", second, first);

		assertError(admin.patch("/api/admin/reservations/" + second + "/approve"), HttpStatus.CONFLICT, "RESERVATION_CONFLICT");
		assertThat(jdbc.queryForObject("select status from reservation where id = ?", String.class, second)).isEqualTo("REQUESTED");
	}

	@Test
	void schedulerMarksOverdueAndAdminCanRemind() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(1);
		long id = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(1))).getBody()).get("id").asLong();
		admin.patch("/api/admin/reservations/" + id + "/approve");
		admin.patch("/api/admin/reservations/" + id + "/checkout");
		assertError(admin.post("/api/admin/reservations/" + id + "/remind", null), HttpStatus.CONFLICT, "INVALID_STATE");

		jdbc.update("update reservation set start_at = now() - interval '3 day', end_at = now() - interval '1 hour' where id = ?", id);
		assertThat(scheduler.markOverdue()).isGreaterThanOrEqualTo(1);
		assertThat(jdbc.queryForObject("select status from reservation where id = ?", String.class, id)).isEqualTo("OVERDUE");

		assertThat(admin.post("/api/admin/reservations/" + id + "/remind", null).getBody()).isEqualTo("{\"sent\":false}");
		assertThat(admin.get("/api/admin/reservations?status=OVERDUE&size=200").getBody()).contains("\"id\":" + id + ",");
		assertThat(json.readTree(admin.get("/api/admin/reservations/summary").getBody()).get("overdue").asLong()).isGreaterThanOrEqualTo(1);
	}

	private int activeItems(long reservationId) {
		return jdbc.queryForObject("select count(*) from reservation_item where reservation_id = ? and active", Integer.class, reservationId);
	}

	@Test
	void overdueReturnRequestHoldsStockAndRemainsTrackedUntilConfirmed() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(1);
		long id = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(2))).getBody()).get("id").asLong();
		admin.patch("/api/admin/reservations/" + id + "/approve");
		admin.patch("/api/admin/reservations/" + id + "/checkout");
		jdbc.update("update reservation set start_at = now() - interval '2 days', end_at = now() - interval '1 hour' where id = ?", id);
		jdbc.update("update reservation_item set start_at = now() - interval '2 days', end_at = now() - interval '1 hour' where reservation_id = ?", id);
		scheduler.markOverdue();
		long before = json.readTree(admin.get("/api/admin/reservations/summary").getBody()).get("overdue").asLong();

		assertThat(user.post("/api/reservations/" + id + "/return-request", null).getBody()).contains("\"status\":\"RETURN_REQUESTED\"");
		assertThat(json.readTree(user.get("/api/equipments/" + eq).getBody()).get("avail").asInt()).isZero();
		assertError(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(1))), HttpStatus.CONFLICT, "RESERVATION_CONFLICT");
		assertThat(json.readTree(admin.get("/api/admin/reservations/summary").getBody()).get("overdue").asLong()).isEqualTo(before);
		assertThat(admin.get("/api/admin/reservations?status=OVERDUE&size=200").getBody()).contains("\"id\":" + id + ",");
		assertThat(admin.post("/api/admin/reservations/" + id + "/remind", null).getStatusCode()).isEqualTo(HttpStatus.OK);
		scheduler.markOverdue();
		assertThat(jdbc.queryForObject("select status from reservation where id = ?", String.class, id)).isEqualTo("RETURN_REQUESTED");

		assertThat(admin.patch("/api/admin/reservations/" + id + "/return").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(json.readTree(user.get("/api/equipments/" + eq).getBody()).get("avail").asInt()).isEqualTo(1);
		assertThat(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(1))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	@Test
	void pendingReturnCrossingDeadlineKeepsQueueAndNotifiesOverdueOnce() {
		Browser user = fx.newUser();
		Browser admin = fx.admin();
		long eq = fx.newEquipment(1);
		long id = json.readTree(user.post("/api/reservations", rentRequest(eq, 1, today.plusDays(1), today.plusDays(2))).getBody()).get("id").asLong();
		admin.patch("/api/admin/reservations/" + id + "/approve");
		admin.patch("/api/admin/reservations/" + id + "/checkout");
		user.post("/api/reservations/" + id + "/return-request", null);
		jdbc.update("update reservation set start_at = now() - interval '2 days', end_at = now() - interval '1 hour' where id = ?", id);
		jdbc.update("update reservation_item set start_at = now() - interval '2 days', end_at = now() - interval '1 hour' where reservation_id = ?", id);

		assertThat(json.readTree(user.get("/api/equipments/" + eq).getBody()).get("avail").asInt()).isZero();
		scheduler.markOverdue();
		assertThat(jdbc.queryForObject("select status from reservation where id = ?", String.class, id)).isEqualTo("RETURN_REQUESTED");
		assertThat(jdbc.queryForObject("select count(*) from audit_log where message = (select rental_no || ' 연체 전환' from reservation where id = ?)", Long.class, id)).isEqualTo(1);
		scheduler.markOverdue();
		assertThat(jdbc.queryForObject("select count(*) from audit_log where message = (select rental_no || ' 연체 전환' from reservation where id = ?)", Long.class, id)).isEqualTo(1);
		admin.patch("/api/admin/reservations/" + id + "/return");
	}
}
