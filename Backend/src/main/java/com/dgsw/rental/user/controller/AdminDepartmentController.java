package com.dgsw.rental.user.controller;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 부서 편집. 부서는 두 단계(부서 → 학년부)까지만 둔다 */
@Tag(name = "관리자 - 부서")
@RestController
@RequestMapping("/api/admin/departments")
@RequiredArgsConstructor
@Transactional
public class AdminDepartmentController {

	private final NamedParameterJdbcTemplate jdbc;
	private final AuditLogger auditLogger;

	/** 소속 인원(활성 계정) 포함 부서 트리 */
	public record AdminDepartmentResponse(Long id, String name, int sortOrder, long userCount, List<AdminDepartmentResponse> children) {
	}

	public record DepartmentRequest(
		@NotBlank(message = "부서 이름을 입력하세요.") @Size(max = 50, message = "부서 이름은 50자 이하로 입력하세요.") String name,
		/** 하위 부서로 만들 때 상위 부서 (최상위 부서만 가능) */
		Long parentId
	) {
	}

	public record RenameRequest(@NotBlank(message = "부서 이름을 입력하세요.") @Size(max = 50) String name) {
	}

	@Operation(summary = "부서 트리 (소속 인원 포함)")
	@GetMapping
	@Transactional(readOnly = true)
	public List<AdminDepartmentResponse> tree() {
		record Row(long id, Long parentId, String name, int sortOrder, long users) {
		}
		List<Row> rows = jdbc.query("""
			SELECT d.id, d.parent_id, d.name, d.sort_order,
			       (SELECT count(*) FROM users u WHERE u.department_id = d.id AND u.status = 'ACTIVE') AS users
			FROM department d ORDER BY d.sort_order, d.id
			""", Map.of(), (rs, i) -> new Row(rs.getLong("id"), (Long) rs.getObject("parent_id"), rs.getString("name"), rs.getInt("sort_order"), rs.getLong("users")));
		Map<Long, List<AdminDepartmentResponse>> children = new HashMap<>();
		for (Row r : rows) {
			if (r.parentId() != null) {
				children.computeIfAbsent(r.parentId(), k -> new ArrayList<>()).add(new AdminDepartmentResponse(r.id(), r.name(), r.sortOrder(), r.users(), List.of()));
			}
		}
		Map<Long, AdminDepartmentResponse> top = new LinkedHashMap<>();
		for (Row r : rows) {
			if (r.parentId() == null) {
				List<AdminDepartmentResponse> kids = children.getOrDefault(r.id(), List.of());
				long total = r.users() + kids.stream().mapToLong(AdminDepartmentResponse::userCount).sum();
				top.put(r.id(), new AdminDepartmentResponse(r.id(), r.name(), r.sortOrder(), total, kids));
			}
		}
		return List.copyOf(top.values());
	}

	@Operation(summary = "부서 추가", description = "parentId 를 주면 그 아래 하위 부서. 같은 이름이면 409 DUPLICATE")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public void add(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody DepartmentRequest req) {
		String name = req.name().trim();
		if (req.parentId() != null) {
			List<Long> grand = jdbc.queryForList("SELECT coalesce(parent_id, 0) FROM department WHERE id = :id", Map.of("id", req.parentId()), Long.class);
			if (grand.isEmpty()) {
				throw new ApiException(ErrorCode.NOT_FOUND, "상위 부서를 찾을 수 없습니다.");
			}
			if (grand.getFirst() != 0) {
				throw new ApiException(ErrorCode.INVALID_INPUT, "부서는 두 단계까지만 만들 수 있습니다.");
			}
		}
		Map<String, Object> p = new HashMap<>();
		p.put("parent", req.parentId());
		p.put("name", name);
		boolean dup = Boolean.TRUE.equals(jdbc.queryForObject(
			"SELECT EXISTS (SELECT 1 FROM department WHERE name = :name AND parent_id IS NOT DISTINCT FROM CAST(:parent AS bigint))", p, Boolean.class));
		if (dup) {
			throw new ApiException(ErrorCode.DUPLICATE, "같은 이름의 부서가 있습니다.");
		}
		jdbc.update("""
			INSERT INTO department (parent_id, name, sort_order)
			VALUES (:parent, :name, (SELECT coalesce(max(sort_order), 0) + 1 FROM department WHERE parent_id IS NOT DISTINCT FROM CAST(:parent AS bigint)))
			""", p);
		auditLogger.log(admin.id(), "부서", "부서 추가: " + name);
	}

	@Operation(summary = "부서 이름 변경")
	@PutMapping("/{id}")
	public void rename(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id, @Valid @RequestBody RenameRequest req) {
		List<String> old = jdbc.queryForList("SELECT name FROM department WHERE id = :id", Map.of("id", id), String.class);
		if (old.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "부서를 찾을 수 없습니다.");
		}
		jdbc.update("UPDATE department SET name = :name, updated_at = now() WHERE id = :id", Map.of("name", req.name().trim(), "id", id));
		auditLogger.log(admin.id(), "부서", "부서 이름 변경: %s → %s".formatted(old.getFirst(), req.name().trim()));
	}

	@Operation(summary = "부서 삭제", description = "하위 부서나 소속 사용자가 있으면 409 IN_USE")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id) {
		if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM department WHERE parent_id = :id)", Map.of("id", id), Boolean.class))) {
			throw new ApiException(ErrorCode.IN_USE, "하위 부서를 먼저 삭제하세요.");
		}
		if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM users WHERE department_id = :id)", Map.of("id", id), Boolean.class))) {
			throw new ApiException(ErrorCode.IN_USE, "소속 사용자가 있어 삭제할 수 없습니다.");
		}
		List<String> name = jdbc.queryForList("DELETE FROM department WHERE id = :id RETURNING name", Map.of("id", id), String.class);
		if (name.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "부서를 찾을 수 없습니다.");
		}
		auditLogger.log(admin.id(), "부서", "부서 삭제: " + name.getFirst());
	}
}
