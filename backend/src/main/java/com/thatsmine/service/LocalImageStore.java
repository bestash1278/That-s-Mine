package com.thatsmine.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * 서버 폴더(file.upload-dir)에 사진을 저장한다. 주소는 /uploads/{파일명} (WebMvcConfig가 제공).
 * file.storage가 없거나 local일 때 쓴다. 배포 플랫폼에 영구 디스크가 없으면 재시작 때 파일이 사라진다.
 */
@Component
@ConditionalOnProperty(name = "file.storage", havingValue = "local", matchIfMissing = true)
public class LocalImageStore implements ImageStore {

    private static final Logger log = LoggerFactory.getLogger(LocalImageStore.class);
    private static final String URL_PREFIX = "/uploads/";

    private final Path uploadPath;

    public LocalImageStore(@Value("${file.upload-dir:uploads}") String uploadDir) {
        this.uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public String put(String fileName, byte[] bytes, String contentType) throws IOException {
        Files.createDirectories(uploadPath);
        Path target = resolve(fileName);
        Files.write(target, bytes);
        return URL_PREFIX + fileName;
    }

    @Override
    public void deleteQuietly(List<String> urls) {
        for (String url : urls) {
            if (url == null || !url.startsWith(URL_PREFIX)) {
                continue;
            }
            try {
                Files.deleteIfExists(resolve(url.substring(URL_PREFIX.length())));
            } catch (IOException | IllegalStateException e) {
                log.warn("업로드 파일 정리 실패: {}", url);
            }
        }
    }

    private Path resolve(String fileName) {
        Path target = uploadPath.resolve(fileName).normalize();
        if (!target.startsWith(uploadPath) || target.equals(uploadPath)) {
            throw new IllegalStateException("잘못된 저장 경로입니다.");
        }
        return target;
    }
}
