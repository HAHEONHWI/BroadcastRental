package com.dgsw.rental.notify;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 알림 발송. 종류별 on/off 와 채널은 app_setting(notify.*, channel.*)을 따른다.
 * 채널은 지금 Discord 웹훅만 실제로 보내고(DISCORD_WEBHOOK_URL), 주소가 없으면 로그만 남긴다.
 * 메일 채널은 SMTP 서버가 정해지면 추가한다.
 */
@Slf4j
@Service
public class NotificationService {

	private final NamedParameterJdbcTemplate jdbc;
	private final RestClient restClient;
	private final String discordWebhookUrl;

	public NotificationService(NamedParameterJdbcTemplate jdbc, @Value("${app.notify.discord-webhook-url:}") String discordWebhookUrl) {
		this.jdbc = jdbc;
		this.restClient = RestClient.create();
		this.discordWebhookUrl = discordWebhookUrl;
	}

	/** kind: return-due, overdue, approval-request, out-of-stock, repair-done. 보냈으면 true. 실패해도 예외를 던지지 않는다 */
	public boolean send(NotifyKind kind, String message) {
		if (!enabled("notify." + kind.key())) {
			return false;
		}
		if (!enabled("channel.discord") || discordWebhookUrl.isBlank()) {
			log.info("[알림:{}] {}", kind.key(), message);
			return false;
		}
		try {
			restClient.post().uri(discordWebhookUrl).body(Map.of("content", message)).retrieve().toBodilessEntity();
			return true;
		} catch (RuntimeException e) {
			log.warn("Discord 알림 실패: {}", e.getMessage());
			return false;
		}
	}

	private boolean enabled(String key) {
		return jdbc.queryForList("SELECT value FROM app_setting WHERE key = :key", Map.of("key", key), String.class)
			.stream().findFirst().map(Boolean::parseBoolean).orElse(false);
	}
}
