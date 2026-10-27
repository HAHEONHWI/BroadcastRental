package com.dgsw.rental.common.time;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/** 날짜(하루) 단위 계산은 모두 학교 시간대로 한다. DB와 API의 시각은 UTC 기준 OffsetDateTime */
public final class AppTime {

	public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	private AppTime() {
	}

	public static LocalDate today() {
		return LocalDate.now(ZONE);
	}

	/** 그 날짜의 0시 (학교 시간대) */
	public static OffsetDateTime startOf(LocalDate date) {
		return date.atStartOfDay(ZONE).toOffsetDateTime();
	}
}
