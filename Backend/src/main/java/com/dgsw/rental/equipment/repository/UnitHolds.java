package com.dgsw.rental.equipment.repository;

/** 유닛이 묶여 있는지 판단하는 SQL 조건. reservation_item 은 i, reservation 은 r 별칭으로 조인해서 쓴다 */
public final class UnitHolds {

	/** 반납 신청은 실물 반납이 아니다. 관리자 확인 전 기한이 지났으면 계속 연체로 본다. */
	public static final String OVERDUE = """
		(r.status = 'OVERDUE' OR (r.status IN ('CHECKED_OUT', 'RETURN_REQUESTED') AND r.end_at <= CURRENT_TIMESTAMP))
		""";

	/**
	 * [:from, :to) 기간에 묶여 있는 항목. 승인 이후의 예약(active)과 승인 대기 신청이 잡아 둔 유닛은 그 기간에 묶여 있고,
	 * 연체된 유닛은 반납될 때까지 기간과 관계없이 묶여 있다.
	 */
	public static final String IN_PERIOD = """
		(((i.active OR r.status = 'REQUESTED')
		  AND tstzrange(i.start_at, i.end_at) && tstzrange(CAST(:from AS timestamptz), CAST(:to AS timestamptz)))
		 OR %s)""".formatted(OVERDUE);

	/** 날짜별 일정에 칠하는 항목 (연체는 반납 예정일 이후 날짜에 칠하지 않는다) */
	public static final String BOOKED = "(i.active OR r.status = 'REQUESTED')";

	private UnitHolds() {
	}
}
