package io.github.kevin.shellforge.web.dto;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 完成练习提交请求（V14）。
 *
 * <p>学生结束上机练习时提交作业凭证，两种凭证可任选其一或同时提交：
 * <ul>
 *   <li>{@code screenshots}：截图 URL 列表，前端经 {@code POST /api/upload} 上传后回填；</li>
 *   <li>{@code commandOutput}：命令行运行结果，前端默认从 xterm buffer 自动抓取，允许学生编辑。</li>
 * </ul>
 *
 * <p>服务端要求至少一项非空。无需 LocalDateTime 字段，故不涉及 DTO 时间格式反序列化问题。
 */
@Getter
@Setter
public class FinishPracticeRequest {

    /** 截图 URL 列表（最多 3 张） */
    private List<String> screenshots;

    /** 命令行结果文本（终端会话全文） */
    private String commandOutput;
}
