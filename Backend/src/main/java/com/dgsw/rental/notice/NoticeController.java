package com.dgsw.rental.notice;

import com.dgsw.rental.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 공지 조회. 작성·수정은 3단계 관리자 기능에서 만든다 */
@Tag(name = "공지")
@RestController
@RequiredArgsConstructor
public class NoticeController {

	private final NamedParameterJdbcTemplate jdbc;

	@Operation(summary = "공지 목록", description = "최신순")
	@GetMapping("/api/notices")
	public PageResponse<NoticeResponse> list(
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		List<NoticeResponse> content = jdbc.query("""
			SELECT id, tag, title, body, created_at FROM notice
			ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset
			""", Map.of("size", size, "offset", (long) page * size),
			(rs, i) -> new NoticeResponse(rs.getLong("id"), rs.getString("tag"), rs.getString("title"), rs.getString("body"),
				rs.getObject("created_at", OffsetDateTime.class)));
		long total = jdbc.queryForObject("SELECT count(*) FROM notice", Map.of(), Long.class);
		return PageResponse.of(new PageImpl<>(content, PageRequest.of(page, size), total), n -> n);
	}
}
