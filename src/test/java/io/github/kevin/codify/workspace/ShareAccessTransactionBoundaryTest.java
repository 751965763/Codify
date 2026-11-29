package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.entity.ShareComment;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareCommentMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkDTO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@DisplayName("分享访问远程 IO 事务边界")
class ShareAccessTransactionBoundaryTest {

    private final SnapshotArchiveService archiveService = mock(SnapshotArchiveService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ShareAccessService service = new ShareAccessService(
            mock(ShareLinkMapper.class), mock(HelpRequestMapper.class), mock(ShareCommentMapper.class),
            mock(UserMapper.class), mock(SysOperationLogMapper.class), mock(SysMessageMapper.class),
            mock(CourseService.class), archiveService, transactionTemplate);
    private final AtomicInteger transactions = new AtomicInteger();

    @BeforeEach
    void setUp() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
    }

    @Test
    @DisplayName("分享审计事务提交后才下载归档")
    void accessDownloadsArchiveOutsideTransaction() throws IOException {
        ShareAccessService serviceSpy = org.mockito.Mockito.spy(service);
        HelpRequestDTO helpRequest = mock(HelpRequestDTO.class);
        ShareLinkDTO link = mock(ShareLinkDTO.class);
        when(helpRequest.archiveKey()).thenReturn("help/7.zip");
        doReturn(new ShareAccessService.AccessState(helpRequest, link, "teacher", true, null))
                .when(serviceSpy).recordAccess("abc", null);
        when(archiveService.download("help/7.zip")).thenAnswer(invocation -> {
            assertThat(transactions.get()).isEqualTo(1);
            return new ByteArrayInputStream(archiveBytes());
        });
        doAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            Object result = callback.doInTransaction(mock(TransactionStatus.class));
            transactions.incrementAndGet();
            verifyNoInteractions(archiveService);
            return result;
        }).when(transactionTemplate).execute(any());

        ShareAccessService.ShareContext context = serviceSpy.access("abc", null);

        assertThat(context.files()).singleElement().satisfies(file ->
                assertThat(file.path()).isEqualTo("index.html"));
        verify(archiveService).download("help/7.zip");
    }

    @Test
    @DisplayName("批注锚点读取位于两个短事务之间")
    void addCommentReadsArchiveBetweenTransactions() throws IOException {
        ShareAccessService serviceSpy = org.mockito.Mockito.spy(service);
        HelpRequestDTO helpRequest = mock(HelpRequestDTO.class);
        when(helpRequest.archiveKey()).thenReturn("help/7.zip");
        doReturn(new ShareAccessService.CommentTarget(helpRequest, 8L))
                .when(serviceSpy).prepareComment(7L, 8L);
        ShareComment inserted = new ShareComment();
        inserted.setId(11L);
        inserted.setHelpRequestId(7L);
        inserted.setAuthorId(8L);
        inserted.setContent("comment");
        doReturn(inserted).when(serviceSpy).insertComment(any(), any(), any(), any(), any());
        when(archiveService.download("help/7.zip")).thenAnswer(invocation -> {
            assertThat(transactions.get()).isEqualTo(1);
            return new ByteArrayInputStream(archiveBytes());
        });
        doAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            Object result = callback.doInTransaction(mock(TransactionStatus.class));
            int completed = transactions.incrementAndGet();
            if (completed == 1) {
                verifyNoInteractions(archiveService);
            }
            return result;
        }).when(transactionTemplate).execute(any());

        ShareCommentDTO result = serviceSpy.addComment(7L, "index.html", 1, "comment", null, 8L);

        assertThat(result.id()).isEqualTo(11L);
        assertThat(transactions.get()).isEqualTo(2);
        verify(archiveService).download("help/7.zip");
    }

    private byte[] archiveBytes() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            zip.putNextEntry(new ZipEntry("index.html"));
            zip.write("<h1>ok</h1>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }
}
