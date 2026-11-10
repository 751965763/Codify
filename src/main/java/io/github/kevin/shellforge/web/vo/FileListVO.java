package io.github.kevin.shellforge.web.vo;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** V15 远程文件管理：目录列表（内存分页结果）。 */
@Getter
@Setter
public class FileListVO {

    /** 当前页条目 */
    private List<FileEntryVO> records;

    /** 过滤 . / .. 后的全部条目数 */
    private long total;

    /** 当前页（从 1 开始） */
    private long current;

    /** 每页条数 */
    private long size;
}
