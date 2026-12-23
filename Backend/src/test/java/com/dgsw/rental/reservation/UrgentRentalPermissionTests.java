package com.dgsw.rental.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.dgsw.rental.approval.ApprovalService;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.auth.dto.MeResponse;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.common.time.AppTime;
import com.dgsw.rental.reservation.domain.Reservation;
import com.dgsw.rental.reservation.domain.ReservationStatus;
import com.dgsw.rental.reservation.domain.ReservationType;
import com.dgsw.rental.reservation.dto.ReservationRequest;
import com.dgsw.rental.reservation.dto.ReservationRequest.ReservationItemRequest;
import com.dgsw.rental.reservation.dto.ReservationResponse;
import com.dgsw.rental.reservation.repository.ReservationQueryRepository;
import com.dgsw.rental.reservation.repository.ReservationRepository;
import com.dgsw.rental.reservation.service.ReservationService;
import com.dgsw.rental.reservation.service.StockAlert;
import com.dgsw.rental.user.domain.Department;
import com.dgsw.rental.user.domain.User;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

class UrgentRentalPermissionTests {

	private final ReservationRepository reservations = mock(ReservationRepository.class);
	private final ReservationQueryRepository queries = mock(ReservationQueryRepository.class);
	private final ApprovalService approvals = mock(ApprovalService.class);
	private final StockAlert stockAlert = mock(StockAlert.class);
	private final ReservationService service = new ReservationService(reservations, queries, stockAlert, approvals);

	@Test
	void unsetPermissionIsDeniedBeforeInventoryIsTouched() {
		ReservationRequest request = request(ReservationType.URGENT);

		assertThatThrownBy(() -> service.create(7, request)).isInstanceOfSatisfying(ApiException.class,
			error -> assertThat(error.getCode()).isEqualTo(ErrorCode.FORBIDDEN));

		verify(queries, never()).lockEquipments(any());
		verifyNoInteractions(reservations, approvals, stockAlert);
	}

	@Test
	void urgentPermissionIsRecheckedAfterItIsRevoked() {
		ReservationRequest request = request(ReservationType.URGENT);
		prepareInventory(request);
		when(queries.urgentRentalAllowed(7)).thenReturn(true, false);
		assertThat(service.create(7, request).status()).isEqualTo(ReservationStatus.APPROVED);

		assertThatThrownBy(() -> service.create(7, request)).isInstanceOfSatisfying(ApiException.class,
			error -> assertThat(error.getCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(queries, times(2)).urgentRentalAllowed(7);
		verify(reservations).saveAndFlush(any(Reservation.class));
	}

	@Test
	void normalRentalsDoNotRequireUrgentPermission() {
		ReservationRequest request = request(ReservationType.NORMAL);
		prepareInventory(request);

		assertThat(service.create(7, request).status()).isEqualTo(ReservationStatus.REQUESTED);

		verify(queries, never()).urgentRentalAllowed(7);
	}

	@Test
	void administratorWithoutDepartmentIsNotEligibleInTheProfile() {
		User admin = User.initialAdmin("admin", "hash", "관리자");

		assertThat(MeResponse.from(admin).urgentRentalAllowed()).isFalse();
	}

	@Test
	void parentDepartmentPermissionDoesNotGrantAccessToAChild() {
		Department parent = BeanUtils.instantiateClass(Department.class);
		ReflectionTestUtils.setField(parent, "urgentRentalAllowed", true);
		Department child = BeanUtils.instantiateClass(Department.class);
		ReflectionTestUtils.setField(child, "parent", parent);
		User user = User.signup("child", "hash", "사용자", null, child, null);

		assertThat(MeResponse.from(user).urgentRentalAllowed()).isFalse();
	}

	private void prepareInventory(ReservationRequest request) {
		when(queries.lockEquipments(List.of(9L))).thenReturn(Map.of(9L, "AVAILABLE"));
		when(queries.freeUnits(9, AppTime.startOf(request.start()), AppTime.startOf(request.end().plusDays(1)), 1)).thenReturn(List.of(91L));
		when(queries.nextRentalSeq()).thenReturn(1L);
		when(reservations.saveAndFlush(any(Reservation.class))).thenAnswer(call -> {
			Reservation reservation = call.getArgument(0);
			ReflectionTestUtils.setField(reservation, "id", 19L);
			return reservation;
		});
		when(queries.findById(19)).thenReturn(new ReservationResponse(19L, "R-TEST", request.type(),
			request.type() == ReservationType.URGENT ? ReservationStatus.APPROVED : ReservationStatus.REQUESTED,
			request.start(), request.end(), request.purpose(), request.urgentReason(), null, List.of(), List.of(), OffsetDateTime.now()));
	}

	private ReservationRequest request(ReservationType type) {
		var day = type == ReservationType.URGENT ? AppTime.today() : AppTime.today().plusDays(1);
		return new ReservationRequest(type, List.of(new ReservationItemRequest(9L, 1)), day, day, "촬영", "장비 고장", null, null);
	}
}
