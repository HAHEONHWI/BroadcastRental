package com.dgsw.rental.user.domain;

import com.dgsw.rental.common.entity.BaseTimeEntity;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 30)
	private String loginId;

	@Column(nullable = false, length = 100)
	private String passwordHash;

	@Column(nullable = false, length = 30)
	private String name;

	@Column(length = 100)
	private String email;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "department_id")
	private Department department;

	@Column(length = 50)
	private String position;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Role role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private UserStatus status;

	@Column(nullable = false)
	private boolean active;

	private OffsetDateTime lastLoginAt;

	/** 관리자가 초기화한 임시 비밀번호로 쓰는 중이면 true. 본인이 바꾸면 false */
	@Column(nullable = false)
	private boolean passwordTemporary;

	@Column(nullable = false)
	private long authVersion;

	/** 서버 시작 시 만드는 첫 관리자. 승인 절차 없이 바로 ACTIVE */
	public static User initialAdmin(String loginId, String passwordHash, String name) {
		User u = new User();
		u.loginId = loginId;
		u.passwordHash = passwordHash;
		u.name = name;
		u.role = Role.ADMIN;
		u.status = UserStatus.ACTIVE;
		u.active = true;
		return u;
	}

	/** 회원가입. 관리자가 승인하기 전까지 PENDING 이라 로그인할 수 없다 */
	public static User signup(String loginId, String passwordHash, String name, String email, Department department, String position) {
		User u = new User();
		u.loginId = loginId;
		u.passwordHash = passwordHash;
		u.name = name;
		u.email = email;
		u.department = department;
		u.position = position;
		u.role = Role.USER;
		u.status = UserStatus.PENDING;
		u.active = true;
		return u;
	}

	/** 승인 대기 계정을 승인한다. 잘못 거절한 계정도 다시 승인할 수 있다 */
	public void approve() {
		if (status == UserStatus.ACTIVE) {
			throw new ApiException(ErrorCode.INVALID_STATE, "이미 승인된 계정입니다.");
		}
		status = UserStatus.ACTIVE;
	}

	public void reject() {
		if (status != UserStatus.PENDING) {
			throw new ApiException(ErrorCode.INVALID_STATE, "승인 대기 중인 계정만 거절할 수 있습니다.");
		}
		status = UserStatus.REJECTED;
	}

	public void changeRole(Role role) {
		this.role = role;
		authVersion++;
	}

	public void changeActive(boolean active) {
		this.active = active;
		authVersion++;
	}

	/** 본인이 비밀번호를 바꾼다. 임시 비밀번호 표시도 지운다 */
	public void changePassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.passwordTemporary = false;
		authVersion++;
	}

	/** 관리자가 임시 비밀번호로 초기화한다. 로그인하면 본인이 바꾸도록 안내한다 */
	public void resetPassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.passwordTemporary = true;
		authVersion++;
	}

	public void changeEmail(String email) {
		this.email = email;
	}

	public void recordLogin(OffsetDateTime at) {
		this.lastLoginAt = at;
	}
}
