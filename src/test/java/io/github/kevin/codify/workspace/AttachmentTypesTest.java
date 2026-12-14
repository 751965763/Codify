package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SubmissionAttachment;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("附件类型判定：扩展名白名单与内容签名双重校验")
class AttachmentTypesTest {

    @Test
    @DisplayName("扩展名取小写并剥离路径；非白名单直接拒绝")
    void normalizeExtension() {
        assertThat(AttachmentTypes.normalizeExtension("C:\\\\Users\\\\a\\\\实验报告.DOCX")).isEqualTo("docx");
        assertThat(AttachmentTypes.normalizeExtension("readme.md")).isEqualTo("md");
        assertThatThrownBy(() -> AttachmentTypes.normalizeExtension("virus.exe"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不支持的附件类型");
        assertThatThrownBy(() -> AttachmentTypes.normalizeExtension("noext"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("必须带扩展名");
    }

    @Test
    @DisplayName("展示名去掉目录与控制字符，空名回落为 attachment.ext")
    void displayName() {
        assertThat(AttachmentTypes.displayName("../../考勤\\报告.docx", "docx")).isEqualTo("报告.docx");
        assertThat(AttachmentTypes.displayName("a\r\nb.txt", "txt")).isEqualTo("ab.txt");
        assertThat(AttachmentTypes.displayName("", "pdf")).isEqualTo("attachment.pdf");
    }

    @Test
    @DisplayName("预览类型映射：docx/pdf/图片/md/txt 可预览，其余只下载")
    void previewKind() {
        assertThat(AttachmentTypes.previewKind("docx")).isEqualTo(SubmissionAttachment.KIND_DOCX);
        assertThat(AttachmentTypes.previewKind("pdf")).isEqualTo(SubmissionAttachment.KIND_PDF);
        assertThat(AttachmentTypes.previewKind("jpeg")).isEqualTo(SubmissionAttachment.KIND_IMAGE);
        assertThat(AttachmentTypes.previewKind("markdown"))
                .isEqualTo(SubmissionAttachment.KIND_MARKDOWN);
        assertThat(AttachmentTypes.previewKind("txt")).isEqualTo(SubmissionAttachment.KIND_TEXT);
        assertThat(AttachmentTypes.previewKind("doc")).isEqualTo(SubmissionAttachment.KIND_OTHER);
        assertThat(AttachmentTypes.previewKind("xlsx")).isEqualTo(SubmissionAttachment.KIND_OTHER);
    }

    @Test
    @DisplayName("docx 必须是含 word/document.xml 的 ZIP，改名的普通 zip 被拒绝")
    void docxRequiresMainPart() throws IOException {
        byte[] real = zip("word/document.xml", "[Content_Types].xml");
        assertThatCode(() -> AttachmentTypes.assertContentMatches("docx", real))
                .doesNotThrowAnyException();

        byte[] renamed = zip("data/a.txt");
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("docx", renamed))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("word/document.xml");

        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("docx",
                "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("缺少 ZIP 包头");
    }

    @Test
    @DisplayName("PDF 与图片按魔数校验，扩展名与内容不一致时拒绝")
    void pdfAndImageSignatures() {
        assertThatCode(() -> AttachmentTypes.assertContentMatches("pdf",
                "%PDF-1.7 content".getBytes(StandardCharsets.US_ASCII)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("pdf",
                "not a pdf".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(BusinessException.class);

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        assertThatCode(() -> AttachmentTypes.assertContentMatches("png", png))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("jpg", png))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不匹配");
    }

    @Test
    @DisplayName("文本附件必须是 UTF-8 且不含 NUL")
    void textMustBeUtf8() {
        assertThatCode(() -> AttachmentTypes.assertContentMatches("md",
                "# 标题\n正文".getBytes(StandardCharsets.UTF_8)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("txt",
                "中文".getBytes(Charset.forName("GBK"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("UTF-8");
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("txt",
                new byte[] {'a', 0, 'b'}))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("二进制");
    }

    @Test
    @DisplayName("超过 10MB 的附件在内容校验阶段即被拒绝")
    void rejectsOversize() {
        byte[] big = new byte[(int) AttachmentTypes.MAX_SIZE_BYTES + 1];
        big[0] = '%';
        big[1] = 'P';
        big[2] = 'D';
        big[3] = 'F';
        big[4] = '-';
        assertThatThrownBy(() -> AttachmentTypes.assertContentMatches("pdf", big))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("10MB");
    }

    private static byte[] zip(String... entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write('x');
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
