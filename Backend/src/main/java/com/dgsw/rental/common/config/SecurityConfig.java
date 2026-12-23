package com.dgsw.rental.common.config;

import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.user.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	/** 로그인 없이 읽을 수 있는 GET API (홈, 장비 조회, 회원가입 화면) */
	private static final String[] PUBLIC_GET = {
		"/api/departments", "/api/notices/**", "/api/home/**", "/api/categories", "/api/locations", "/api/equipments/**",
	};

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http, UserRepository users) throws Exception {
		http
			// 세션 쿠키 인증이므로 CSRF 토큰을 XSRF-TOKEN 쿠키로 내려주고, 프론트는 X-XSRF-TOKEN 헤더로 돌려보낸다
			.csrf(csrf -> csrf.spa())
			.addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
			.addFilterBefore(new CurrentSessionFilter(users), AuthorizationFilter.class)
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/docs/**", "/api/swagger-ui/**", "/swagger-ui/**", "/actuator/health").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login", "/api/auth/logout").permitAll()
				.requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
				.requestMatchers("/api/admin/**").hasRole("ADMIN")
				.anyRequest().authenticated())
			.exceptionHandling(e -> e
				.authenticationEntryPoint((req, res, ex) -> writeProblem(res, ErrorCode.UNAUTHORIZED))
				.accessDeniedHandler((req, res, ex) -> writeProblem(res, ErrorCode.FORBIDDEN)))
			// API 서버라 로그인 후 원래 페이지로 돌려보낼 일이 없다. 끄지 않으면 비로그인 요청마다 세션이 생긴다
			.requestCache(cache -> cache.requestCache(new NullRequestCache()))
			// 로그인·로그아웃은 AuthController가 직접 세션에 SecurityContext를 저장·삭제한다
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable);
		return http.build();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	private static void writeProblem(HttpServletResponse res, ErrorCode code) throws IOException {
		res.setStatus(code.getStatus().value());
		res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		res.setCharacterEncoding(StandardCharsets.UTF_8.name());
		res.getWriter().write("{\"status\":%d,\"code\":\"%s\",\"detail\":\"%s\"}".formatted(code.getStatus().value(), code.name(), code.getMessage()));
	}

	/** 요청마다 CSRF 토큰을 꺼내서 XSRF-TOKEN 쿠키가 항상 발급되게 한다 */
	static final class CsrfCookieFilter extends OncePerRequestFilter {
		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
			CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
			if (token != null) {
				token.getToken();
			}
			chain.doFilter(request, response);
		}
	}

	static final class CurrentSessionFilter extends OncePerRequestFilter {
		private final UserRepository users;

		CurrentSessionFilter(UserRepository users) {
			this.users = users;
		}

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			if (auth != null && auth.getPrincipal() instanceof LoginUser user
				&& users.findById(user.id()).filter(user::matches).isEmpty()) {
				new SecurityContextLogoutHandler().logout(request, response, auth);
			}
			chain.doFilter(request, response);
		}
	}
}
