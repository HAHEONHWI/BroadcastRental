package com.dgsw.rental.user.service;

import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.domain.UserStatus;
import com.dgsw.rental.user.dto.AdminUserResponse;
import com.dgsw.rental.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminUserService {

	private final UserRepository userRepository;
	private final AuditLogger auditLogger;
	private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;

	/** 먼저 가입한 순서. 승인 대기 목록은 먼저 신청한 사람부터 처리한다. q 는 이름·아이디 검색 */
	public PageResponse<AdminUserResponse> list(UserStatus status, String q, int page, int size) {
		PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt", "id"));
		Page<User> users = q == null || q.isBlank()
			? (status == null ? userRepository.findAll(pageable) : userRepository.findByStatus(status, pageable))
			: userRepository.search(status, q.trim(), pageable);
		return PageResponse.of(users, AdminUserResponse::from);
	}

	/** 자기 자신은 바꿀 수 없고, 활성 관리자가 한 명은 남아야 한다. 바꾸면 그 사용자의 세션을 끊어 다시 로그인하게 한다 */
	@Transactional
	public AdminUserResponse changeRole(long adminId, long id, Role role) {
		User user = find(id);
		requireNotSelf(adminId, id);
		if (user.getRole() == Role.ADMIN && role == Role.USER) {
			requireAnotherAdmin();
		}
		user.changeRole(role);
		endSessions(user.getLoginId());
		auditLogger.log(adminId, "권한", "%s(%s) 권한 변경: %s".formatted(user.getName(), user.getLoginId(), role == Role.ADMIN ? "관리자" : "유저"));
		return AdminUserResponse.from(user);
	}

	@Transactional
	public AdminUserResponse changeActive(long adminId, long id, boolean active) {
		User user = find(id);
		requireNotSelf(adminId, id);
		if (!active && user.getRole() == Role.ADMIN) {
			requireAnotherAdmin();
		}
		user.changeActive(active);
		if (!active) {
			endSessions(user.getLoginId());
		}
		auditLogger.log(adminId, "권한", "%s(%s) 계정 %s".formatted(user.getName(), user.getLoginId(), active ? "활성화" : "비활성화"));
		return AdminUserResponse.from(user);
	}

	private void requireNotSelf(long adminId, long id) {
		if (adminId == id) {
			throw new ApiException(ErrorCode.INVALID_STATE, "내 계정의 권한과 활성 상태는 바꿀 수 없습니다.");
		}
	}

	private void requireAnotherAdmin() {
		if (userRepository.countByRoleAndActiveTrueAndStatus(Role.ADMIN, UserStatus.ACTIVE) <= 1) {
			throw new ApiException(ErrorCode.INVALID_STATE, "관리자가 한 명은 남아 있어야 합니다.");
		}
	}

	private void endSessions(String loginId) {
		sessionRepository.findByPrincipalName(loginId).keySet().forEach(sessionRepository::deleteById);
	}

	@Transactional
	public AdminUserResponse approve(long adminId, Long id) {
		User user = find(id);
		user.approve();
		auditLogger.log(adminId, "권한", "%s(%s) 가입 승인".formatted(user.getName(), user.getLoginId()));
		return AdminUserResponse.from(user);
	}

	@Transactional
	public AdminUserResponse reject(long adminId, Long id) {
		User user = find(id);
		user.reject();
		auditLogger.log(adminId, "권한", "%s(%s) 가입 거절".formatted(user.getName(), user.getLoginId()));
		return AdminUserResponse.from(user);
	}

	private User find(Long id) {
		return userRepository.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
	}
}
