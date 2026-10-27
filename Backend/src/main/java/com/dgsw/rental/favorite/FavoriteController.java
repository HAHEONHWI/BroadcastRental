package com.dgsw.rental.favorite;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.equipment.repository.EquipmentQueryRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 관심 장비. 추가·해제는 여러 번 불러도 결과가 같다 */
@Tag(name = "관심 장비")
@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoriteController {

	private final NamedParameterJdbcTemplate jdbc;
	private final EquipmentQueryRepository equipmentQueryRepository;

	@Operation(summary = "관심 장비 ID 목록", description = "최근에 추가한 순서")
	@GetMapping
	public List<Long> list(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user) {
		return jdbc.queryForList("SELECT equipment_id FROM favorite WHERE user_id = :userId ORDER BY created_at DESC",
			Map.of("userId", user.id()), Long.class);
	}

	@Operation(summary = "관심 장비 추가")
	@PutMapping("/{equipmentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void add(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long equipmentId) {
		if (!equipmentQueryRepository.exists(equipmentId)) {
			throw new ApiException(ErrorCode.NOT_FOUND, "장비를 찾을 수 없습니다.");
		}
		jdbc.update("INSERT INTO favorite (user_id, equipment_id) VALUES (:userId, :equipmentId) ON CONFLICT DO NOTHING",
			Map.of("userId", user.id(), "equipmentId", equipmentId));
	}

	@Operation(summary = "관심 장비 해제")
	@DeleteMapping("/{equipmentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void remove(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser user, @PathVariable long equipmentId) {
		jdbc.update("DELETE FROM favorite WHERE user_id = :userId AND equipment_id = :equipmentId",
			Map.of("userId", user.id(), "equipmentId", equipmentId));
	}
}
