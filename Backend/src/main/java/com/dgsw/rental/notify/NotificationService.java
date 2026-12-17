package com.dgsw.rental.notify;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;

/**
 * 알림 발송. 종류별 on/off 와 채널은 app_setting(notify.*, channel.*)을 따른다.
 * 채널
 * - Discord: 웹훅(DISCORD_WEBHOOK_URL)으로 방송실 채널에 올린다
 * - 메일: SMTP(SMTP_HOST)로 받는 사람에게 보낸다. 신청자 대상 알림은 그 사람에게, 관리자 대상 알림은 활성 관리자 모두에게
 * 설정이 없는 채널은 건너뛰고, 아무 채널로도 못 보내면 로그만 남긴다. 발송 실패는 예외를 던지지 않는다.
 */
@Slf4j
@Service
public class NotificationService {

	public record ReservationApproved(long userId, String message) {
	}

	private final NamedParameterJdbcTemplate jdbc;
	private final RestClient restClient;
	private final ObjectProvider<JavaMailSender> mailSender;
	private final String discordWebhookUrl;
	private final String mailFrom;

	public NotificationService(NamedParameterJdbcTemplate jdbc, ObjectProvider<JavaMailSender> mailSender,
		@Value("${app.notify.discord-webhook-url:}") String discordWebhookUrl, @Value("${app.notify.mail-from:no-reply@dgsw.hs.kr}") String mailFrom) {
		this.jdbc = jdbc;
		this.restClient = RestClient.create();
		this.mailSender = mailSender;
		this.discordWebhookUrl = discordWebhookUrl;
		this.mailFrom = mailFrom;
	}

	/** 관리자 대상 알림 (승인 요청, 재고 소진, 수리 완료). 보냈으면 true */
	public boolean send(NotifyKind kind, String message) {
		return deliver(kind, message, () -> jdbc.queryForList(
			"SELECT email FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' AND active AND email IS NOT NULL", Map.of(), String.class));
	}

	/** 사용자 대상 알림 (반납 예정, 연체, 반납 독촉). 메일은 그 사람에게 간다. 보냈으면 true */
	public boolean sendTo(NotifyKind kind, long userId, String message) {
		return deliver(kind, message, () -> jdbc.queryForList(
			"SELECT email FROM users WHERE id = :id AND email IS NOT NULL", Map.of("id", userId), String.class));
	}

	/** 승인이 DB에 확정된 뒤에만 신청자에게 알린다. */
	@TransactionalEventListener
	public void reservationApproved(ReservationApproved event) {
		sendTo(NotifyKind.RESERVATION_APPROVED, event.userId(), event.message());
	}

	public boolean discordConfigured() {
		return !discordWebhookUrl.isBlank();
	}

	public boolean mailConfigured() {
		return mailSender.getIfAvailable() != null;
	}

	private boolean deliver(NotifyKind kind, String message, Supplier<List<String>> recipients) {
		if (!enabled("notify." + kind.key())) {
			return false;
		}
		boolean sent = false;
		if (enabled("channel.discord") && discordConfigured()) {
			sent |= sendDiscord(message);
		}
		JavaMailSender sender = mailSender.getIfAvailable();
		if (enabled("channel.email") && sender != null) {
			List<String> to = recipients.get();
			if (!to.isEmpty()) {
				sent |= sendMail(sender, to, message);
			}
		}
		if (!sent) {
			log.info("[알림:{}] {}", kind.key(), message);
		}
		return sent;
	}

	private boolean sendDiscord(String message) {
		try {
			restClient.post().uri(discordWebhookUrl).body(Map.of("content", message)).retrieve().toBodilessEntity();
			return true;
		} catch (RuntimeException e) {
			log.warn("Discord 알림 실패: {}", e.getMessage());
			return false;
		}
	}

	/** 받는 사람끼리 주소가 보이지 않도록 숨은 참조로 보낸다. 제목은 메시지 앞의 [분류] */
	private boolean sendMail(JavaMailSender sender, List<String> to, String message) {
		try {
			SimpleMailMessage mail = new SimpleMailMessage();
			mail.setFrom(mailFrom);
			mail.setTo(mailFrom);
			mail.setBcc(to.toArray(String[]::new));
			int end = message.indexOf(']');
			mail.setSubject("[DGSW 방송실 장비대여] " + (message.startsWith("[") && end > 0 ? message.substring(1, end) : "알림"));
			mail.setText(message + "\n\n이 메일은 발신 전용입니다. 문의는 방송실로 해 주세요.");
			sender.send(mail);
			return true;
		} catch (RuntimeException e) {
			log.warn("메일 알림 실패: {}", e.getMessage());
			return false;
		}
	}

	private boolean enabled(String key) {
		return jdbc.queryForList("SELECT value FROM app_setting WHERE key = :key", Map.of("key", key), String.class)
			.stream().findFirst().map(Boolean::parseBoolean).orElse(false);
	}
}
