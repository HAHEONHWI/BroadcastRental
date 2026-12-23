package com.dgsw.rental.user.controller;

import com.dgsw.rental.approval.ApprovalRepository;
import com.dgsw.rental.approval.ApprovalService;
import com.dgsw.rental.approval.ApproverResponse;
import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
	private final ApprovalRepository approvalRepository;

	/** 소속 인원(활성 계정)과 기본 결재선 포함 부서 트리 */
	public record AdminDepartmentResponse(Long id, String name, int sortOrder, long userCount, boolean urgentRentalAllowed,
		List<ApproverResponse> approvers, List<AdminDepartmentResponse> children) {
	}

	public record DepartmentRequest(
		@NotBlank(message = "부서 이름을 입력하세요.") @Size(max = 50, message = "부서 이름은 50자 이하로 입력하세요.") String name,
		/** 하위 부서로 만들 때 상위 부서 (최상위 부서만 가능) */
		Long parentId
	) {
	}

	public record RenameRequest(@NotBlank(message = "부서 이름을 입력하세요.") @Size(max = 50) String name) {
	}

	public record UrgentRentalRequest(@NotNull Boolean allowed) {
	}

	/** 결재 순서대로. 비우면 결재선 없이 관리자가 바로 승인한다 */
	public record ApproversRequest(
		@NotNull(message = "결재자를 선택하세요.")
		@Size(max = ApprovalService.MAX_DEPARTMENT_APPROVERS, message = "결재자는 " + ApprovalService.MAX_DEPARTMENT_APPROVERS + "명까지 지정할 수 있습니다.")
		List<@NotNull Long> userIds
	) {
	}

	@Operation(summary = "부서 트리 (소속 인원 포함)")
	@GetMapping
	@Transactional(readOnly = true)
	public List<AdminDepartmentResponse> tree() {
		record Row(long id, Long parentId, String name, int sortOrder, long users, boolean urgentRentalAllowed) {
		}
		List<Row> rows = jdbc.query("""
			SELECT d.id, d.parent_id, d.name, d.sort_order, d.urgent_rental_allowed,
			       (SELECT count(*) FROM users u WHERE u.department_id = d.id AND u.status = 'ACTIVE') AS users
			FROM department d ORDER BY d.sort_order, d.id
			""", Map.of(), (rs, i) -> new Row(rs.getLong("id"), (Long) rs.getObject("parent_id"), rs.getString("name"), rs.getInt("sort_order"), rs.getLong("users"), rs.getBoolean("urgent_rental_allowed")));
		Map<Long, List<ApproverResponse>> lines = approvalRepository.departmentLines();
		Map<Long, List<AdminDepartmentResponse>> children = new HashMap<>();
		for (Row r : rows) {
			if (r.parentId() != null) {
				children.computeIfAbsent(r.parentId(), k -> new ArrayList<>()).add(new AdminDepartmentResponse(r.id(), r.name(), r.sortOrder(), r.users(),
					r.urgentRentalAllowed(), lines.getOrDefault(r.id(), List.of()), List.of()));
			}
		}
		Map<Long, AdminDepartmentResponse> top = new LinkedHashMap<>();
		for (Row r : rows) {
			if (r.parentId() == null) {
				List<AdminDepartmentResponse> kids = children.getOrDefault(r.id(), List.of());
				long total = r.users() + kids.stream().mapToLong(AdminDepartmentResponse::userCount).sum();
				top.put(r.id(), new AdminDepartmentResponse(r.id(), r.name(), r.sortOrder(), total, r.urgentRentalAllowed(), lines.getOrDefault(r.id(), List.of()), kids));
			}
		}
		return List.copyOf(top.values());
	}

	@Operation(summary = "부서 긴급대여 허용 설정", description = "기본은 불가. 해당 부서에 직접 소속된 사용자에게만 적용되며 하위 부서는 별도로 설정한다")
	@PutMapping("/{id}/urgent-rental")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void setUrgentRental(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@Valid @RequestBody UrgentRentalRequest req) {
		List<String> names = jdbc.queryForList("""
			UPDATE department SET urgent_rental_allowed = :allowed, updated_at = now() WHERE id = :id RETURNING name
			""", Map.of("id", id, "allowed", req.allowed()), String.class);
		if (names.isEmpty()) {
			throw new ApiException(ErrorCode.NOT_FOUND, "부서를 찾을 수 없습니다.");
		}
		auditLogger.log(admin.id(), "부서", "%s 긴급대여 %s".formatted(names.getFirst(), req.allowed() ? "허용" : "불가"));
	}

	@Operation(summary = "부서 기본 결재선 설정", description = "해당 부서에 직접 소속된 사용자의 일반대여 신청서에 이 순서대로 결재자가 들어간다. 이미 올라간 신청서는 바뀌지 않는다")
	@PutMapping("/{id}/approvers")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void setApprovers(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @PathVariable long id,
		@Valid @RequestBody ApproversRequest req) {
		List<Long> userIds = req.userIds();
		if (new HashSet<>(userIds).size() != userIds.size()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "같은 결재자가 두 번 들어 있습니다.");
		}
		if (!approvalRepository.lockDepartment(id)) {
			throw new ApiException(ErrorCode.NOT_FOUND, "부서를 찾을 수 없습니다.");
		}
		if (approvalRepository.activeUserIds(userIds).size() != userIds.size()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "결재할 수 없는 사용자가 있습니다.");
		}
		approvalRepository.replaceDepartmentLine(id, userIds);
		String name = jdbc.queryForObject("SELECT name FROM department WHERE id = :id", Map.of("id", id), String.class);
		String line = approvalRepository.departmentLine(id).stream().map(ApproverResponse::name).collect(Collectors.joining(" → "));
		auditLogger.log(admin.id(), "부서", "%s 결재선: %s".formatted(name, line.isEmpty() ? "없음" : line));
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
