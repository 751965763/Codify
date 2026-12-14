package io.github.kevin.codify.workspace;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SubmissionAttachment;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lombok.extern.slf4j.Slf4j;

/**
 * 作业附件的类型判定与内容校验（V1.3）。
 *
 * <p>只按「扩展名白名单 + 内容签名」双重判定，不信任客户端 MIME。OOXML 不仅校验 ZIP 头，
 * 还要求在包内找到对应的主文档部件，防止把任意 zip 改名成 .docx 进入预览链路。</p>
 */
@Slf4j
final class AttachmentTypes {

    /** 单份附件上限，与 spring.servlet.multipart.max-file-size 对齐。 */
    static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    /** 一次提交最多可绑定的附件份数。 */
    static final int MAX_PER_SUBMISSION = 3;

    static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "docx", "doc", "pptx", "ppt", "xlsx", "xls", "pdf",
            "png", "jpg", "jpeg", "gif", "webp", "md", "markdown", "txt");

    private static final Map<String, String> CONTENT_TYPES = Map.ofEntries(
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("doc", "application/msword"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("md", "text/markdown"),
            Map.entry("markdown", "text/markdown"),
            Map.entry("txt", "text/plain"));

    private static final byte[] ZIP_MAGIC = {'P', 'K', 0x03, 0x04};
    private static final byte[] OLE_MAGIC = {
            (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    private AttachmentTypes() {
    }

    /** 取小写扩展名（不含点）；不在白名单内直接拒绝。 */
    static String normalizeExtension(String originalName) {
        String name = originalName == null ? "" : originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "附件必须带扩展名，支持：" + String.join("/", sortedAllowed()));
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "不支持的附件类型 ." + extension + "，支持：" + String.join("/", sortedAllowed()));
        }
        return extension;
    }

    /** 原始文件名（去掉目录部分，过滤控制字符），仅用于展示与下载。 */
    static String displayName(String originalName, String extension) {
        String name = originalName == null ? "" : originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\r\\n\\t\\p{Cntrl}]", "").trim();
        if (name.isEmpty() || name.equals("." + extension)) {
            return "attachment." + extension;
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    static String previewKind(String extension) {
        return switch (extension) {
            case "docx" -> SubmissionAttachment.KIND_DOCX;
            case "pdf" -> SubmissionAttachment.KIND_PDF;
            case "png", "jpg", "jpeg", "gif", "webp" -> SubmissionAttachment.KIND_IMAGE;
            case "md", "markdown" -> SubmissionAttachment.KIND_MARKDOWN;
            case "txt" -> SubmissionAttachment.KIND_TEXT;
            default -> SubmissionAttachment.KIND_OTHER;
        };
    }

    static String contentType(String extension) {
        return CONTENT_TYPES.getOrDefault(extension, "application/octet-stream");
    }

    /** 扩展名与内容签名必须一致；OOXML 还需在包内找到主文档部件。 */
    static void assertContentMatches(String extension, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件内容为空");
        }
        if (bytes.length > MAX_SIZE_BYTES) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "单个附件不能超过 10MB");
        }
        switch (extension) {
            case "docx" -> requireZipPart(bytes, "word/document.xml", "Word 文档");
            case "pptx" -> requireZipPart(bytes, "ppt/presentation.xml", "PowerPoint 演示文稿");
            case "xlsx" -> requireZipPart(bytes, "xl/workbook.xml", "Excel 工作簿");
            case "doc", "ppt", "xls" -> {
                if (!startsWith(bytes, OLE_MAGIC)) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "文件内容不是有效的旧版 Office 文档（.doc/.ppt/.xls）");
                }
            }
            case "pdf" -> {
                if (!startsWith(bytes, "%PDF-".getBytes(US_ASCII))) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件内容不是有效的 PDF");
                }
            }
            case "png", "jpg", "jpeg", "gif", "webp" -> assertImageSignature(extension, bytes);
            case "md", "markdown", "txt" -> assertUtf8Text(bytes);
            default -> throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "不支持的附件类型 ." + extension);
        }
    }

    private static void requireZipPart(byte[] bytes, String requiredPart, String label) {
        if (!startsWith(bytes, ZIP_MAGIC)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "文件内容不是有效的 " + label + "（缺少 ZIP 包头）");
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (requiredPart.equals(entry.getName())) {
                    return;
                }
            }
        } catch (IOException e) {
            log.debug("附件 ZIP 解析失败: {}", e.getMessage());
        }
        throw new BusinessException(ApiCode.VALIDATION_ERROR,
                "文件内容不是有效的 " + label + "（缺少 " + requiredPart + "）");
    }

    private static void assertImageSignature(String extension, byte[] bytes) {
        boolean matched = switch (extension) {
            case "png" -> startsWith(bytes,
                    new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case "jpg", "jpeg" -> startsWith(bytes, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case "gif" -> startsWith(bytes, "GIF87a".getBytes(US_ASCII))
                    || startsWith(bytes, "GIF89a".getBytes(US_ASCII));
            case "webp" -> startsWith(bytes, "RIFF".getBytes(US_ASCII))
                    && startsWith(bytes, 8, "WEBP".getBytes(US_ASCII));
            default -> false;
        };
        if (!matched) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "文件内容与图片扩展名 ." + extension + " 不匹配");
        }
    }

    private static void assertUtf8Text(byte[] bytes) {
        try {
            UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
        } catch (CharacterCodingException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "文本附件必须是 UTF-8 编码（可另存为 UTF-8 后重试）");
        }
        for (byte b : bytes) {
            if (b == 0) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "文本附件不能包含二进制内容");
            }
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        return startsWith(bytes, 0, signature);
    }

    private static boolean startsWith(byte[] bytes, int offset, byte[] signature) {
        if (bytes.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (bytes[offset + i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private static List<String> sortedAllowed() {
        return ALLOWED_EXTENSIONS.stream().sorted().toList();
    }
}
