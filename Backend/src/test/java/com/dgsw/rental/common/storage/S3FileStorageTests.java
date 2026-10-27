package com.dgsw.rental.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * S3 호환 서버(SeaweedFS)에 저장·읽기·삭제를 해 본다. AWS S3, MinIO 도 같은 S3 API 라 같은 코드로 동작한다.
 * (MinIO 공식 이미지는 Docker Hub 배포가 끊겨 테스트에는 SeaweedFS 를 쓴다)
 */
class S3FileStorageTests {

	private static final GenericContainer<?> S3 = new GenericContainer<>("chrislusf/seaweedfs:4.48")
		.withCommand("server", "-dir=/data", "-s3", "-s3.port=8333", "-volume.max=5")
		.withEnv("AWS_ACCESS_KEY_ID", "test-key")
		.withEnv("AWS_SECRET_ACCESS_KEY", "test-secret")
		.withExposedPorts(8333)
		.waitingFor(Wait.forHttp("/").forPort(8333).forStatusCodeMatching(code -> code < 500));

	private static S3Client client;

	@BeforeAll
	static void start() {
		S3.start();
		client = S3Client.builder()
			.httpClientBuilder(UrlConnectionHttpClient.builder())
			.endpointOverride(URI.create("http://" + S3.getHost() + ":" + S3.getMappedPort(8333)))
			.forcePathStyle(true)
			.region(Region.AP_NORTHEAST_2)
			.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test-key", "test-secret")))
			.build();
	}

	@AfterAll
	static void stop() {
		if (client != null) {
			client.close();
		}
		S3.stop();
	}

	@Test
	void createsBucketAndStoresFiles() throws Exception {
		S3FileStorage storage = new S3FileStorage(client, "rental-test");
		byte[] content = "사진 대신 글자".getBytes(StandardCharsets.UTF_8);

		String name = storage.save("equipment", "png", new ByteArrayInputStream(content), content.length, "image/png");
		assertThat(name).startsWith("equipment/").endsWith(".png");

		Resource loaded = storage.load(name).orElseThrow();
		assertThat(loaded.getContentAsByteArray()).isEqualTo(content);
		assertThat(loaded.getFilename()).endsWith(".png");

		storage.delete(name);
		assertThat(storage.load(name)).isEmpty();
		// 버킷이 이미 있으면 그대로 쓴다
		assertThat(new S3FileStorage(client, "rental-test").load("equipment/none.png")).isEmpty();
	}
}
