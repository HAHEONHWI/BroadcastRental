package com.dgsw.rental.notify;

import com.dgsw.rental.auth.LoginUser;
import com.dgsw.rental.common.audit.AuditLogger;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 알림 종류(notify.*)와 채널(channel.*) on/off. app_setting 에 저장한다 */
@Tag(name = "관리자 - 알림 설정")
@RestController
@RequestMapping("/api/admin/settings/notifications")
@RequiredArgsConstructor
public class NotificationSettingsController {

	private static final Set<String> CHANNELS = Set.of("email", "discord");

	private final NamedParameterJdbcTemplate jdbc;
	private final AuditLogger auditLogger;
	private final NotificationService notificationService;

	/**
	 * kinds, channels 는 키 → 켜짐 여부. discordConfigured, mailConfigured 는 서버에 웹훅 주소·SMTP 서버가 있는지
	 * (없으면 그 채널을 켜도 보내지 않는다).
	 */
	public record NotificationSettings(Map<String, Boolean> kinds, Map<String, Boolean> channels, boolean discordConfigured, boolean mailConfigured) {
	}

	/** 바꿀 키만 보낸다 */
	public record NotificationSettingsRequest(@NotNull Map<String, Boolean> kinds, @NotNull Map<String, Boolean> channels) {
	}

	@Operation(summary = "알림 설정")
	@GetMapping
	public NotificationSettings get() {
		Map<String, Boolean> kinds = new LinkedHashMap<>();
		for (NotifyKind k : NotifyKind.values()) {
			kinds.put(k.key(), value("notify." + k.key()));
		}
		Map<String, Boolean> channels = new LinkedHashMap<>();
		channels.put("email", value("channel.email"));
		channels.put("discord", value("channel.discord"));
		return new NotificationSettings(kinds, channels, notificationService.discordConfigured(), notificationService.mailConfigured());
	}

	@Operation(summary = "알림 설정 저장", description = "보낸 키만 바꾼다. 모르는 키는 400")
	@PutMapping
	@Transactional
	public NotificationSettings put(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser admin, @Valid @RequestBody NotificationSettingsRequest req) {
		Set<String> kindKeys = Arrays.stream(NotifyKind.values()).map(NotifyKind::key).collect(Collectors.toSet());
		if (req.kinds() != null) {
			req.kinds().forEach((k, v) -> save(kindKeys, "notify.", k, v));
		}
		if (req.channels() != null) {
			req.channels().forEach((k, v) -> save(CHANNELS, "channel.", k, v));
		}
		auditLogger.log(admin.id(), "알림", "알림 설정 변경");
		return get();
	}

	private void save(Set<String> allowed, String prefix, String key, Boolean on) {
		if (!allowed.contains(key) || on == null) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "알 수 없는 알림 설정입니다: " + key);
		}
		jdbc.update("INSERT INTO app_setting (key, value) VALUES (:k, :v) ON CONFLICT (key) DO UPDATE SET value = :v",
			Map.of("k", prefix + key, "v", on.toString()));
	}

	private boolean value(String key) {
		return jdbc.queryForList("SELECT value FROM app_setting WHERE key = :k", Map.of("k", key), String.class)
			.stream().findFirst().map(Boolean::parseBoolean).orElse(false);
	}
}
