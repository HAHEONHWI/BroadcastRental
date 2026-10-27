package com.dgsw.rental.reservation.repository;

import com.dgsw.rental.reservation.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
}
