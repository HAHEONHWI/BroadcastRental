package com.dgsw.rental.auth;

import com.dgsw.rental.user.domain.Role;
import java.io.Serializable;
import java.security.Principal;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * 세션(SecurityContext)에 저장하는 로그인 정보. JDBC 세션에 직렬화되므로 최소한만 담는다.
 * getName() 이 아이디라서 Spring Session 이 세션을 아이디로 찾을 수 있다 (권한 변경 시 세션 종료에 쓴다).
 */
public record LoginUser(Long id, String loginId, Role role) implements Serializable, Principal {

	@Override
	public String getName() {
		return loginId;
	}

	public List<GrantedAuthority> authorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
	}
}
