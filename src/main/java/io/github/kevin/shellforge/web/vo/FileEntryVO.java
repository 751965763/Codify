package io.github.kevin.shellforge.web.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * V15 远程文件管理：单个远端文件 / 目录条目。
 *
 * <p>{@code lastModified} 刻意使用 {@link String}（格式 {@code yyyy-MM-dd HH:mm:ss}）
 * 而非 {@code LocalDateTime}，规避 Jackson3 时间类型序列化格式不一致的坑。
 */
@Getter
@Setter
public class FileEntryVO {

    /** 文件 / 目录名 */
    private String name;

    /** 规范化后的远端绝对路径 */
    private String path;

    /** 类型：DIR / FILE / LINK */
    private String type;

    /** 字节大小（目录通常为 0 或文件系统块大小） */
    private long size;

    /** 最后修改时间，格式 yyyy-MM-dd HH:mm:ss；转换失败为空串 */
    private String lastModified;

    /** 权限字符串（如 -rw-r--r--） */
    private String permissions;
}
