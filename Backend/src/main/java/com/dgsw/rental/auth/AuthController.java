package com.dgsw.rental.auth;

import com.dgsw.rental.auth.dto.LoginRequest;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.auth.dto.MeResponse;
import com.dgsw.rental.auth.dto.MeUpdateRequest;
import com.dgsw.rental.auth.dto.PasswordChangeRequest;
import com.dgsw.rental.auth.dto.SignupRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;
	private final AuditLogger auditLogger;
	private final LoginRateLimiter loginRateLimiter;
	private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	@Operation(summary = "회원가입", description = "PENDING 으로 만든다. 관리자가 승인해야 로그인할 수 있다")
	@PostMapping("/auth/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public void signup(@Valid @RequestBody SignupRequest req) {
		authService.signup(req);
	}

	@Operation(summary = "로그인", description = "세션 쿠키를 발급한다. 실패 code: LOGIN_FAILED, USER_PENDING, USER_REJECTED, USER_INACTIVE")
	@PostMapping("/auth/login")
	public MeResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest request, HttpServletResponse response) {
		loginRateLimiter.check(req.loginId(), request.getRemoteAddr());
		LoginUser user = authService.login(req);
		auditLogger.log(user.id(), "로그인", "로그인");
		// 세션 고정 공격 방지: 로그인 전부터 있던 세션이면 ID를 새로 바꾼다
		if (request.getSession(false) != null) {
			request.changeSessionId();
		}
		saveUser(user, request, response);
		return authService.me(user.id());
	}

	@Operation(summary = "로그아웃", description = "세션을 지운다. 이미 만료된 세션이어도 204")
	@PostMapping("/auth/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest request, HttpServletResponse response) {
		new SecurityContextLogoutHandler().logout(request, response, contextHolder.getContext().getAuthentication());
	}

	@Operation(summary = "내 정보")
	@GetMapping("/me")
	public MeResponse me(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user) {
		return authService.me(user.id());
	}

	@Operation(summary = "내 정보 수정", description = "이메일만 바꿀 수 있다. 비우면 알림 메일을 받지 않는다")
	@PatchMapping("/me")
	public MeResponse updateMe(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @Valid @RequestBody MeUpdateRequest req) {
		return authService.updateMe(user.id(), req);
	}

	@Operation(summary = "비밀번호 변경", description = "현재 비밀번호가 틀리면 400 WRONG_PASSWORD. 다른 기기의 로그인은 끊긴다")
	@PutMapping("/me/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void changePassword(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @Valid @RequestBody PasswordChangeRequest req,
		HttpServletRequest request, HttpServletResponse response) {
		LoginUser refreshed = authService.changePassword(user.id(), req, request.getSession().getId());
		request.changeSessionId();
		saveUser(refreshed, request, response);
	}

	private void saveUser(LoginUser user, HttpServletRequest request, HttpServletResponse response) {
		SecurityContext context = contextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
		contextHolder.setContext(context);
		securityContextRepository.saveContext(context, request, response);
	}
}
