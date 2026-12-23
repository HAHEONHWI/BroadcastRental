package com.dgsw.rental.approval;

import com.dgsw.rental.approval.ApprovalRepository.Box;
import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.reservation.dto.AdminReservationResponse;
import com.dgsw.rental.user.domain.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "전자결재")
@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
public class ApprovalController {

	private final ApprovalService approvalService;

	public record DecisionRequest(@Size(max = 200, message = "의견은 200자 이하로 입력하세요.") String comment) {
	}

	@Operation(summary = "내 부서 기본 결재선", description = "일반대여 신청서에 자동으로 들어가는 결재자. 신청자 본인과 사용 중지된 계정은 빠진다")
	@GetMapping("/line")
	public List<ApproverResponse> myLine(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user) {
		return approvalService.myDefaultLine(user.id());
	}

	@Operation(summary = "결재자 검색", description = "이름·직위·부서로 찾는다. 본인은 빠지고 최대 20명")
	@GetMapping("/approvers")
	public List<ApproverResponse> approvers(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user,
		@RequestParam(defaultValue = "") @Size(max = 30) String q) {
		return approvalService.search(user.id(), q);
	}

	@Operation(summary = "결재함", description = "box: PENDING 지금 결재할 문서(먼저 신청한 순), UPCOMING 앞 단계 결재를 기다리는 문서, DONE 내가 결재한 문서")
	@GetMapping
	public PageResponse<AdminReservationResponse> box(
		@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user,
		@RequestParam(defaultValue = "PENDING") Box box,
		@RequestParam(defaultValue = "0") @Min(0) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		return approvalService.box(user.id(), box, page, size);
	}

	@Operation(summary = "결재할 문서 수")
	@GetMapping("/count")
	public Map<String, Long> count(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user) {
		return Map.of("pending", approvalService.pendingCount(user.id()));
	}

	@Operation(summary = "결재 문서", description = "결재선에 든 사람, 신청자, 관리자만 볼 수 있다. 아니면 404")
	@GetMapping("/{id}")
	public AdminReservationResponse document(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long id) {
		return approvalService.document(user.id(), user.role() == Role.ADMIN, id);
	}

	@Operation(summary = "결재 승인", description = "지금 차례인 결재자만. 마지막 결재자가 승인하면 관리자 최종 승인을 기다린다. 차례가 아니면 409 INVALID_STATE")
	@PostMapping("/{id}/approve")
	public AdminReservationResponse approve(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long id,
		@Valid @RequestBody(required = false) DecisionRequest req) {
		return approvalService.decide(user.id(), id, true, req == null ? null : req.comment());
	}

	@Operation(summary = "결재 반려", description = "지금 차례인 결재자만. 반려 사유가 필요하고 신청서는 바로 반려된다")
	@PostMapping("/{id}/reject")
	public AdminReservationResponse reject(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long id,
		@Valid @RequestBody DecisionRequest req) {
		return approvalService.decide(user.id(), id, false, req.comment());
	}
}
