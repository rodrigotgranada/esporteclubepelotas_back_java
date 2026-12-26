package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.storage.StorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LocalDiskStorageIntegrationTest {

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("storage.provider", () -> "local");
        registry.add("app.storage.local.root-dir", () -> tempUploadDir.toAbsolutePath().toString());
        registry.add("app.storage.local.public-base-url", () -> "https://api.esporteclubepelotas.com.br");
    }

    @Autowired
    private StorageService storageService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Storage Local: grava mídia no disco, serve publicamente em /uploads/** com cache/bytes e exclui arquivo")
    void shouldStoreServeAndDeleteFileLocally() throws Exception {
        byte[] content = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        String url = storageService.uploadFile(content, "escudo.png", "promotions", "image/png");
        assertThat(url).startsWith("https://api.esporteclubepelotas.com.br/uploads/promotions/");

        String relativePath = url.substring("https://api.esporteclubepelotas.com.br".length());
        String fileName = relativePath.substring("/uploads/promotions/".length());
        Path savedFile = tempUploadDir.resolve("promotions").resolve(fileName);
        assertThat(Files.exists(savedFile)).isTrue();

        mockMvc.perform(get(relativePath))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age")))
                .andExpect(content().bytes(content));

        mockMvc.perform(get(relativePath).header("Range", "bytes=0-3"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Content-Range", "bytes 0-3/8"));

        assertThatThrownBy(() -> storageService.uploadFile(
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8),
                "evil.html",
                "promotions",
                "text/html"
        )).isInstanceOf(BusinessException.class);

        storageService.deleteFile(url);
        assertThat(Files.exists(savedFile)).isFalse();
    }
}
