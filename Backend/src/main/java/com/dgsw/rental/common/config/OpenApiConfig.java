package com.dgsw.rental.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	/** 프론트는 /api/docs 명세로 TS 타입을 생성한다 (npm run gen:api) */
	@Bean
	public OpenAPI openApi() {
		return new OpenAPI().info(new Info().title("DGSW 방송실 장비대여 API").version("v1"));
	}

	/**
	 * 응답 DTO는 null 이어도 필드를 항상 내려주므로 요청 DTO(*Request)가 아닌 스키마는 모든 필드를 required 로 표시한다.
	 * 그래야 생성된 TS 타입이 전부 선택 필드(?)가 되지 않는다. null 일 수 있는 필드는 @Schema(nullable = true) 로 표시한다.
	 * 요청 DTO의 필수 여부는 @NotNull, @NotBlank 같은 검증 어노테이션으로 정해진다.
	 */
	@Bean
	public OpenApiCustomizer responseFieldsRequired() {
		return openApi -> {
			Map<String, Schema> schemas = openApi.getComponents().getSchemas();
			if (schemas == null) {
				return;
			}
			schemas.forEach((name, schema) -> {
				if (!name.endsWith("Request") && schema.getProperties() != null) {
					schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
				}
			});
		};
	}
}
