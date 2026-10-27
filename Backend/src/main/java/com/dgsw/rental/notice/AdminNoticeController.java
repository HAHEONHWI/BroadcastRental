package com.dgsw.rental.notice;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 - 공지")
@RestController
@RequestMapping("/api/admin/notices")
@RequiredArgsConstructor
@Transactional
public class AdminNoticeController {

	private final NamedParameterJdbcTemplate jdbc;
	private final AuditLogger auditLogger;

	public record NoticeRequest(
		@NotBlank @Pattern(regexp = "공지|안내|점검", message = "분류는 공지, 안내, 점검 중 하나입니다.") String tag,
		@NotBlank(message = "제목을 입력하세요.") @Size(max = 200, message = "제목은 200자 이하로 입력하세요.") String title,
		@NotBlank(message = "내용을 입력하세요.") @Size(max = 5000, message = "내용은 5000자 이하로 입력하세요.") String body
	) {
	}

	@Operation(summary = "공지 작성")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public void create(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody NoticeRequest req) {
		jdbc.update("INSERT INTO notice (tag, title, body, author_id) VALUES (:tag, :title, :body, :author)",
			Map.of("tag", req.tag(), "title", req.title().trim(), "body", req.body().trim(), "author", admin.id()));
		auditLogger.log(admin.id(), "공지", "공지 작성: " + req.title().trim());
	}

	@Operation(summary = "공지 수정")
	@PutMapping("/{id}")
	public void update(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id, @Valid @RequestBody NoticeRequest req) {
		int n = jdbc.update("UPDATE notice SET tag = :tag, title = :title, body = :body, updated_at = now() WHERE id = :id",
			Map.of("tag", req.tag(), "title", req.title().trim(), "body", req.body().trim(), "id", id));
		if (n == 0) {
			throw new ApiException(ErrorCode.NOT_FOUND, "공지를 찾을 수 없습니다.");
		}
		auditLogger.log(admin.id(), "공지", "공지 수정: " + req.title().trim());
	}

	@Operation(summary = "공지 삭제")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		List<String> title = jdbc.queryForList("DELETE FROM notice WHERE id = :id RETURNING title", Map.of("id", id), String.class);
		if (title.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "공지를 찾을 수 없습니다.");
		}
		auditLogger.log(admin.id(), "공지", "공지 삭제: " + title.getFirst());
	}
}
