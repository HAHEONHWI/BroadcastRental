package com.dgsw.rental.common.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** app.storage.* 설정. type 은 local 또는 s3 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String type, S3 s3) {

	public StorageProperties {
		s3 = s3 == null ? new S3(null, "ap-northeast-2", "rental", null, null) : s3;
	}

	public record S3(String endpoint, String region, String bucket, String accessKey, String secretKey) {
	}
}
