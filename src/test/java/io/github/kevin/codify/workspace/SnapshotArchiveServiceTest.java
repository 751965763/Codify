package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.minio.MinioClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

class SnapshotArchiveServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void storesAndDownloadsLocallyWhenMinioIsNotConfigured() throws IOException {
        SnapshotArchiveService service = serviceWithoutMinio();
        byte[] content = "archive".getBytes(StandardCharsets.UTF_8);

        String storageKey = service.store("namespace/archive.zip", content);

        assertThat(storageKey).isEqualTo("file://namespace/archive.zip");
        assertThat(Files.readAllBytes(tempDir.resolve("namespace/archive.zip"))).isEqualTo(content);
        try (var input = service.download(storageKey)) {
            assertThat(input.readAllBytes()).isEqualTo(content);
        }
    }

    @Test
    void rejectsRemoteDownloadWhenMinioIsNotConfigured() {
        SnapshotArchiveService service = serviceWithoutMinio();

        assertThatThrownBy(() -> service.download("namespace/archive.zip"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("MinIO 未配置");
    }

    @SuppressWarnings("unchecked")
    private SnapshotArchiveService serviceWithoutMinio() {
        ObjectProvider<MinioClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        StorageProperties storage = new StorageProperties();
        storage.setFallbackDir(tempDir.toString());
        return new SnapshotArchiveService(provider, storage, new SnapshotProperties(),
                new WorkspaceProperties());
    }
}
