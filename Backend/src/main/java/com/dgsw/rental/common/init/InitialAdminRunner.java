package com.dgsw.rental.common.init;

import com.dgsw.rental.user.domain.Role;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입에는 관리자 승인이 필요하므로 첫 관리자는 가입으로 만들 수 없다.
 * ADMIN 계정이 하나도 없으면 환경 변수 ADMIN_LOGIN_ID / ADMIN_PASSWORD 로 하나 만든다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InitialAdminRunner implements ApplicationRunner {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	@Value("${app.initial-admin.login-id:}")
	private String loginId;

	@Value("${app.initial-admin.password:}")
	private String password;

	@Value("${app.initial-admin.name:관리자}")
	private String name;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (userRepository.existsByRole(Role.ADMIN)) {
			return;
		}
		if (loginId.isBlank() || password.isBlank()) {
			log.warn("관리자 계정이 없습니다. ADMIN_LOGIN_ID, ADMIN_PASSWORD 환경 변수를 설정하고 다시 시작하세요.");
			return;
		}
		userRepository.save(User.initialAdmin(loginId, passwordEncoder.encode(password), name));
		log.info("초기 관리자 계정을 만들었습니다: {}", loginId);
	}
}
