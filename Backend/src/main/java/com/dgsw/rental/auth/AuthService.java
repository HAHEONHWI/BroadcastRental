package com.dgsw.rental.auth;

import com.dgsw.rental.auth.dto.LoginRequest;
import com.dgsw.rental.auth.dto.MeResponse;
import com.dgsw.rental.auth.dto.MeUpdateRequest;
import com.dgsw.rental.auth.dto.PasswordChangeRequest;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.auth.dto.SignupRequest;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.notify.NotificationService;
import com.dgsw.rental.notify.NotifyKind;
import com.dgsw.rental.user.domain.Department;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.repository.DepartmentRepository;
import com.dgsw.rental.user.repository.UserRepository;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;
	private final PasswordEncoder passwordEncoder;
	private final NotificationService notificationService;
	private final AuditLogger auditLogger;
	private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;

	@Transactional
	public void signup(SignupRequest req) {
		String loginId = req.loginId().trim();
		if (userRepository.existsByLoginId(loginId)) {
			throw new ApiException(ErrorCode.DUPLICATE, "이미 사용 중인 아이디입니다.");
		}
		Department department = departmentRepository.findById(req.departmentId())
			.orElseThrow(() -> new ApiException(ErrorCode.INVALID_INPUT, "부서를 다시 선택하세요."));
		if (!department.getChildren().isEmpty()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "하위 부서를 선택하세요.");
		}
		String position = blankToNull(req.position());
		if (department.getParent() != null && position == null) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "세부 직위를 입력하세요.");
		}
		userRepository.save(User.signup(loginId, passwordEncoder.encode(req.password()), req.name().trim(),
			blankToNull(req.email()), department, position));
		notificationService.send(NotifyKind.APPROVAL_REQUEST,
			"[가입 승인 요청] %s(%s, %s)님이 가입을 신청했습니다. 시스템 관리 → 가입 승인에서 처리해 주세요.".formatted(req.name().trim(), loginId, department.fullName()));
	}

	/** 비밀번호가 맞은 뒤에만 계정 상태를 알려준다 (아이디만으로 가입 여부를 알아낼 수 없게) */
	@Transactional
	public LoginUser login(LoginRequest req) {
		User user = userRepository.findLockedByLoginId(req.loginId().trim())
			.filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
			.orElseThrow(() -> new ApiException(ErrorCode.LOGIN_FAILED));
		switch (user.getStatus()) {
			case PENDING -> throw new ApiException(ErrorCode.USER_PENDING);
			case REJECTED -> throw new ApiException(ErrorCode.USER_REJECTED);
			case ACTIVE -> {
			}
		}
		if (!user.isActive()) {
			throw new ApiException(ErrorCode.USER_INACTIVE);
		}
		user.recordLogin(OffsetDateTime.now());
		return new LoginUser(user.getId(), user.getLoginId(), user.getRole(), user.getAuthVersion());
	}

	/** 현재 비밀번호를 확인하고 바꾼다. 다른 기기에서 로그인한 세션은 끊고, 지금 세션은 그대로 둔다 */
	@Transactional
	public LoginUser changePassword(long userId, PasswordChangeRequest req, String currentSessionId) {
		User user = find(userId);
		if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
			throw new ApiException(ErrorCode.WRONG_PASSWORD);
		}
		user.changePassword(passwordEncoder.encode(req.newPassword()));
		sessionRepository.findByPrincipalName(user.getLoginId()).keySet().stream()
			.filter(id -> !id.equals(currentSessionId))
			.forEach(sessionRepository::deleteById);
		auditLogger.log(userId, "권한", "%s(%s) 비밀번호 변경".formatted(user.getName(), user.getLoginId()));
		return new LoginUser(user.getId(), user.getLoginId(), user.getRole(), user.getAuthVersion());
	}

	@Transactional
	public MeResponse updateMe(long userId, MeUpdateRequest req) {
		User user = find(userId);
		user.changeEmail(blankToNull(req.email()));
		return MeResponse.from(user);
	}

	public MeResponse me(Long userId) {
		return userRepository.findById(userId).map(MeResponse::from)
			.orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
	}

	private User find(long userId) {
		return userRepository.findLockedById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
