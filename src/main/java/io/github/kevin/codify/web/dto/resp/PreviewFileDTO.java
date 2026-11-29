package io.github.kevin.codify.web.dto.resp;

/** 冻结预览实际返回的文件路径与内容。 */
public record PreviewFileDTO(String path, byte[] content) {
}
