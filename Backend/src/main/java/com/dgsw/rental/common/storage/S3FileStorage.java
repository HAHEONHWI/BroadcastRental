package com.dgsw.rental.common.storage;

import java.io.InputStream;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/**
 * S3 호환 저장소. AWS S3 는 endpoint 를 비우고, MinIO 는 endpoint(예: http://minio:9000)를 준다.
 * 접근 키가 없으면 AWS 기본 인증(환경 변수, IAM 역할)을 쓴다. 버킷이 없으면 처음 쓸 때 만든다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
public class S3FileStorage implements FileStorage {

	private final S3Client s3;
	private final String bucket;

	public S3FileStorage(StorageProperties props) {
		this(buildClient(props.s3()), props.s3().bucket());
	}

	S3FileStorage(S3Client s3, String bucket) {
		this.s3 = s3;
		this.bucket = bucket;
		ensureBucket();
	}

	@Override
	public String save(String folder, String extension, InputStream content, long size, String contentType) {
		String name = folder + "/" + UUID.randomUUID() + "." + extension;
		s3.putObject(b -> b.bucket(bucket).key(name).contentType(contentType), RequestBody.fromInputStream(content, size));
		return name;
	}

	/** 사진은 5MB 이하라 한 번에 읽어서 돌려준다 */
	@Override
	public Optional<Resource> load(String name) {
		try {
			byte[] bytes = s3.getObjectAsBytes(b -> b.bucket(bucket).key(name)).asByteArray();
			return Optional.of(new ByteArrayResource(bytes) {
				@Override
				public String getFilename() {
					return name.substring(name.lastIndexOf('/') + 1);
				}
			});
		} catch (NoSuchKeyException e) {
			return Optional.empty();
		}
	}

	@Override
	public void delete(String name) {
		s3.deleteObject(b -> b.bucket(bucket).key(name));
	}

	private void ensureBucket() {
		try {
			s3.headBucket(b -> b.bucket(bucket));
		} catch (NoSuchBucketException e) {
			s3.createBucket(b -> b.bucket(bucket));
			log.info("S3 버킷을 만들었습니다: {}", bucket);
		}
	}

	static S3Client buildClient(StorageProperties.S3 p) {
		S3ClientBuilder builder = S3Client.builder().region(Region.of(p.region())).httpClientBuilder(UrlConnectionHttpClient.builder());
		if (p.endpoint() != null && !p.endpoint().isBlank()) {
			// MinIO 는 버킷 이름을 경로에 넣는 방식만 지원한다
			builder.endpointOverride(URI.create(p.endpoint())).forcePathStyle(true);
			// SDK 가 기본으로 붙이는 새 체크섬(CRC32)을 S3 호환 서버가 못 알아듣고 400 을 돌려줄 때가 있어, 꼭 필요할 때만 쓴다
			builder.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
				.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
		}
		builder.credentialsProvider(p.accessKey() != null && !p.accessKey().isBlank()
			? StaticCredentialsProvider.create(AwsBasicCredentials.create(p.accessKey(), p.secretKey()))
			: DefaultCredentialsProvider.builder().build());
		return builder.build();
	}
}
