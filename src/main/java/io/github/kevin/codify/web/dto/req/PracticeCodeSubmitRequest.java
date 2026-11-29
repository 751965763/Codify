package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 代码练习提交请求：POST /api/exam-records/{id}/submit-code。
 *
 * <p>服务端先把工作区当前内容打成 SUBMIT 快照（归档入 MinIO），再把记录置为 SUBMITTED。
 * {@code label} 为空时由服务端按题目名生成。
 */
@Getter
@Setter
public class PracticeCodeSubmitRequest {

    /** 快照标签（可空，最长 128） */
    @Size(max = 128, message = "提交说明最长 128 字符")
    private String label;
}
