package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.config.AttachmentProperties;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.SubmissionAttachment;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.SubmissionAttachmentMapper;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.SubmissionAttachmentDTO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockMultipartFile;

@DisplayName("作业附件服务：上传、绑定、访问控制与冻结")
class SubmissionAttachmentServiceTest {

    @TempDir
    Path tempDir;

    private final AttachmentProperties properties = new AttachmentProperties();
    private final SubmissionAttachmentMapper attachmentMapper =
            mock(SubmissionAttachmentMapper.class);
    private final CodeSubmissionMapper submissionMapper = mock(CodeSubmissionMapper.class);
    private final AssignmentService assignmentService = mock(AssignmentService.class);
    private final CourseService courseService = mock(CourseService.class);
    private final WorkspaceService workspaceService = mock(WorkspaceService.class);
    private final SubmissionAttachmentService service = new SubmissionAttachmentService(
            properties, attachmentMapper, submissionMapper, assignmentService,
            courseService, workspaceService);

    @BeforeEach
    void setUp() {
        properties.setDir(tempDir.toString());
        EduAssignment assignment = new EduAssignment();
        assignment.setId(4L);
        assignment.setCourseId(9L);
        assignment.setTitle("练习");
        when(assignmentService.get(4L)).thenReturn(assignment);
    }

    @Test
    @DisplayName("上传成功：落盘 + 记录元数据，且保持未绑定（临时态）")
    void uploadStoresTempAttachment() throws IOException {
        when(attachmentMapper.selectCount(any())).thenReturn(0L);
        MockMultipartFile file = new MockMultipartFile("file", "实验报告.docx",
                "application/octet-stream", docx());

        SubmissionAttachmentDTO dto;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            dto = service.upload(3L, 4L, file);
        }

        assertThat(dto.fileName()).isEqualTo("实验报告.docx");
        assertThat(dto.previewKind()).isEqualTo(SubmissionAttachment.KIND_DOCX);
        assertThat(dto.submissionId()).isNull();
        assertThat(dto.sizeBytes()).isEqualTo(file.getSize());

        ArgumentCaptor<SubmissionAttachment> captor =
                ArgumentCaptor.forClass(SubmissionAttachment.class);
        verify(attachmentMapper).insert(captor.capture());
        SubmissionAttachment saved = captor.getValue();
        assertThat(saved.getStoredPath()).matches("\\d{6}/[0-9a-f]{32}\\.docx");
        assertThat(saved.getSha256()).hasSize(64);
        assertThat(saved.getUploaderId()).isEqualTo(3L);
        assertThat(Files.exists(tempDir.resolve(saved.getStoredPath()))).isTrue();
        verify(workspaceService).assertCourseAccess(9L, 3L);
    }

    @Test
    @DisplayName("扩展名与内容不符时拒绝上传，且不落盘不入库")
    void uploadRejectsMismatchedContent() throws IOException {
        MockMultipartFile file = new MockMultipartFile("file", "伪造.docx",
                "application/octet-stream", "我不是 docx".getBytes(StandardCharsets.UTF_8));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            assertThatThrownBy(() -> service.upload(3L, 4L, file))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("ZIP 包头");
        }
        verify(attachmentMapper, never()).insert(any(SubmissionAttachment.class));
    }

    @Test
    @DisplayName("临时态已达 3 份时拒绝继续上传")
    void uploadRejectsWhenPendingQuotaExhausted() {
        when(attachmentMapper.selectCount(any())).thenReturn(3L);
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain",
                "说明".getBytes(StandardCharsets.UTF_8));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            assertThatThrownBy(() -> service.upload(3L, 4L, file))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("最多附");
        }
        verify(attachmentMapper, never()).insert(any(SubmissionAttachment.class));
    }

    @Test
    @DisplayName("绑定校验：他人附件、跨作业、重复绑定全部拒绝")
    void bindRejectsInvalidAttachments() {
        SubmissionAttachment other = attachment(11L, 3L, 4L, null);
        other.setUploaderId(99L);
        when(attachmentMapper.selectById(11L)).thenReturn(other);
        assertThatThrownBy(() -> service.bindToSubmission(3L, 4L, 7L, List.of(11L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不属于当前用户");

        SubmissionAttachment crossAssignment = attachment(12L, 3L, 4L, null);
        crossAssignment.setAssignmentId(5L);
        when(attachmentMapper.selectById(12L)).thenReturn(crossAssignment);
        assertThatThrownBy(() -> service.bindToSubmission(3L, 4L, 7L, List.of(12L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("作业不匹配");

        SubmissionAttachment bound = attachment(13L, 3L, 4L, 6L);
        when(attachmentMapper.selectById(13L)).thenReturn(bound);
        assertThatThrownBy(() -> service.bindToSubmission(3L, 4L, 7L, List.of(13L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已绑定其他提交");
        verify(attachmentMapper, never()).updateById(any(SubmissionAttachment.class));
    }

    @Test
    @DisplayName("绑定成功：回填 submission_id 并冻结附件")
    void bindWritesSubmissionId() {
        SubmissionAttachment attachment = attachment(11L, 3L, 4L, null);
        when(attachmentMapper.selectById(11L)).thenReturn(attachment);

        service.bindToSubmission(3L, 4L, 7L, List.of(11L));

        ArgumentCaptor<SubmissionAttachment> captor =
                ArgumentCaptor.forClass(SubmissionAttachment.class);
        verify(attachmentMapper).updateById(captor.capture());
        assertThat(captor.getValue().getSubmissionId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("已冻结的附件不可删除，也不能抢占他人附件")
    void deleteTempGuardsOwnershipAndFreeze() {
        SubmissionAttachment bound = attachment(11L, 3L, 4L, 7L);
        when(attachmentMapper.selectById(11L)).thenReturn(bound);
        assertThatThrownBy(() -> service.deleteTemp(3L, 11L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("冻结");

        SubmissionAttachment other = attachment(12L, 99L, 4L, null);
        when(attachmentMapper.selectById(12L)).thenReturn(other);
        assertThatThrownBy(() -> service.deleteTemp(3L, 12L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权操作");
        verify(attachmentMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("删除临时附件同时清理磁盘文件")
    void deleteTempRemovesFile() throws IOException {
        Path monthDir = Files.createDirectories(tempDir.resolve("202612"));
        Path file = Files.write(monthDir.resolve("abc.docx"), docx());
        SubmissionAttachment temp = attachment(11L, 3L, 4L, null);
        temp.setStoredPath("202612/abc.docx");
        when(attachmentMapper.selectById(11L)).thenReturn(temp);

        service.deleteTemp(3L, 11L);

        verify(attachmentMapper).deleteById(11L);
        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    @DisplayName("读取：临时态他人不可读，已绑定按「本人或任课教师」放行")
    void loadEnforcesAccess() {
        SubmissionAttachment temp = attachment(11L, 99L, 4L, null);
        when(attachmentMapper.selectById(11L)).thenReturn(temp);
        assertThatThrownBy(() -> service.load(11L, 3L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权访问");

        SubmissionAttachment bound = attachment(12L, 8L, 4L, 7L);
        when(attachmentMapper.selectById(12L)).thenReturn(bound);
        CodeSubmission submission = new CodeSubmission();
        submission.setId(7L);
        submission.setAssignmentId(4L);
        submission.setStudentId(8L);
        when(submissionMapper.selectById(7L)).thenReturn(submission);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            doThrow(new BusinessException(ApiCode.FORBIDDEN, "无权管理课程"))
                    .when(courseService).assertCourseManageable(9L);
            assertThatThrownBy(() -> service.load(12L, 3L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权管理课程");
        }
    }

    private SubmissionAttachment attachment(Long id, Long uploaderId, Long assignmentId,
                                            Long submissionId) {
        SubmissionAttachment attachment = new SubmissionAttachment();
        attachment.setId(id);
        attachment.setUploaderId(uploaderId);
        attachment.setAssignmentId(assignmentId);
        attachment.setSubmissionId(submissionId);
        attachment.setFileName("说明.docx");
        attachment.setExtension("docx");
        attachment.setPreviewKind(SubmissionAttachment.KIND_DOCX);
        attachment.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        attachment.setSizeBytes(10L);
        return attachment;
    }

    private static byte[] docx() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
