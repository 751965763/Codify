package io.github.kevin.codify.web.dto.resp;

/**
 * 快照版本中的单个文件条目（提交代码回看的文件清单）。
 *
 * <p>{@code size} 为 blob 字节数，前端据此提示过大文件；二进制文件由读取内容接口按文本返回。
 */
public record SnapshotFileDTO(String path, long size) {
}
