package com.dgsw.rental.common.audit;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 관리 작업을 audit_log 에 남긴다. 호출한 쪽 트랜잭션에 함께 묶여서, 작업이 롤백되면 기록도 남지 않는다.
 * type 은 화면의 분류(대여, 장비, 권한, 공지, 알림 등)
 */
@Component
@RequiredArgsConstructor
public class AuditLogger {

	private final NamedParameterJdbcTemplate jdbc;

	public void log(Long userId, String type, String message) {
		Map<String, Object> params = new HashMap<>();
		params.put("userId", userId);
		params.put("type", type);
		params.put("message", message.length() > 500 ? message.substring(0, 500) : message);
		params.put("ip", clientIp());
		jdbc.update("INSERT INTO audit_log (user_id, type, message, ip) VALUES (:userId, :type, :message, :ip)", params);
	}

	/** nginx 뒤에서는 X-Forwarded-For 의 첫 주소가 실제 클라이언트다 */
	private static String clientIp() {
		if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
			return null;
		}
		HttpServletRequest req = attrs.getRequest();
		String forwarded = req.getHeader("X-Forwarded-For");
		return forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : req.getRemoteAddr();
	}
}
