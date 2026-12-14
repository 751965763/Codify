package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 作业发布范围请求（G2）。
 *
 * <p>三类目标全部为空表示「全课程可见」，与无范围记录的存量作业口径一致。
 */
@Getter
@Setter
public class AssignmentTargetRequest {

    @Size(max = 200, message = "班级最多 200 个")
    private List<Long> classIds;

    @Size(max = 200, message = "小组最多 200 个")
    private List<Long> groupIds;

    @Size(max = 500, message = "学生最多 500 人")
    private List<Long> studentIds;
}
