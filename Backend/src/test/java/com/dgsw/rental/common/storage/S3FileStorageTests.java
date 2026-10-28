package com.dgsw.rental.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * S3 호환 서버(SeaweedFS)에 저장·읽기·삭제를 해 본다. AWS S3, MinIO 도 같은 S3 API 라 같은 코드로 동작한다.
 * (MinIO 공식 이미지는 Docker Hub 배포가 끊겨 테스트에는 SeaweedFS 를 쓴다)
 */
class S3FileStorageTests {

	private static final GenericContainer<?> S3 = new GenericContainer<>("chrislusf/seaweedfs:4.48")
		.withCommand("server", "-dir=/data", "-s3", "-s3.port=8333", "-volume.max=20")
		.withEnv("AWS_ACCESS_KEY_ID", "test-key")
		.withEnv("AWS_SECRET_ACCESS_KEY", "test-secret")
		.withExposedPorts(8333)
		.waitingFor(Wait.forHttp("/").forPort(8333).forStatusCodeMatching(code -> code < 500));

	// SeaweedFS 는 버킷마다 저장 볼륨을 따로 잡아서, 준비 확인도 테스트와 같은 버킷에 한다
	private static final String BUCKET = "rental-test";

	private static S3Client client;

	@BeforeAll
	static void start() throws InterruptedException {
		S3.start();
		// 운영과 같은 설정으로 만든 클라이언트를 쓴다
		String endpoint = "http://" + S3.getHost() + ":" + S3.getMappedPort(8333);
		client = S3FileStorage.buildClient(new StorageProperties.S3(endpoint, "ap-northeast-2", BUCKET, "test-key", "test-secret"));
		waitUntilWritable();
	}

	/** S3 포트가 먼저 열리고 저장 볼륨은 조금 늦게 붙어서, 바로 쓰면 500 이 난다. 실제로 써질 때까지 기다린다. */
	private static void waitUntilWritable() throws InterruptedException {
		client.createBucket(b -> b.bucket(BUCKET));
		long deadline = System.currentTimeMillis() + 60_000;
		while (true) {
			try {
				client.putObject(b -> b.bucket(BUCKET).key("probe"), RequestBody.fromString("ok"));
				return;
			}
			catch (S3Exception e) {
				if (System.currentTimeMillis() > deadline) {
					throw e;
				}
				Thread.sleep(500);
			}
		}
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
		S3FileStorage storage = new S3FileStorage(client, BUCKET);
		byte[] content = "사진 대신 글자".getBytes(StandardCharsets.UTF_8);

		String name = storage.save("equipment", "png", new ByteArrayInputStream(content), content.length, "image/png");
		assertThat(name).startsWith("equipment/").endsWith(".png");

		Resource loaded = storage.load(name).orElseThrow();
		assertThat(loaded.getContentAsByteArray()).isEqualTo(content);
		assertThat(loaded.getFilename()).endsWith(".png");

		storage.delete(name);
		assertThat(storage.load(name)).isEmpty();
		// 버킷이 이미 있으면 그대로 쓴다
		assertThat(new S3FileStorage(client, BUCKET).load("equipment/none.png")).isEmpty();
	}
}
