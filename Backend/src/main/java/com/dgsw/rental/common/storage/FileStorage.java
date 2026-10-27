package com.dgsw.rental.common.storage;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;

/** 업로드 파일 저장소. 지금은 로컬 디스크, 배포 서버가 정해지면 S3·MinIO 구현으로 바꾼다 */
public interface FileStorage {

	/** 저장하고 저장된 이름(경로)을 돌려준다 */
	String save(String folder, String extension, InputStream content);

	Optional<Path> find(String name);

	void delete(String name);
}
