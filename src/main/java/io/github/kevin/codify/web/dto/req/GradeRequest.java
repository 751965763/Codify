package io.github.kevin.codify.web.dto.req;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 评分请求。
 *
 * <p>提交练习评分时传入已创建的练习记录 ID 与（可选）前端从终端 buffer
 * 解析出的命令数组；评分服务优先采用客户端命令，回退到 {@code practice_command} 表。
 */
@Getter
@Setter
public class GradeRequest {

    /** 练习记录 ID（IN_PROGRESS 状态的 exam_record.id） */
    private Long examRecordId;

    /** 客户端从终端 buffer 解析出的命令列表（可选；非空时优先使用） */
    private List<String> commands;
}
