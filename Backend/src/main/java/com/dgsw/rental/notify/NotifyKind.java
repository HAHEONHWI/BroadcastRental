package com.dgsw.rental.notify;

/** 알림 종류. key 는 app_setting 의 notify.<key> */
public enum NotifyKind {
	RETURN_DUE("return-due"),
	OVERDUE("overdue"),
	APPROVAL_REQUEST("approval-request"),
	RESERVATION_APPROVED("reservation-approved"),
	OUT_OF_STOCK("out-of-stock"),
	REPAIR_DONE("repair-done");

	private final String key;

	NotifyKind(String key) {
		this.key = key;
	}

	public String key() {
		return key;
	}
}
