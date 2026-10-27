package com.dgsw.rental.reservation.domain;

/** 대여 구분별 기간 규칙. 날짜는 학교 시간대 기준이고 오늘을 0으로 센다 */
public record RentalPolicy(int firstStartOffset, int lastStartOffset, int maxDays) {

	/** 일반대여: 내일부터 60일 안에 시작, 최대 14일 */
	public static final RentalPolicy NORMAL = new RentalPolicy(1, 60, 14);
	/** 긴급대여: 오늘이나 내일 시작, 최대 3일 */
	public static final RentalPolicy URGENT = new RentalPolicy(0, 1, 3);

	public static RentalPolicy of(ReservationType type) {
		return type == ReservationType.URGENT ? URGENT : NORMAL;
	}
}
