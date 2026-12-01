package com.thatsmine.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocalImageStoreTest {

    @TempDir
    Path dir;

    @Test
    void 저장하면_uploads_주소를_돌려주고_삭제하면_파일이_지워진다() throws IOException {
        LocalImageStore store = new LocalImageStore(dir.toString());

        String url = store.put("abc.jpg", new byte[]{1, 2}, "image/jpeg");

        assertEquals("/uploads/abc.jpg", url);
        assertTrue(Files.exists(dir.resolve("abc.jpg")));

        store.deleteQuietly(List.of(url));
        assertFalse(Files.exists(dir.resolve("abc.jpg")));
    }

    @Test
    void 저장_폴더_밖으로_나가는_이름은_거부한다() {
        LocalImageStore store = new LocalImageStore(dir.toString());

        assertThrows(IllegalStateException.class, () -> store.put("../escape.jpg", new byte[]{1}, "image/jpeg"));
    }
}
