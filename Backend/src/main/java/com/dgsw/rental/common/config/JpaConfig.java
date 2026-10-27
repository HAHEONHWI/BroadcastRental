package com.dgsw.rental.common.config;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
public class JpaConfig {

	/** 감사 필드(createdAt, updatedAt)를 OffsetDateTime으로 채운다 */
	@Bean
	public DateTimeProvider offsetDateTimeProvider() {
		return () -> Optional.of(OffsetDateTime.now());
	}
}
