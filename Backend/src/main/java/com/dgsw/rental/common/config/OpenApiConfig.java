package com.dgsw.rental.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	/** 프론트는 /api/docs 명세로 TS 타입을 생성한다 (npm run gen:api) */
	@Bean
	public OpenAPI openApi() {
		return new OpenAPI().info(new Info().title("DGSW 방송실 장비대여 API").version("v1"));
	}
}
