package com.dgsw.rental.auth;

import com.dgsw.rental.user.domain.Role;
import java.io.Serializable;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** 세션(SecurityContext)에 저장하는 로그인 정보. JDBC 세션에 직렬화되므로 최소한만 담는다 */
public record LoginUser(Long id, String loginId, Role role) implements Serializable {

	public List<GrantedAuthority> authorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
	}
}
