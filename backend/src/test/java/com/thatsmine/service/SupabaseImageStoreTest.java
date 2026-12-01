package com.thatsmine.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Supabase Storage 연동을 JDK 내장 HTTP 서버(가짜 Supabase)로 확인한다. 실제 Supabase에는 접속하지 않는다.
 */
class SupabaseImageStoreTest {

    record Received(String method, String path, String apikey, String authorization, String contentType, String body) {
    }

    private HttpServer server;
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            received.add(new Received(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("apikey"),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    new String(body, StandardCharsets.UTF_8)));
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void 업로드하면_버킷_경로로_보내고_공개_주소를_돌려준다() throws IOException {
        SupabaseImageStore store = new SupabaseImageStore(baseUrl + "/", "sb_secret_test", "lost-photos");

        String url = store.put("0f8c-uuid.jpg", new byte[]{1, 2, 3}, "image/jpeg");

        assertEquals(baseUrl + "/storage/v1/object/public/lost-photos/0f8c-uuid.jpg", url);
        Received r = received.get(0);
        assertEquals("POST", r.method());
        assertEquals("/storage/v1/object/lost-photos/0f8c-uuid.jpg", r.path());
        assertEquals("sb_secret_test", r.apikey());
        assertNull(r.authorization(), "새 형식 비밀 키는 JWT가 아니라 Authorization에 넣지 않는다");
        assertEquals("image/jpeg", r.contentType());
    }

    @Test
    void 옛_service_role_키는_Authorization에도_넣는다() throws IOException {
        SupabaseImageStore store = new SupabaseImageStore(baseUrl, "eyJhbGciOiJIUzI1NiJ9.x.y", "lost-photos");

        store.put("a.png", new byte[]{1}, "image/png");

        assertEquals("Bearer eyJhbGciOiJIUzI1NiJ9.x.y", received.get(0).authorization());
    }

    @Test
    void 서버_오류면_IOException으로_알린다() {
        status = 400;
        SupabaseImageStore store = new SupabaseImageStore(baseUrl, "sb_secret_test", "lost-photos");

        assertThrows(IOException.class, () -> store.put("a.webp", new byte[]{1}, "image/webp"));
    }

    @Test
    void 서버가_만든_형식이_아닌_파일_이름은_거부한다() {
        SupabaseImageStore store = new SupabaseImageStore(baseUrl, "sb_secret_test", "lost-photos");

        assertThrows(IllegalStateException.class, () -> store.put("../secret.jpg", new byte[]{1}, "image/jpeg"));
        assertTrue(received.isEmpty());
    }

    @Test
    void 삭제는_이_버킷의_공개_주소만_골라_한_번에_요청한다() {
        SupabaseImageStore store = new SupabaseImageStore(baseUrl, "sb_secret_test", "lost-photos");
        String prefix = baseUrl + "/storage/v1/object/public/lost-photos/";

        store.deleteQuietly(List.of(prefix + "a.jpg", "/uploads/old.jpg", prefix + "b.png"));

        assertEquals(1, received.size());
        Received r = received.get(0);
        assertEquals("DELETE", r.method());
        assertEquals("/storage/v1/object/lost-photos", r.path());
        assertTrue(r.body().contains("\"a.jpg\"") && r.body().contains("\"b.png\""));
        assertFalse(r.body().contains("old.jpg"));
    }

    @Test
    void 삭제가_실패해도_예외를_던지지_않는다() {
        status = 500;
        SupabaseImageStore store = new SupabaseImageStore(baseUrl, "sb_secret_test", "lost-photos");

        assertDoesNotThrow(() -> store.deleteQuietly(
                List.of(baseUrl + "/storage/v1/object/public/lost-photos/a.jpg")));
    }

    @Test
    void 필수_설정이_비어_있으면_환경변수_이름과_함께_시작을_막는다() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new SupabaseImageStore("", "", "lost-photos"));
        assertTrue(e.getMessage().contains("SUPABASE_URL"));
        assertTrue(e.getMessage().contains("SUPABASE_SECRET_KEY"));
    }
}
