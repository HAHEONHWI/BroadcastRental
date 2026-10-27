package com.dgsw.rental.common.audit;

import com.dgsw.rental.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 - 감사 로그")
@RestController
@RequiredArgsConstructor
public class AuditLogController {

	private final NamedParameterJdbcTemplate jdbc;

	/** userName 이 없으면 시스템 작업(스케줄러 등) */
	public record AuditLogResponse(Long id, OffsetDateTime at, @Schema(nullable = true) String userName, @Schema(nullable = true) String loginId,
		String type, String message, @Schema(nullable = true) String ip) {
	}

	@Operation(summary = "감사 로그", description = "최신순. type 으로 분류(로그인, 대여, 장비, 권한, 부서, 공지, 알림)를 거른다")
	@GetMapping("/api/admin/audit-logs")
	public PageResponse<AuditLogResponse> list(
		@RequestParam(required = false) String type,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "50") @Min(1) @Max(200) int size
	) {
		MapSqlParameterSource p = new MapSqlParameterSource().addValue("size", size).addValue("offset", (long) page * size);
		String where = "";
		if (type != null && !type.isBlank()) {
			where = "WHERE a.type = :type";
			p.addValue("type", type);
		}
		List<AuditLogResponse> rows = jdbc.query("""
			SELECT a.id, a.created_at, u.name, u.login_id, a.type, a.message, a.ip
			FROM audit_log a LEFT JOIN users u ON u.id = a.user_id %s
			ORDER BY a.created_at DESC, a.id DESC LIMIT :size OFFSET :offset
			""".formatted(where), p,
			(rs, i) -> new AuditLogResponse(rs.getLong("id"), rs.getObject("created_at", OffsetDateTime.class), rs.getString("name"),
				rs.getString("login_id"), rs.getString("type"), rs.getString("message"), rs.getString("ip")));
		long total = jdbc.queryForObject("SELECT count(*) FROM audit_log a " + where, p, Long.class);
		return PageResponse.of(new PageImpl<>(rows, PageRequest.of(page, size), total), r -> r);
	}
}
