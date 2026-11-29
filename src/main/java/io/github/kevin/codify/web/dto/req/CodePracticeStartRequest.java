package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 代码练习开始请求：POST /api/exam-records/code-start。
 *
 * <p>编程工作台工作区按 (用户, 课程) 唯一，故课程 ID 必填；服务端按课程取或建工作区，
 * 并创建/复用一条 IN_PROGRESS 的练习记录（host_id 为空）。
 */
@Getter
@Setter
public class CodePracticeStartRequest {

    @NotNull(message = "题目不能为空")
    private Long questionId;

    @NotNull(message = "课程不能为空")
    private Long courseId;
}
