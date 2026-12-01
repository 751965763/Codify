package io.github.kevin.codify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.config.UploadProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class UploadImageServiceTest {

    @TempDir
    Path temp;

    private UploadProperties properties;
    private UploadImageService service;

    @BeforeEach
    void setUp() {
        properties = new UploadProperties();
        properties.setDir(temp.resolve("uploads").toString());
        service = new UploadImageService(properties);
    }

    @Test
    void storesPngUsingContentSignatureNotClientMime() throws IOException {
        byte[] png = onePixelPng();
        MockMultipartFile file = new MockMultipartFile("file", "image.png", "text/html", png);

        UploadImageService.UploadResult result = service.upload(file);

        assertThat(result.url()).matches("/uploads/\\d{6}/[a-f0-9]{32}\\.png");
        Path stored = temp.resolve("uploads").resolve(result.url().substring("/uploads/".length()));
        assertThat(Files.readAllBytes(stored)).isEqualTo(png);
        assertThat(result.filename()).isEqualTo("image.png");
    }

    @Test
    void rejectsHtmlAndSvgEvenWhenClientClaimsImageMime() {
        byte[] html = "<html><script>alert(document.domain)</script></html>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> service.upload(
                new MockMultipartFile("file", "x.png", "image/png", html)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("文件内容");
        assertThatThrownBy(() -> service.upload(
                new MockMultipartFile("file", "x.svg", "image/svg+xml", svg)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("文件内容");
    }

    @Test
    void rejectsUnsafeOrMismatchedExtension() {
        byte[] png = onePixelPng();

        assertThatThrownBy(() -> service.upload(
                new MockMultipartFile("file", "x.html", "image/png", png)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("扩展名");
        assertThatThrownBy(() -> service.upload(
                new MockMultipartFile("file", "x.jpg", "image/jpeg", png)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("扩展名");
    }

    @Test
    void rejectsOversizeBeforeReadingContent() throws IOException {
        org.springframework.web.multipart.MultipartFile file =
                mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(10L * 1024 * 1024 + 1);

        assertThatThrownBy(() -> service.upload(file))
                .isInstanceOf(BusinessException.class).hasMessageContaining("10MB");
    }

    @Test
    void rejectsMonthDirectorySymlinkOutsideUploadRoot(@TempDir Path uploadRoot) throws IOException {
        properties.setDir(uploadRoot.toString());
        Path outside = Files.createDirectory(temp.resolve("outside"));
        Path month = uploadRoot.resolve(java.time.LocalDate.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM")));
        try {
            Files.createSymbolicLink(month, outside);
        } catch (UnsupportedOperationException | SecurityException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "当前系统不支持创建符号链接");
            return;
        } catch (IOException e) {
            if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
                org.junit.jupiter.api.Assumptions.assumeTrue(false, "Windows 未授予符号链接权限");
                return;
            }
            throw e;
        }

        assertThatThrownBy(() -> service.upload(new MockMultipartFile(
                "file", "image.png", "image/png", onePixelPng())))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
        try (var files = Files.list(outside)) {
            assertThat(files.count()).isZero();
        }
    }

    private byte[] onePixelPng() {
        return Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9Zl1sAAAAASUVORK5CYII=");
    }
}
