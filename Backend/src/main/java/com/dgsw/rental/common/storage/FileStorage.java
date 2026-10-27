package com.dgsw.rental.common.storage;

import java.io.InputStream;
import java.util.Optional;
import org.springframework.core.io.Resource;

/**
 * 업로드 파일 저장소. app.storage.type 으로 고른다.
 * local: 서버 디스크(app.upload-dir), s3: S3 호환 저장소(AWS S3, MinIO)
 */
public interface FileStorage {

	/** 저장하고 저장된 이름(folder/uuid.ext)을 돌려준다 */
	String save(String folder, String extension, InputStream content, long size, String contentType);

	Optional<Resource> load(String name);

	void delete(String name);
}
