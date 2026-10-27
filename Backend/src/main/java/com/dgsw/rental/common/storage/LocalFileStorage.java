package com.dgsw.rental.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** app.upload-dir 아래에 folder/uuid.ext 로 저장한다 (Docker 에서는 uploads 볼륨). 기본 저장소 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {

	private final Path root;

	public LocalFileStorage(@Value("${app.upload-dir:uploads}") String uploadDir) {
		this.root = Path.of(uploadDir).toAbsolutePath().normalize();
	}

	@Override
	public String save(String folder, String extension, InputStream content, long size, String contentType) {
		String name = folder + "/" + UUID.randomUUID() + "." + extension;
		Path target = resolve(name);
		try {
			Files.createDirectories(target.getParent());
			Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return name;
	}

	@Override
	public Optional<Resource> load(String name) {
		Path p = resolve(name);
		return Files.isRegularFile(p) ? Optional.of(new FileSystemResource(p)) : Optional.empty();
	}

	@Override
	public void delete(String name) {
		try {
			Files.deleteIfExists(resolve(name));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 저장소 밖 경로(../)는 거부한다 */
	private Path resolve(String name) {
		Path p = root.resolve(name).normalize();
		if (!p.startsWith(root)) {
			throw new IllegalArgumentException("잘못된 파일 경로");
		}
		return p;
	}
}
