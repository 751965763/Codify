package io.github.kevin.shellforge.codegen.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 单文件生成产物（相对路径 + 类型 + 内容）。
 *
 * <p>由 {@code CodeGenerator} 产出并返回给控制器 / 前端预览。
 * {@code skipped} 标记在 {@code overwrite=false} 且目标文件已存在时为 true（不写盘但仍计入清单）。
 */
@Getter
@Setter
@NoArgsConstructor
public class GeneratedFile {

    /** 生成物类型（决定落盘后缀与前端图标）。 */
    public enum FileType {
        JAVA,
        VUE,
        TS,
        SQL
    }

    /** 相对项目根的路径（如 {@code src/main/java/.../OrderInfo.java}）。 */
    private String relativePath;

    /** 生成物类型。 */
    private FileType type;

    /** 渲染后的完整源码文本。 */
    private String content;

    /** 是否因 {@code overwrite=false} 且文件已存在而被跳过（未写盘）。 */
    private boolean skipped = false;

    public GeneratedFile(String relativePath, FileType type, String content) {
        this.relativePath = relativePath;
        this.type = type;
        this.content = content;
    }
}
