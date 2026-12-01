package com.thatsmine.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Supabase Storage(공개 버킷)에 사진을 저장한다. 별도 SDK 없이 Spring의 RestClient로 REST API를 호출한다.
 * - 업로드: POST {url}/storage/v1/object/{bucket}/{파일명}
 * - 공개 주소: {url}/storage/v1/object/public/{bucket}/{파일명} (DB의 image_url에 이 주소가 들어간다)
 * - 삭제(트랜잭션 롤백 정리용): DELETE {url}/storage/v1/object/{bucket}  body {"prefixes": [...]}
 * 비밀 키는 서버에서만 쓰고 화면·응답에는 절대 내보내지 않는다.
 * 설정값이 빠져 있으면 서버가 시작하지 않는다(배포 후에야 업로드 실패를 알게 되는 일을 막는다).
 */
@Component
@ConditionalOnProperty(name = "file.storage", havingValue = "supabase")
public class SupabaseImageStore implements ImageStore {

    private static final Logger log = LoggerFactory.getLogger(SupabaseImageStore.class);
    /** 서버가 만든 파일 이름만 허용한다(UUID + 확장자). 경로 조작 방지. */
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9-]+\\.(jpg|png|webp)");
    private static final Pattern SAFE_BUCKET = Pattern.compile("[a-z0-9][a-z0-9._-]{1,62}");

    private final RestClient client;
    private final String bucket;
    private final String publicPrefix;

    public SupabaseImageStore(@Value("${supabase.url:}") String url,
                              @Value("${supabase.secret-key:}") String secretKey,
                              @Value("${supabase.bucket:}") String bucket) {
        List<String> missing = new ArrayList<>();
        if (isBlank(url)) missing.add("SUPABASE_URL");
        if (isBlank(secretKey)) missing.add("SUPABASE_SECRET_KEY");
        if (isBlank(bucket)) missing.add("SUPABASE_BUCKET");
        if (!missing.isEmpty()) {
            throw new IllegalStateException("FILE_STORAGE=supabase 인데 환경변수 " + String.join(", ", missing)
                    + " 이(가) 비어 있습니다. docs/DEPLOY.md의 '사진 저장소(Supabase)' 절을 보고 값을 넣어 주세요.");
        }
        String base = url.trim().replaceAll("/+$", "");
        if (!base.startsWith("https://") && !base.startsWith("http://")) {
            throw new IllegalStateException("SUPABASE_URL은 https://<프로젝트>.supabase.co 형식이어야 합니다.");
        }
        String bucketName = bucket.trim();
        if (!SAFE_BUCKET.matcher(bucketName).matches()) {
            throw new IllegalStateException("SUPABASE_BUCKET 이름이 올바르지 않습니다(영문 소문자·숫자·-·_ 만).");
        }
        String key = secretKey.trim();

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(20_000);
        this.client = RestClient.builder()
                .baseUrl(base + "/storage/v1")
                .requestFactory(factory)
                .defaultHeaders(headers -> {
                    headers.set("apikey", key);
                    // 옛 service_role 키(JWT, eyJ로 시작)는 Authorization에도 넣어야 한다.
                    // 새 형식 키(sb_secret_...)는 JWT가 아니라서 apikey 헤더만 보낸다.
                    if (key.startsWith("eyJ")) {
                        headers.setBearerAuth(key);
                    }
                })
                .build();
        this.bucket = bucketName;
        this.publicPrefix = base + "/storage/v1/object/public/" + bucketName + "/";
    }

    @Override
    public String put(String fileName, byte[] bytes, String contentType) throws IOException {
        if (!SAFE_NAME.matcher(fileName).matches()) {
            throw new IllegalStateException("잘못된 저장 파일 이름입니다.");
        }
        try {
            client.post()
                    .uri("/object/{bucket}/{name}", bucket, fileName)
                    .contentType(MediaType.parseMediaType(contentType))
                    .header("cache-control", "max-age=31536000")
                    .header("x-upsert", "false")
                    .body(bytes)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // 응답 본문에는 원인(버킷 없음, 키 오류 등)이 들어 있어 서버 로그에만 남긴다.
            log.error("Supabase 업로드 실패: status={}, body={}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new IOException("Supabase 업로드 실패 (" + e.getStatusCode().value() + ")", e);
        } catch (RestClientException e) {
            throw new IOException("Supabase에 연결하지 못했습니다.", e);
        }
        return publicPrefix + fileName;
    }

    @Override
    public void deleteQuietly(List<String> urls) {
        List<String> names = urls.stream()
                .filter(url -> url != null && url.startsWith(publicPrefix))
                .map(url -> url.substring(publicPrefix.length()))
                .filter(name -> SAFE_NAME.matcher(name).matches())
                .toList();
        if (names.isEmpty()) {
            return;
        }
        try {
            client.method(HttpMethod.DELETE)
                    .uri("/object/{bucket}", bucket)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("prefixes", names))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Supabase 파일 정리 실패: {}", names, e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
