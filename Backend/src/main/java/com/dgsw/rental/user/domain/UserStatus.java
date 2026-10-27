package com.dgsw.rental.user.domain;

/** 가입하면 PENDING, 관리자가 승인하면 ACTIVE, 거절하면 REJECTED */
public enum UserStatus {
	PENDING, ACTIVE, REJECTED
}
