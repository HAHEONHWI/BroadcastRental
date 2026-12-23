package com.dgsw.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.dgsw.rental.common.config.OpenApiConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** API 타입 생성은 DB 연결 없이 실제 컨트롤러와 DTO로 검증한다. */
class ApiSchemaTests {

	@Configuration
	@EnableWebMvc
	@EnableConfigurationProperties(SpringDocConfigProperties.class)
	@Import({ SpringDocConfiguration.class, SpringDocWebMvcConfiguration.class, OpenApiConfig.class })
	static class DocsConfiguration {
	}

	@Test
	void exportsTheCurrentApiContractWithoutDatabaseConnections() throws Exception {
		try (var context = new AnnotationConfigWebApplicationContext()) {
			context.setServletContext(new MockServletContext());
			TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, "springdoc.api-docs.path=/api/docs");
			context.register(DocsConfiguration.class);
			var scanner = new ClassPathScanningCandidateComponentProvider(false);
			scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
			scanner.addIncludeFilter(new AnnotationTypeFilter(RestControllerAdvice.class));
			Set<Class<?>> dependencies = new LinkedHashSet<>();
			for (var definition : scanner.findCandidateComponents("com.dgsw.rental")) {
				Class<?> controller = Class.forName(definition.getBeanClassName());
				context.register(controller);
				for (var constructor : controller.getDeclaredConstructors()) {
					dependencies.addAll(java.util.List.of(constructor.getParameterTypes()));
				}
			}
			context.addBeanFactoryPostProcessor(factory -> dependencies.forEach(type -> factory.registerSingleton(type.getName(), mock(type))));
			context.refresh();

			var response = MockMvcBuilders.webAppContextSetup(context).build().perform(get("/api/docs")).andReturn().getResponse();

			assertThat(response.getStatus()).isEqualTo(200);
			String schema = response.getContentAsString();
			assertThat(schema).contains("\"/api/admin/departments/{id}/urgent-rental\"", "\"urgentRentalAllowed\"");
			Files.writeString(Path.of("build", "openapi.json"), schema);
		}
	}
}
